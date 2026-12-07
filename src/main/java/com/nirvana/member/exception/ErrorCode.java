package com.nirvana.member.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    NICKNAME_TAKEN(HttpStatus.CONFLICT, "이미 사용 중인 닉네임입니다."),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 형식을 확인해주세요."),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력값을 확인해주세요."),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED, "인증 정보를 확인해주세요."),
    INVALID_INTERNAL_TOKEN(HttpStatus.UNAUTHORIZED, "내부 인증 정보를 확인해주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),
    PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "프로필을 찾을 수 없습니다."),
    STAFF_NOT_FOUND(HttpStatus.NOT_FOUND, "사찰 직원을 찾을 수 없습니다."),
    ROLE_PERMISSION_NOT_FOUND(HttpStatus.NOT_FOUND, "역할 권한 설정을 찾을 수 없습니다."),
    MEMBERSHIP_NOT_FOUND(HttpStatus.NOT_FOUND, "사찰 소속 정보를 찾을 수 없습니다."),
    STAFF_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "이미 다른 사찰에 소속된 운영자입니다."),
    EMAIL_ALREADY_USED(HttpStatus.CONFLICT, "이미 사용 중인 이메일입니다."),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "같은 멱등 키로 다른 요청이 들어왔습니다."),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "일시적으로 처리할 수 없습니다. 잠시 후 다시 시도해주세요.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return name();
    }

    public String message() {
        return message;
    }
}
