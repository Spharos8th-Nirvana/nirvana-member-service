package com.nirvana.member.controller;

import com.nirvana.internalauth.AccountType;
import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.internalauth.LoginAccount;
import com.nirvana.internalauth.RequireAccountType;
import com.nirvana.member.dto.request.StaffCreateRequest;
import com.nirvana.member.dto.request.StaffPageRequest;
import com.nirvana.member.dto.request.StaffRoleChangeRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.StaffPageResponse;
import com.nirvana.member.dto.response.StaffRoleResponse;
import com.nirvana.member.dto.result.StaffResult;
import com.nirvana.member.service.TempleStaffService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 사찰 OWNER의 직원 관리 (MEM-07~18). OWNER 본인은 관리 대상이 아니므로 목록·상세·변경·해제에서 뺀다. */
@RestController
@RequireAccountType(AccountType.OPERATOR)
@RequestMapping("/api/v1/temple-staff/{templeUuid}")
@RequiredArgsConstructor
class TempleStaffController implements TempleStaffApi {
    private final TempleStaffService staff;

    @Override
    @GetMapping
    public ApiResponse<StaffPageResponse> list(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @Valid @ModelAttribute StaffPageRequest page) {
        return ApiResponse.ok(StaffPageResponse.from(
                staff.list(account.accountId(), templeUuid, page.page(), page.size())));
    }

    @Override
    @GetMapping("/{operatorUuid}")
    public ApiResponse<StaffResult> get(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("operatorUuid") UUID operatorUuid) {
        return ApiResponse.ok(staff.get(account.accountId(), templeUuid, operatorUuid));
    }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<StaffRoleResponse> create(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody StaffCreateRequest request) {
        return ApiResponse.ok(StaffRoleResponse.from(staff.create(account.accountId(), templeUuid, idempotencyKey,
                request.email(), request.password(), request.name())));
    }

    @Override
    @PatchMapping("/{operatorUuid}/role")
    public ApiResponse<StaffRoleResponse> changeRole(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("operatorUuid") UUID operatorUuid,
            @Valid @RequestBody StaffRoleChangeRequest request) {
        return ApiResponse.ok(StaffRoleResponse.from(
                staff.changeRole(account.accountId(), templeUuid, operatorUuid, request.templeRole())));
    }

    @Override
    @DeleteMapping("/{operatorUuid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(
            @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("operatorUuid") UUID operatorUuid) {
        staff.remove(account.accountId(), templeUuid, operatorUuid);
    }
}
