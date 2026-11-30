package com.nirvana.member.controller;

import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import java.text.ParseException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class GatewayProfileAccess {
    private final InternalTokenVerifier tokens;

    UUID requireUser(String token, String userId, String accountType) {
        var claims = tokens.verify(token, "gateway");
        try {
            var subject = claims.getSubject();
            var signedAccountType = claims.getStringClaim("accountType");
            if (subject == null || !subject.equals(userId)
                    || signedAccountType == null || !signedAccountType.equals(accountType)) {
                throw new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
            }
            UUID userUuid = UUID.fromString(subject);
            if (!userUuid.toString().equals(subject)) {
                throw new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
            }
            if (!"USER".equals(signedAccountType)) {
                throw new ProfileException(ErrorCode.FORBIDDEN);
            }
            return userUuid;
        } catch (ParseException | IllegalArgumentException exception) {
            throw new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
        }
    }
}
