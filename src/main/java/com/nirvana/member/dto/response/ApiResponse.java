package com.nirvana.member.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public record ApiResponse<T>(boolean success, T data, ApiError error) {
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static ApiResponse<Void> failure(String code, String message, String traceId) {
        return failure(code, message, traceId, List.of());
    }

    public static ApiResponse<Void> failure(String code, String message, String traceId, List<ErrorDetail> details) {
        return new ApiResponse<>(false, null, new ApiError(code, message, traceId, details));
    }

    public record ApiError(String code, String message, String traceId,
                           @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ErrorDetail> details) {
    }

    public record ErrorDetail(String field, String reason) {
    }
}
