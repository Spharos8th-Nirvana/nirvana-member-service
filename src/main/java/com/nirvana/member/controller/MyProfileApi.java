package com.nirvana.member.controller;

import com.nirvana.member.dto.request.NicknameAvailabilityRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.NicknameAvailabilityResponse;
import com.nirvana.member.dto.response.ProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

interface MyProfileApi {
    @Operation(summary = "내 프로필 조회")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "내 프로필"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404",
                description = "PROFILE_NOT_FOUND")
    })
    ApiResponse<ProfileResponse> get(String token, String userId, String accountType);

    @Operation(summary = "닉네임 사용 가능 확인")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "닉네임 사용 가능 여부", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED 또는 INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN")
    })
    ApiResponse<NicknameAvailabilityResponse> checkNickname(
            String token, String userId, String accountType, NicknameAvailabilityRequest request);
}
