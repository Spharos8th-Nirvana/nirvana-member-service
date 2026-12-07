package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.dto.request.StaffPageRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.StaffPageResponse;
import com.nirvana.member.dto.result.StaffResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;

@SecurityRequirement(name = "bearerAuth")
interface TempleStaffApi {
    @Operation(summary = "사찰 직원 목록 조회",
            description = "사찰 OWNER가 본인 사찰 직원(OWNER 제외)을 최근 소속순으로 페이지 조회합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "직원 목록", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "VALIDATION_FAILED"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<StaffPageResponse> list(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid,
                                        @ParameterObject StaffPageRequest page);

    @Operation(summary = "사찰 직원 상세 조회", description = "사찰 OWNER가 본인 사찰 직원의 소속과 현재 역할을 조회합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "직원 상세", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "STAFF_NOT_FOUND")
    })
    ApiResponse<StaffResult> get(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid,
                                 UUID operatorUuid);
}
