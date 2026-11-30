package com.nirvana.member.controller;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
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
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class InternalTokenVerifier {
    private final Map<String, SigningKey> keys;
    private final String audience;

    InternalTokenVerifier(@Value("${member.access.gateway-public-key:}") String gatewayPublicKey,
            @Value("${member.access.gateway-key-id:}") String gatewayKeyId,
            @Value("${member.access.community-public-key:}") String communityPublicKey,
            @Value("${member.access.community-key-id:}") String communityKeyId,
            @Value("${spring.application.name}") String audience) {
        this.keys = Map.of(
                "gateway", new SigningKey(gatewayKeyId, createVerifier(gatewayPublicKey, "gateway")),
                "community-service", new SigningKey(communityKeyId, createVerifier(communityPublicKey, "community-service")));
        this.audience = audience;
    }

    JWTClaimsSet verify(String token, String allowedIssuer) {
        if (token == null) {
            throw invalidToken();
        }
        try {
            var jwt = SignedJWT.parse(token);
            var claims = jwt.getJWTClaimsSet();
            var issuer = claims.getIssuer();
            var key = issuer == null ? null : keys.get(issuer);
            var header = jwt.getHeader();
            if (key == null || key.verifier() == null || key.id().isBlank()
                    || !key.id().equals(header.getKeyID()) || !JWSAlgorithm.RS256.equals(header.getAlgorithm())
                    || !jwt.verify(key.verifier())) {
                throw invalidToken();
            }
            var issuedAt = claims.getIssueTime();
            var expiresAt = claims.getExpirationTime();
            var now = Instant.now();
            var jwtId = claims.getJWTID();
            if (!List.of(audience).equals(claims.getAudience())
                    || issuedAt == null || issuedAt.toInstant().isAfter(now)
                    || expiresAt == null || !expiresAt.toInstant().isAfter(now)
                    || expiresAt.toInstant().isAfter(issuedAt.toInstant().plusSeconds(60))
                    || jwtId == null || jwtId.isBlank()) {
                throw invalidToken();
            }
            if (!allowedIssuer.equals(issuer)) {
                throw new ProfileException(ErrorCode.FORBIDDEN);
            }
            return claims;
        } catch (ParseException | JOSEException | IllegalArgumentException exception) {
            throw invalidToken();
        }
    }

    private static RSASSAVerifier createVerifier(String publicKey, String issuer) {
        if (publicKey.isBlank()) {
            return null;
        }
        String base64 = publicKey.replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s+", "");
        try {
            var keySpec = new X509EncodedKeySpec(Base64.getDecoder().decode(base64));
            var key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(keySpec);
            return new RSASSAVerifier(key);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid Member RSA public key for " + issuer, exception);
        }
    }

    private static ProfileException invalidToken() {
        return new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
    }

    private record SigningKey(String id, RSASSAVerifier verifier) {
    }
}
