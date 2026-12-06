package com.nirvana.member.dto.request;

import com.nirvana.member.domain.FavoriteTargetType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 즐겨찾기 모아보기 요청 (MEM-43). 탭마다 targetType을 지정한다. */
public record FavoritePageRequest(
        @NotNull FavoriteTargetType targetType,
        @Min(0) Integer page,
        @Min(1) @Max(100) Integer size
) {
    public FavoritePageRequest {
        if (page == null) {
            page = 0;
        }
        if (size == null) {
            size = 20;
        }
    }

    @Schema(hidden = true)
    @AssertTrue(message = "조회 범위를 초과했습니다.")
    public boolean isOffsetSupported() {
        return (long) page * size <= Integer.MAX_VALUE;
    }
}
