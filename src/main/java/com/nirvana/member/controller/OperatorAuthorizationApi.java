package com.nirvana.member.controller;

import com.nirvana.member.dto.request.OperatorAuthorizationRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.MembershipResponse;
import com.nirvana.member.dto.response.OperatorAuthorizationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.UUID;

interface OperatorAuthorizationApi {
    @Operation(summary = "운영자 업무 권한 확인",
            description = "운영자가 사찰에서 action을 수행할 수 있는지 최신 소속·역할·권한으로 판단합니다. "
                    + "거부도 200이며 allowed=false와 reason(NOT_MEMBER, OTHER_TEMPLE, OWNER_ONLY, "
                    + "PERMISSION_NOT_CONFIGURED, PERMISSION_DENIED)을 돌려줍니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "허용 여부", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED 또는 INVALID_REQUEST(알 수 없는 action 포함)")
    })
    ApiResponse<OperatorAuthorizationResponse> check(OperatorAuthorizationRequest request);

    @Operation(summary = "운영자 소속 조회", description = "운영자의 현재 소속 사찰과 역할을 조회합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "소속 사찰과 역할", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "MEMBERSHIP_NOT_FOUND")
    })
    ApiResponse<MembershipResponse> membership(@Parameter(description = "운영자 UUID") UUID operatorUuid);
}
