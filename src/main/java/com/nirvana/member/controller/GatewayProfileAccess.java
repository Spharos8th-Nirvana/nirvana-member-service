package com.nirvana.member.controller;

import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gateway가 전달한 계정 요청을 확인한다 (AUTH-36, 결정 34).
 * X-Internal-Token이 공유 시크릿과 같을 때만 X-User-Id와 X-Account-Type을 신뢰한다.
 */
@Slf4j
@Component
class GatewayProfileAccess {
    static final int MIN_SECRET_LENGTH = 32;

    // 시크릿이 설정되지 않았으면 null이고 모든 요청을 거부한다
    private final byte[] expectedDigest;

    GatewayProfileAccess(@Value("${member.access.internal-token-secret:}") String secret) {
        if (secret == null || secret.isBlank()) {
            log.warn("INTERNAL_TOKEN_SECRET이 설정되지 않았습니다. Gateway를 거치는 회원 API는 모두 401입니다.");
            this.expectedDigest = null;
            return;
        }
        if (secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("INTERNAL_TOKEN_SECRET은 " + MIN_SECRET_LENGTH + "자 이상이어야 합니다.");
        }
        this.expectedDigest = digest(secret);
    }

    UUID requireUser(String token, String userId, String accountType) {
        return requireAccount(token, userId, accountType, "USER");
    }

    UUID requireOperator(String token, String userId, String accountType) {
        return requireAccount(token, userId, accountType, "OPERATOR");
    }

    private UUID requireAccount(String token, String userId, String accountType, String requiredAccountType) {
        // 길이가 달라도 비교 시간이 같도록 해시끼리 비교한다
        if (expectedDigest == null || token == null || !MessageDigest.isEqual(expectedDigest, digest(token))) {
            throw invalidToken();
        }
        UUID userUuid = parseUserUuid(userId);
        if (!requiredAccountType.equals(accountType)) {
            throw new ProfileException(ErrorCode.FORBIDDEN);
        }
        return userUuid;
    }

    private static UUID parseUserUuid(String userId) {
        if (userId == null) {
            throw invalidToken();
        }
        try {
            UUID userUuid = UUID.fromString(userId);
            if (!userUuid.toString().equals(userId)) {
                throw invalidToken();
            }
            return userUuid;
        } catch (IllegalArgumentException exception) {
            throw invalidToken();
        }
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static ProfileException invalidToken() {
        return new ProfileException(ErrorCode.INVALID_INTERNAL_TOKEN);
    }
}
