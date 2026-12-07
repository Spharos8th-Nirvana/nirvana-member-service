package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.dto.request.FavoriteStatusRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.FavoriteStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springdoc.core.annotations.ParameterObject;

@SecurityRequirement(name = "bearerAuth")
interface FavoriteApi {
    @Operation(summary = "즐겨찾기 여부 조회", description = "일반 회원의 사찰 또는 프로그램 즐겨찾기 여부를 최대 50건 조회합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "대상별 즐겨찾기 여부", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "VALIDATION_FAILED"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<FavoriteStatusResponse> getStatus(
            @Parameter(hidden = true) CurrentAccount account, @ParameterObject FavoriteStatusRequest request);
}
