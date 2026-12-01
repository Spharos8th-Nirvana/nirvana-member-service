package com.nirvana.member.controller;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.text.ParseException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class GatewayProfileAccess {
    private final RSASSAVerifier verifier;
    private final String keyId;
    private final String audience;

    GatewayProfileAccess(@Value("${member.access.gateway-public-key:}") String publicKey,
            @Value("${member.access.gateway-key-id:}") String keyId,
            @Value("${spring.application.name}") String audience) {
        this.keyId = keyId;
        this.audience = audience;
        this.verifier = publicKey.isBlank() ? null : createVerifier(publicKey);
    }

    UUID requireUser(String token, String userId, String accountType) {
        if (verifier == null || keyId.isBlank() || token == null) {
            throw invalidToken();
        }
        try {
            var jwt = SignedJWT.parse(token);
            var header = jwt.getHeader();
            if (!JWSAlgorithm.RS256.equals(header.getAlgorithm()) || !keyId.equals(header.getKeyID())
                    || !jwt.verify(verifier)) {
                throw invalidToken();
            }
            var claims = jwt.getJWTClaimsSet();
            var issuedAt = claims.getIssueTime();
            var expiresAt = claims.getExpirationTime();
            var now = Instant.now();
            var subject = claims.getSubject();
            var signedAccountType = claims.getStringClaim("accountType");
            var jwtId = claims.getJWTID();
            if (!"gateway".equals(claims.getIssuer()) || !List.of(audience).equals(claims.getAudience())
                    || issuedAt == null || issuedAt.toInstant().isAfter(now)
                    || expiresAt == null || !expiresAt.toInstant().isAfter(now)
                    || expiresAt.toInstant().isAfter(issuedAt.toInstant().plusSeconds(60))
                    || jwtId == null || jwtId.isBlank()
                    || subject == null || !subject.equals(userId)
                    || signedAccountType == null || !signedAccountType.equals(accountType)) {
                throw invalidToken();
            }
            UUID userUuid = UUID.fromString(subject);
            if (!userUuid.toString().equals(subject)) {
                throw invalidToken();
            }
            if (!"USER".equals(signedAccountType)) {
                throw new ProfileException(ErrorCode.FORBIDDEN);
            }
            return userUuid;
        } catch (ParseException | JOSEException | IllegalArgumentException exception) {
            throw invalidToken();
        }
    }

    private static RSASSAVerifier createVerifier(String publicKey) {
        String base64 = publicKey.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s+", "");
        try {
            var keySpec = new X509EncodedKeySpec(Base64.getDecoder().decode(base64));
            var key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(keySpec);
            return new RSASSAVerifier(key);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid Member Gateway RSA public key", exception);
        }
    }

    private static ProfileException invalidToken() {
        return new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
    }
}
