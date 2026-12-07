package com.nirvana.member.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.member.dto.request.RolePermissionUpdateRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.RolePermissionListResponse;
import com.nirvana.member.dto.response.RolePermissionResponse;
import com.nirvana.member.service.TempleRolePermissionService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 사찰 OWNER의 역할별 권한 조회·수정 (MEM-25~27). */
@RestController
@RequireAccountType(AccountType.OPERATOR)
@RequestMapping("/api/v1/temple-staff/{templeUuid}/role-permissions")
@RequiredArgsConstructor
class TempleRolePermissionController implements TempleRolePermissionApi {
    private final TempleRolePermissionService rolePermissions;

    @Override
    @GetMapping
    public ApiResponse<RolePermissionListResponse> list(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid) {
        return ApiResponse.ok(new RolePermissionListResponse(rolePermissions.list(account.accountId(), templeUuid)
                .stream().map(RolePermissionResponse::from).toList()));
    }

    @Override
    @PatchMapping("/{role}")
    public ApiResponse<RolePermissionResponse> update(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("role") String role,
            @Valid @RequestBody RolePermissionUpdateRequest request) {
        return ApiResponse.ok(RolePermissionResponse.from(
                rolePermissions.update(account.accountId(), templeUuid, role, request.changes())));
    }
}
