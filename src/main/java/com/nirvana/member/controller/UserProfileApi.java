package com.nirvana.member.controller;

import com.nirvana.member.dto.request.UserProfileLookupRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.UserProfileNameResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.List;
import java.util.UUID;

interface UserProfileApi {
    @Operation(summary = "회원 이름 일괄 조회", description = "회원 UUID로 삭제되지 않은 프로필의 이름을 조회하는 내부 API입니다.")
    ApiResponse<List<UserProfileNameResponse>> lookup(UserProfileLookupRequest request);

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
