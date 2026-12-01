package com.nirvana.member.dto.request;

import com.nirvana.member.domain.FavoriteTargetType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record FavoriteStatusRequest(
        @NotNull FavoriteTargetType targetType,
        @NotEmpty @Size(max = 50) List<@NotNull UUID> targetUuids
) {
}
