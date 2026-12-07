package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.domain.FavoriteTargetType;
import com.nirvana.member.dto.request.FavoritePageRequest;
import com.nirvana.member.dto.request.FavoriteRequest;
import com.nirvana.member.dto.request.FavoriteStatusRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.FavoritePageResponse;
import com.nirvana.member.dto.response.FavoriteResponse;
import com.nirvana.member.dto.response.FavoriteStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;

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

    @Operation(summary = "즐겨찾기 추가",
            description = "사찰 또는 프로그램을 즐겨찾기에 추가합니다. 이미 있으면 200으로 기존 즐겨찾기를 돌려줍니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "새로 추가함", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "이미 추가돼 있음", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "VALIDATION_FAILED 또는 INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ResponseEntity<ApiResponse<FavoriteResponse>> add(
            @Parameter(hidden = true) CurrentAccount account, FavoriteRequest request);

    @Operation(summary = "즐겨찾기 해제", description = "즐겨찾기를 해제합니다. 이미 없어도 204입니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "해제함"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    void remove(@Parameter(hidden = true) CurrentAccount account, FavoriteTargetType targetType, UUID targetUuid);

    @Operation(summary = "즐겨찾기 모아보기",
            description = "사찰 또는 프로그램 탭의 즐겨찾기를 최근 추가순으로 페이지 조회합니다. 카드 내용은 카탈로그 조회와 조합합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "즐겨찾기 목록", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "VALIDATION_FAILED"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<FavoritePageResponse> list(
            @Parameter(hidden = true) CurrentAccount account, @ParameterObject FavoritePageRequest request);
}
