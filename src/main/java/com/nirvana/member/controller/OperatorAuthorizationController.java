package com.nirvana.member.controller;

import com.nirvana.member.dto.request.OperatorAuthorizationRequest;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.dto.response.MembershipResponse;
import com.nirvana.member.dto.response.OperatorAuthorizationResponse;
import com.nirvana.member.service.OperatorAuthorizationService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 다른 서비스가 호출하는 운영자 인가 내부 API. 서비스 간 호출은 인증하지 않고 내부망으로만 연다. */
@RestController
@RequiredArgsConstructor
class OperatorAuthorizationController implements OperatorAuthorizationApi {
    private final OperatorAuthorizationService authorizations;

    @Override
    @PostMapping("/internal/operator-authorizations/check")
    public ApiResponse<OperatorAuthorizationResponse> check(@Valid @RequestBody OperatorAuthorizationRequest request) {
        return ApiResponse.ok(OperatorAuthorizationResponse.from(
                authorizations.check(request.operatorUuid(), request.templeUuid(), request.action())));
    }

    @Override
    @GetMapping("/internal/operators/{operatorUuid}/membership")
    public ApiResponse<MembershipResponse> membership(@PathVariable("operatorUuid") UUID operatorUuid) {
        return ApiResponse.ok(MembershipResponse.from(authorizations.findMembership(operatorUuid)));
    }
}
