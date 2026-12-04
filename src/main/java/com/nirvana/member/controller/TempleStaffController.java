package com.nirvana.member.controller;

import com.nirvana.member.dto.request.StaffPageRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.StaffPageResponse;
import com.nirvana.member.dto.result.StaffResult;
import com.nirvana.member.service.TempleStaffService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/temple-staff/{templeUuid}")
@RequiredArgsConstructor
class TempleStaffController {
    private final GatewayProfileAccess access;
    private final TempleStaffService staff;

    @Operation(summary = "사찰 직원 목록 조회")
    @GetMapping
    public ApiResponse<StaffPageResponse> list(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType,
            @PathVariable("templeUuid") UUID templeUuid,
            @ParameterObject @Valid @ModelAttribute StaffPageRequest page) {
        UUID requester = access.requireOperator(token, userId, accountType);
        return ApiResponse.ok(StaffPageResponse.from(staff.list(requester, templeUuid, page.page(), page.size())));
    }

    @Operation(summary = "사찰 직원 상세 조회")
    @GetMapping("/{operatorUuid}")
    public ApiResponse<StaffResult> get(
            @RequestHeader(name = "X-Internal-Token", required = false) String token,
            @RequestHeader(name = "X-User-Id", required = false) String userId,
            @RequestHeader(name = "X-Account-Type", required = false) String accountType,
            @PathVariable("templeUuid") UUID templeUuid,
            @PathVariable("operatorUuid") UUID operatorUuid) {
        UUID requester = access.requireOperator(token, userId, accountType);
        return ApiResponse.ok(staff.get(requester, templeUuid, operatorUuid));
    }
}
