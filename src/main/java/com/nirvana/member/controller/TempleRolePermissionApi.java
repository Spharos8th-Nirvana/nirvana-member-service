package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.dto.request.RolePermissionUpdateRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.RolePermissionListResponse;
import com.nirvana.member.dto.response.RolePermissionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;

@SecurityRequirement(name = "bearerAuth")
interface TempleRolePermissionApi {
    @Operation(summary = "역할별 권한 조회",
            description = "사찰 OWNER가 MANAGER·STAFF·TRAINEE 역할별 권한을 조회합니다. 권한 설정이 없는 역할은 빠집니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "역할별 권한", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<RolePermissionListResponse> list(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid);

    @Operation(summary = "역할별 권한 수정",
            description = "사찰 OWNER가 MANAGER 또는 STAFF의 권한 중 보낸 항목만 바꿉니다. TRAINEE와 OWNER 전용 작업은 바꿀 수 없습니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "수정된 역할 권한", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED (TRAINEE·OWNER 지정, 빈 권한, 정의되지 않은 권한)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "ROLE_PERMISSION_NOT_FOUND")
    })
    ApiResponse<RolePermissionResponse> update(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid,
                                               @Parameter(description = "MANAGER 또는 STAFF") String role,
                                               RolePermissionUpdateRequest request);
}
