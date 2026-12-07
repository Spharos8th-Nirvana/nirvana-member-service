package com.nirvana.member.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 직원 추가 요청 (MEM-09). 초기 비밀번호 정책(AUTH-15)은 Auth가 검증하고, 위반이면 Auth의 필드 오류를 그대로 전달한다.
 */
public record StaffCreateRequest(
        @Schema(description = "직원 로그인 이메일", example = "staff@temple.kr")
        @NotBlank @Email @Size(max = 255) String email,
        @Schema(description = "초기 비밀번호. 8~64자, 영문 대·소문자·숫자·특수문자 모두 포함", example = "Temple!2026")
        @NotBlank @Size(max = 64) @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password
) {
    @Override
    public String toString() {
        return "StaffCreateRequest";
    }
}
