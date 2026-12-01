package com.nirvana.member.service;

import com.nirvana.member.domain.FavoriteTargetType;
import com.nirvana.member.repository.FavoriteRepository;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FavoriteService {
    private final FavoriteRepository favorites;

    public Set<UUID> findFavoritedTargets(UUID userUuid, FavoriteTargetType targetType, List<UUID> targetUuids) {
        var targets = targetUuids.stream().map(UUID::toString).distinct().toList();
        return favorites.findFavoritedTargetUuids(userUuid.toString(), targetType, targets).stream()
                .map(UUID::fromString)
                .collect(Collectors.toUnmodifiableSet());
    }
}
