package com.nirvana.member.dto.request;

import com.nirvana.member.domain.FavoriteTargetType;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** 즐겨찾기 추가 요청 (MEM-40). */
public record FavoriteRequest(@NotNull FavoriteTargetType targetType, @NotNull UUID targetUuid) {
}
