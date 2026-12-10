package com.nirvana.member.service;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.dto.command.SignupProfileCommand;
import com.nirvana.member.dto.event.EventEnvelope;
import com.nirvana.member.dto.event.ProfileCreated;
import com.nirvana.member.dto.event.UserProfileUpdated;
import com.nirvana.member.dto.result.ProfileResult;
import com.nirvana.member.dto.response.UserProfileNameResponse;
import com.nirvana.member.domain.UserProfile;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.FavoriteRepository;
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.UserProfileRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
public class UserProfileService {
    private static final int MYSQL_DUPLICATE_KEY = 1062;
    private static final int DEFAULT_NICKNAME_ATTEMPTS = 5;
    private static final int NICKNAME_SUFFIX_COUNT = 1_000_000;
    private static final Pattern PROFILE_UNIQUE_KEY =
            Pattern.compile("[.']UK_userProfiles_userUuid'$");
    private static final Pattern NICKNAME_UNIQUE_KEY =
            Pattern.compile("[.']UK_userProfiles_nicknameActive'$");

    private static final String SIGNUP_EVENT_TYPE = "ProfileCreationRequested";
    private static final String PROFILE_AGGREGATE = "PROFILE";

    private final UserProfileRepository profiles;
    private final ProcessedEventRepository processedEvents;
    private final OutboxEventRepository outbox;
    private final FavoriteRepository favorites;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public UserProfileService(UserProfileRepository profiles, ProcessedEventRepository processedEvents,
                              OutboxEventRepository outbox, FavoriteRepository favorites, ObjectMapper json,
                              Clock clock, PlatformTransactionManager transactionManager) {
        this.profiles = profiles;
        this.processedEvents = processedEvents;
        this.outbox = outbox;
        this.favorites = favorites;
        this.json = json;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public List<UserProfileNameResponse> findNames(List<UUID> userUuids) {
        var ids = userUuids.stream().map(UUID::toString).toList();
        return profiles.findAllByUserUuidInAndDeletedAtIsNull(ids).stream()
                .map(profile -> new UserProfileNameResponse(profile.getUserUuid(), profile.getName()))
                .toList();
    }

    /**
     * 가입 이벤트로 프로필을 만들고 완료 이벤트와 첫 닉네임 이벤트를 outbox에 기록한다 (MEM-01·39).
     * 시도마다 한 트랜잭션에서 처리 기록·프로필·outbox를 함께 커밋하고, 닉네임이 겹치면 전체를 롤백한 뒤 다시 시도한다.
     */
    public void createFromSignup(SignupProfileCommand command) {
        int suffix = ThreadLocalRandom.current().nextInt(NICKNAME_SUFFIX_COUNT);
        for (int attempt = 1; attempt <= DEFAULT_NICKNAME_ATTEMPTS; attempt++) {
            String nickname = String.format(Locale.ROOT, "순례자%06d", suffix);
            try {
                transaction.executeWithoutResult(status -> acceptSignup(command, nickname));
                return;
            } catch (DataIntegrityViolationException exception) {
                if (duplicateKey(exception) == null || attempt == DEFAULT_NICKNAME_ATTEMPTS) {
                    throw exception;
                }
            } catch (ProfileException exception) {
                if (exception.errorCode() != ErrorCode.NICKNAME_TAKEN || attempt == DEFAULT_NICKNAME_ATTEMPTS) {
                    throw exception;
                }
            }
            // 닉네임 충돌이면 다음 번호로, 같은 회원 프로필이 동시에 만들어졌으면 다음 시도에서 기존 프로필을 보존한다.
            suffix = (suffix + 1) % NICKNAME_SUFFIX_COUNT;
        }
    }

    private void acceptSignup(SignupProfileCommand command, String nickname) {
        LocalDateTime now = LocalDateTime.now(clock);
        String userUuid = command.userUuid().toString();
        boolean firstDelivery = processedEvents.insertIfAbsent(
                command.eventId().toString(), SIGNUP_EVENT_TYPE, now) == 1;
        if (firstDelivery && !profiles.existsByUserUuid(userUuid)) {
            if (profiles.countActiveNickname(nickname) > 0) {
                throw new ProfileException(ErrorCode.NICKNAME_TAKEN);
            }
            profiles.saveAndFlush(new UserProfile(command.userUuid(), command.name().strip(), nickname,
                    command.countryCode()));
            // Community가 첫 닉네임 사본을 갖도록 생성할 때 한 번만 알린다. 재처리 때 다시 내면 닉네임 변경과 겹쳐
            // 옛 닉네임이 늦은 sourceVersion으로 나갈 수 있으므로 내지 않는다 (MEM-39, 결정 40).
            recordNicknameChange(command.userUuid(), nickname);
        }
        // 같은 요청이 다시 왔다면 Auth가 완료 이벤트를 받지 못한 것이므로, 대기 중인 건이 없을 때 새로 등록한다 (AUTH-19 ⑤).
        if (!outbox.existsByAggregateUuidAndEventTypeAndStatus(userUuid, ProfileCreated.TYPE,
                OutboxEvent.Status.PENDING)) {
            UUID eventId = UUID.randomUUID();
            String payload = json.writeValueAsString(EventEnvelope.of(eventId, ProfileCreated.TYPE,
                    clock.instant(), new ProfileCreated(command.userUuid(), command.eventId())));
            outbox.save(new OutboxEvent(eventId.toString(), PROFILE_AGGREGATE, userUuid,
                    ProfileCreated.TYPE, payload, now));
        }
    }

    public ProfileResult findActiveProfile(UUID userUuid) {
        return profiles.findByUserUuidAndDeletedAtIsNull(userUuid.toString())
                .map(profile -> new ProfileResult(profile.getUserUuid(), profile.getName(),
                        profile.getNickname(), profile.getCountryCode()))
                .orElseThrow(() -> new ProfileException(ErrorCode.PROFILE_NOT_FOUND));
    }

    /**
     * 내 프로필을 수정한다 (MEM-03·04). 닉네임이 바뀌었으면 같은 트랜잭션에서 UserProfileUpdated를 outbox에 기록한다 (MEM-39).
     * 다른 회원이 쓰는 닉네임이면 NICKNAME_TAKEN이고, 동시에 같은 닉네임을 저장하면 고유 제약 위반을 같은 오류로 바꾼다.
     */
    public ProfileResult updateMyProfile(UUID userUuid, String name, String nickname, String countryCode) {
        String normalizedNickname = nickname.strip();
        try {
            return transaction.execute(status -> {
                UserProfile profile = profiles.lockActiveProfile(userUuid.toString())
                        .orElseThrow(() -> new ProfileException(ErrorCode.PROFILE_NOT_FOUND));
                if (profiles.countActiveNicknameOfOthers(normalizedNickname, userUuid.toString()) > 0) {
                    throw new ProfileException(ErrorCode.NICKNAME_TAKEN);
                }
                boolean nicknameChanged = profile.update(name.strip(), normalizedNickname, countryCode);
                profiles.saveAndFlush(profile);
                if (nicknameChanged) {
                    recordNicknameChange(userUuid, normalizedNickname);
                }
                return new ProfileResult(profile.getUserUuid(), profile.getName(), profile.getNickname(),
                        profile.getCountryCode());
            });
        } catch (DataIntegrityViolationException exception) {
            if (duplicateKey(exception) == DuplicateKey.NICKNAME) {
                throw new ProfileException(ErrorCode.NICKNAME_TAKEN);
            }
            throw exception;
        }
    }

    private void recordNicknameChange(UUID userUuid, String nickname) {
        Instant now = clock.instant();
        UUID eventId = UUID.randomUUID();
        long sourceVersion = ChronoUnit.MICROS.between(Instant.EPOCH, now);
        String payload = json.writeValueAsString(EventEnvelope.of(eventId, UserProfileUpdated.TYPE, now,
                new UserProfileUpdated(userUuid, nickname, sourceVersion)));
        outbox.save(new OutboxEvent(eventId.toString(), PROFILE_AGGREGATE, userUuid.toString(),
                UserProfileUpdated.TYPE, payload, LocalDateTime.ofInstant(now, ZoneOffset.UTC)));
    }

    /**
     * 탈퇴 완료 회원의 프로필을 익명화하고 즐겨찾기를 모두 지운다 (MEM-06·45).
     * 프로필이 없어도(생성 전 탈퇴, 이미 익명화) 즐겨찾기는 지운 뒤 PROFILE_NOT_FOUND로 알린다. Auth는 이를 완료로 처리한다.
     */
    public void anonymize(UUID userUuid) {
        boolean anonymized = Boolean.TRUE.equals(transaction.execute(status -> {
            favorites.deleteAllOfUser(userUuid.toString());
            var profile = profiles.lockActiveProfile(userUuid.toString());
            if (profile.isEmpty()) {
                return false;
            }
            String nickname = profile.get().anonymize(LocalDateTime.now(clock));
            recordNicknameChange(userUuid, nickname);
            return true;
        }));
        if (!anonymized) {
            throw new ProfileException(ErrorCode.PROFILE_NOT_FOUND);
        }
    }

    public boolean isNicknameAvailable(String nickname) {
        return profiles.countActiveNickname(nickname.strip()) == 0;
    }

    private enum DuplicateKey { PROFILE, NICKNAME }

    /** 위반한 userProfiles 고유 제약. 다른 제약이나 해석할 수 없는 오류면 null이다. */
    private static DuplicateKey duplicateKey(DataIntegrityViolationException exception) {
        if (!(exception.getMostSpecificCause() instanceof SQLException sql)
                || sql.getErrorCode() != MYSQL_DUPLICATE_KEY || sql.getMessage() == null) {
            return null;
        }
        if (PROFILE_UNIQUE_KEY.matcher(sql.getMessage()).find()) {
            return DuplicateKey.PROFILE;
        }
        if (NICKNAME_UNIQUE_KEY.matcher(sql.getMessage()).find()) {
            return DuplicateKey.NICKNAME;
        }
        return null;
    }
}
