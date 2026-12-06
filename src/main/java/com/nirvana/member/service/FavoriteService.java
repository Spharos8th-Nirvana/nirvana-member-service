package com.nirvana.member.service;

import com.nirvana.member.domain.Favorite;
import com.nirvana.member.domain.FavoriteTargetType;
import com.nirvana.member.repository.FavoriteRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사찰·프로그램 즐겨찾기 (MEM-40~44). 대상이 실제로 있는지는 아직 확인하지 않는다(#60 팀 결정).
 * 운영 종료·판매 종료 대상도 지우지 않고, 카드 내용과 상태 표시는 화면이 카탈로그 조회와 조합한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FavoriteService {
    private static final Sort RECENT_FIRST = Sort.by("createdAt", "id").descending();

    private final FavoriteRepository favorites;
    private final Clock clock;

    public Set<UUID> findFavoritedTargets(UUID userUuid, FavoriteTargetType targetType, List<UUID> targetUuids) {
        var targets = targetUuids.stream().map(UUID::toString).distinct().toList();
        return favorites.findFavoritedTargetUuids(userUuid.toString(), targetType, targets).stream()
                .map(UUID::fromString)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** 즐겨찾기를 추가한다. 이미 있으면 기존 행을 그대로 돌려주고 created는 false다. */
    @Transactional
    public AddResult add(UUID userUuid, FavoriteTargetType targetType, UUID targetUuid) {
        boolean created = favorites.insertIfAbsent(userUuid.toString(), targetType.name(), targetUuid.toString(),
                LocalDateTime.now(clock)) == 1;
        Favorite favorite = favorites.findByUserUuidAndTargetTypeAndTargetUuid(
                        userUuid.toString(), targetType, targetUuid.toString())
                .orElseThrow(() -> new IllegalStateException("추가한 즐겨찾기를 찾을 수 없다."));
        return new AddResult(favorite, created);
    }

    /** 즐겨찾기를 해제한다. 이미 없어도 성공이다 (MEM-41). */
    @Transactional
    public void remove(UUID userUuid, FavoriteTargetType targetType, UUID targetUuid) {
        favorites.deleteTarget(userUuid.toString(), targetType, targetUuid.toString());
    }

    /** 대상 종류(탭)별 최근 추가순 목록 (MEM-43). */
    public Page<Favorite> list(UUID userUuid, FavoriteTargetType targetType, int page, int size) {
        return favorites.findAllByUserUuidAndTargetType(userUuid.toString(), targetType,
                PageRequest.of(page, size, RECENT_FIRST));
    }

    public record AddResult(Favorite favorite, boolean created) {
    }
}
