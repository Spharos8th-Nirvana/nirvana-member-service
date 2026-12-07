package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.dto.request.MyProfileUpdateRequest;
import com.nirvana.member.dto.request.NicknameAvailabilityRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.NicknameAvailabilityResponse;
import com.nirvana.member.dto.response.ProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@SecurityRequirement(name = "bearerAuth")
interface MyProfileApi {
    @Operation(summary = "내 프로필 조회")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "내 프로필"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "PROFILE_NOT_FOUND")
    })
    ApiResponse<ProfileResponse> get(@Parameter(hidden = true) CurrentAccount account);

    @Operation(summary = "내 프로필 수정",
            description = "이름·닉네임·국가 코드를 수정합니다. 닉네임이 바뀌면 UserProfileUpdated 이벤트를 발행합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "수정된 내 프로필"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED 또는 INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "PROFILE_NOT_FOUND"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
                description = "NICKNAME_TAKEN")
    })
    ApiResponse<ProfileResponse> update(
            @Parameter(hidden = true) CurrentAccount account, MyProfileUpdateRequest request);

    @Operation(summary = "닉네임 사용 가능 확인")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "닉네임 사용 가능 여부", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED 또는 INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<NicknameAvailabilityResponse> checkNickname(
            @Parameter(hidden = true) CurrentAccount account, NicknameAvailabilityRequest request);
}
