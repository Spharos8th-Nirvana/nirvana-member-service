package com.nirvana.member.exception;

import com.nirvana.member.dto.response.ApiResponse.ErrorDetail;
import java.util.List;

public class ProfileException extends RuntimeException {
    private final ErrorCode errorCode;
    private final List<ErrorDetail> details;

    public ProfileException(ErrorCode errorCode) {
        this(errorCode, List.of());
    }

    /** 다른 서비스가 돌려준 필드 오류(예: Auth의 비밀번호 정책 위반)를 그대로 전달할 때 쓴다. */
    public ProfileException(ErrorCode errorCode, List<ErrorDetail> details) {
        super(errorCode.message());
        this.errorCode = errorCode;
        this.details = List.copyOf(details);
    }

    public ProfileException(ErrorCode errorCode, Throwable cause) {
        super(errorCode.message(), cause);
        this.errorCode = errorCode;
        this.details = List.of();
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public List<ErrorDetail> details() {
        return details;
    }
}
