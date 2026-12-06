package com.nirvana.member.dto.response;

import com.nirvana.member.domain.Favorite;
import com.nirvana.member.domain.FavoriteTargetType;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

public record FavoriteResponse(FavoriteTargetType targetType, UUID targetUuid, Instant createdAt) {
    public static FavoriteResponse from(Favorite favorite) {
        return new FavoriteResponse(favorite.getTargetType(), favorite.getTargetUuid(),
                favorite.getCreatedAt().toInstant(ZoneOffset.UTC));
    }
}
