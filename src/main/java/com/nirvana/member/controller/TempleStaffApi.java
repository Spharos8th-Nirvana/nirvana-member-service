package com.nirvana.member.controller;

import com.nirvana.internalauth.CurrentAccount;
import com.nirvana.member.dto.request.StaffCreateRequest;
import com.nirvana.member.dto.request.StaffPageRequest;
import com.nirvana.member.dto.request.StaffRoleChangeRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.StaffPageResponse;
import com.nirvana.member.dto.response.StaffRoleResponse;
import com.nirvana.member.dto.result.StaffResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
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

    @Operation(summary = "사찰 직원 추가",
            description = "사찰 OWNER가 직원 로그인 이메일과 초기 비밀번호로 직원을 만듭니다. Auth에 운영자 계정을 만들고 "
                    + "TRAINEE 역할로 소속을 등록합니다. 같은 Idempotency-Key로 다시 보내면 처음 만든 직원을 그대로 돌려줍니다. "
                    + "비밀번호 정책 위반은 Auth의 필드 오류(details)를 그대로 전달합니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201",
                description = "직원 추가됨(role=TRAINEE)", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED(이메일 형식, 비밀번호 정책, 이름 형식, Idempotency-Key 100자 초과)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409",
                description = "EMAIL_ALREADY_USED, STAFF_ALREADY_ASSIGNED, IDEMPOTENCY_CONFLICT(같은 키에 다른 이메일)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
                description = "SERVICE_UNAVAILABLE(Auth 호출 실패)")
    })
    ApiResponse<StaffRoleResponse> create(
            @Parameter(hidden = true) CurrentAccount account, UUID templeUuid,
            @Parameter(in = ParameterIn.HEADER, name = "Idempotency-Key",
                    description = "중복 생성 방지 키(선택, 100자 이하). 재시도할 때 같은 값을 보냅니다.")
            String idempotencyKey,
            StaffCreateRequest request);

    @Operation(summary = "사찰 직원 역할 변경",
            description = "사찰 OWNER가 본인 사찰 직원의 역할을 MANAGER, STAFF, TRAINEE 중 하나로 바꿉니다. OWNER 지정은 할 수 없습니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                description = "바뀐 역할", useReturnTypeSchema = true),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400",
                description = "VALIDATION_FAILED(OWNER 지정, 정의되지 않은 역할)"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "STAFF_NOT_FOUND")
    })
    ApiResponse<StaffRoleResponse> changeRole(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid,
                                              UUID operatorUuid, StaffRoleChangeRequest request);

    @Operation(summary = "사찰 직원 소속 해제",
            description = "사찰 OWNER가 본인 사찰 직원을 소속 해제합니다. Auth 운영자 계정을 지워 모든 세션을 끊고 소속을 지웁니다. "
                    + "다른 서비스의 업무 기록에 남은 운영자 UUID는 유지됩니다.")
    @ApiResponses({
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "204", description = "소속 해제됨"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401",
                description = "AUTHENTICATION_REQUIRED 또는 INVALID_INTERNAL_TOKEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "FORBIDDEN"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "STAFF_NOT_FOUND"),
        @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
                description = "SERVICE_UNAVAILABLE(Auth 호출 실패, 소속은 그대로)")
    })
    void remove(@Parameter(hidden = true) CurrentAccount account, UUID templeUuid, UUID operatorUuid);
}
