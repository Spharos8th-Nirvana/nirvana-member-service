package com.nirvana.member.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record StaffPageRequest(@Min(0) Integer page, @Min(1) @Max(100) Integer size) {
    public StaffPageRequest {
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
