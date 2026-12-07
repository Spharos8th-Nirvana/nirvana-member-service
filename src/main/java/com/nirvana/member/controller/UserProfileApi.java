package com.nirvana.member.controller;

import com.nirvana.member.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.UUID;

interface UserProfileApi {
    @Operation(summary = "탈퇴 회원 프로필 익명화", description = "Auth가 탈퇴 처리 중 호출하는 내부 API입니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "익명화 완료"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "INVALID_REQUEST"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "PROFILE_NOT_FOUND")
    })
    void anonymize(UUID userUuid);

    record ErrorResponse(boolean success, Void data, ApiResponse.ApiError error) {
    }
}
