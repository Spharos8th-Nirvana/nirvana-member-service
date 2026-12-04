package com.nirvana.member.controller;

import com.nirvana.member.auth.AccountType;
import com.nirvana.member.auth.CurrentAccount;
import com.nirvana.member.auth.LoginAccount;
import com.nirvana.member.auth.RequireAccountType;
import com.nirvana.member.dto.request.StaffPageRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.StaffPageResponse;
import com.nirvana.member.dto.result.StaffResult;
import com.nirvana.member.service.TempleStaffService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequireAccountType(AccountType.OPERATOR)
@RequestMapping("/api/v1/temple-staff/{templeUuid}")
@RequiredArgsConstructor
class TempleStaffController {
    private final TempleStaffService staff;

    @Operation(summary = "사찰 직원 목록 조회")
    @GetMapping
    public ApiResponse<StaffPageResponse> list(
            @Parameter(hidden = true) @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @ParameterObject @Valid @ModelAttribute StaffPageRequest page) {
        return ApiResponse.ok(StaffPageResponse.from(
                staff.list(account.accountId(), templeUuid, page.page(), page.size())));
    }

    @Operation(summary = "사찰 직원 상세 조회")
    @GetMapping("/{operatorUuid}")
    public ApiResponse<StaffResult> get(
            @Parameter(hidden = true) @LoginAccount CurrentAccount account,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("operatorUuid") UUID operatorUuid) {
        return ApiResponse.ok(staff.get(account.accountId(), templeUuid, operatorUuid));
    }
}
