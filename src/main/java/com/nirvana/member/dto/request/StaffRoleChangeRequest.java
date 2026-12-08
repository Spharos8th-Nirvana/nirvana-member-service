package com.nirvana.member.dto.request;

import com.nirvana.member.domain.TempleRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** 직원 역할 변경 요청 (MEM-13). OWNER나 정의되지 않은 값은 VALIDATION_FAILED다. */
public record StaffRoleChangeRequest(
        @Schema(description = "바꿀 역할", allowableValues = {"MANAGER", "STAFF", "TRAINEE"}, example = "STAFF")
        @NotBlank @Pattern(regexp = "MANAGER|STAFF|TRAINEE", message = "MANAGER, STAFF, TRAINEE 중 하나여야 합니다.")
        String role
) {
    /** 검증을 통과한 요청에서만 호출한다. */
    public TempleRole templeRole() {
        return TempleRole.valueOf(role);
    }
}
