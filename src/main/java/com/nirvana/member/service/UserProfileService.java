package com.nirvana.member.service;

import com.nirvana.member.domain.OutboxEvent;
import com.nirvana.member.dto.event.ProfileCreated;
import com.nirvana.member.dto.result.ProfileResult;
import com.nirvana.member.domain.UserProfile;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.repository.OutboxEventRepository;
import com.nirvana.member.repository.ProcessedEventRepository;
import com.nirvana.member.repository.UserProfileRepository;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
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

    private static final String PROFILE_CREATION_REQUESTED = "ProfileCreationRequested";
    private static final String PROFILE_AGGREGATE = "PROFILE";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final UserProfileRepository profiles;
    private final OutboxEventRepository outbox;
    private final ProcessedEventRepository processedEvents;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    public UserProfileService(UserProfileRepository profiles, OutboxEventRepository outbox,
                              ProcessedEventRepository processedEvents, ObjectMapper json,
                              PlatformTransactionManager transactionManager) {
        this.profiles = profiles;
        this.outbox = outbox;
        this.processedEvents = processedEvents;
        this.json = json;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Auth의 ProfileCreationRequested를 반영한다 (MEM-01, AUTH-19 ③).
     * 요청 처리 기록, 프로필, ProfileCreated 발행 대기를 한 트랜잭션에 커밋한다.
     * 같은 요청이 다시 오거나 프로필이 이미 있으면 프로필은 보존하고 ProfileCreated만 다시 보낸다.
     * 발행 대기 중인 ProfileCreated가 있으면 새로 넣지 않고 그 건을 쓴다.
     */
    public void createFromSignup(UUID requestEventId, UUID userUuid, String name, String countryCode) {
        int suffix = ThreadLocalRandom.current().nextInt(NICKNAME_SUFFIX_COUNT);
        for (int attempt = 1; ; attempt++) {
            String nickname = String.format(Locale.ROOT, "순례자%06d", suffix);
            try {
                transaction.executeWithoutResult(status -> {
                    LocalDateTime now = LocalDateTime.now(SEOUL);
                    boolean firstDelivery = processedEvents.markProcessed(requestEventId.toString(),
                            PROFILE_CREATION_REQUESTED, now) == 1;
                    if (firstDelivery && !profiles.existsByUserUuid(userUuid.toString())) {
                        if (profiles.countActiveNickname(nickname) > 0) {
                            throw new ProfileException(ErrorCode.NICKNAME_TAKEN);
                        }
                        profiles.saveAndFlush(new UserProfile(userUuid, name.strip(), nickname, countryCode));
                    }
                    enqueueProfileCreated(userUuid, requestEventId, now);
                });
                return;
            } catch (ProfileException exception) {
                if (exception.errorCode() != ErrorCode.NICKNAME_TAKEN || attempt == DEFAULT_NICKNAME_ATTEMPTS) {
                    throw exception;
                }
            } catch (DataIntegrityViolationException exception) {
                // 닉네임이 겹쳤거나 같은 회원 프로필이 동시에 생겼다. 롤백됐으니 다음 시도에서 다시 확인한다.
                boolean retryable = isDuplicateOf(exception, NICKNAME_UNIQUE_KEY)
                        || isDuplicateOf(exception, PROFILE_UNIQUE_KEY);
                if (!retryable || attempt == DEFAULT_NICKNAME_ATTEMPTS) {
                    throw exception;
                }
            }
            suffix = (suffix + 1) % NICKNAME_SUFFIX_COUNT;
        }
    }

    private void enqueueProfileCreated(UUID userUuid, UUID requestEventId, LocalDateTime now) {
        if (outbox.existsByAggregateUuidAndEventTypeAndStatus(userUuid.toString(), ProfileCreated.TYPE,
                OutboxEvent.Status.PENDING)) {
            return;
        }
        var event = ProfileCreated.of(userUuid, requestEventId);
        outbox.save(new OutboxEvent(event.eventId().toString(), PROFILE_AGGREGATE, userUuid.toString(),
                ProfileCreated.TYPE, json.writeValueAsString(event), now));
    }

    private static boolean isDuplicateOf(DataIntegrityViolationException exception, Pattern key) {
        return exception.getMostSpecificCause() instanceof SQLException sql
                && sql.getErrorCode() == MYSQL_DUPLICATE_KEY && sql.getMessage() != null
                && key.matcher(sql.getMessage()).find();
    }

    public ProfileResult findActiveProfile(UUID userUuid) {
        return profiles.findByUserUuidAndDeletedAtIsNull(userUuid.toString())
                .map(profile -> new ProfileResult(profile.getUserUuid(), profile.getName(),
                        profile.getNickname(), profile.getCountryCode()))
                .orElseThrow(() -> new ProfileException(ErrorCode.PROFILE_NOT_FOUND));
    }

    public boolean isNicknameAvailable(String nickname) {
        return profiles.countActiveNickname(nickname.strip()) == 0;
    }

    public UserProfile create(UUID userUuid, String name, String nickname, String countryCode) {
        String normalizedNickname = nickname.strip();
        try {
            return transaction.execute(status -> {
                if (profiles.existsByUserUuid(userUuid.toString())) {
                    throw new ProfileException(ErrorCode.PROFILE_ALREADY_EXISTS);
                }
                if (profiles.countActiveNickname(normalizedNickname) > 0) {
                    throw new ProfileException(ErrorCode.NICKNAME_TAKEN);
                }
                return profiles.saveAndFlush(new UserProfile(userUuid, name.strip(), normalizedNickname, countryCode));
            });
        } catch (DataIntegrityViolationException exception) {
            if (!(exception.getMostSpecificCause() instanceof SQLException sql)
                    || sql.getErrorCode() != MYSQL_DUPLICATE_KEY || sql.getMessage() == null) {
                throw exception;
            }
            if (PROFILE_UNIQUE_KEY.matcher(sql.getMessage()).find()) {
                throw new ProfileException(ErrorCode.PROFILE_ALREADY_EXISTS);
            }
            if (NICKNAME_UNIQUE_KEY.matcher(sql.getMessage()).find()) {
                // Recheck with a fresh snapshot after the failed insert has rolled back.
                boolean profileExists = Boolean.TRUE.equals(
                        transaction.execute(status -> profiles.existsByUserUuid(userUuid.toString())));
                throw new ProfileException(profileExists ? ErrorCode.PROFILE_ALREADY_EXISTS : ErrorCode.NICKNAME_TAKEN);
            }
            throw exception;
        }
    }
}
