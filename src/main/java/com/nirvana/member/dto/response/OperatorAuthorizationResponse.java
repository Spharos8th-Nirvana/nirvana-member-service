package com.nirvana.member.dto.response;

import com.nirvana.member.domain.TempleRole;
import com.nirvana.member.dto.result.AuthorizationResult;

public record OperatorAuthorizationResponse(boolean allowed, TempleRole role, AuthorizationResult.DenyReason reason) {
    public static OperatorAuthorizationResponse from(AuthorizationResult result) {
        return new OperatorAuthorizationResponse(result.allowed(), result.role(), result.reason());
    }
}
