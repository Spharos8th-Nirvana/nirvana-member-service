package com.nirvana.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GatewayProfileAccessTest {
    private static final String SECRET = "test-internal-token-secret-0123456789";
    private static final UUID USER_UUID = UUID.fromString("74497355-d7cb-494f-8220-e9eb186c1e8c");

    @Test
    void trustsGatewayHeadersWhenSecretMatches() {
        var access = new GatewayProfileAccess(SECRET);

        assertThat(access.requireUser(SECRET, USER_UUID.toString(), "USER")).isEqualTo(USER_UUID);
    }

    @Test
    void rejectsEveryRequestWhenSecretIsNotConfigured() {
        var access = new GatewayProfileAccess("");

        assertThatThrownBy(() -> access.requireUser("", USER_UUID.toString(), "USER"))
                .isInstanceOfSatisfying(ProfileException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.INVALID_INTERNAL_TOKEN));
    }

    @Test
    void refusesToStartWithShortSecret() {
        assertThatThrownBy(() -> new GatewayProfileAccess("x".repeat(GatewayProfileAccess.MIN_SECRET_LENGTH - 1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void checksSecretBeforeAccountType() {
        var access = new GatewayProfileAccess(SECRET);

        assertThatThrownBy(() -> access.requireUser("wrong", USER_UUID.toString(), "OPERATOR"))
                .isInstanceOfSatisfying(ProfileException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.INVALID_INTERNAL_TOKEN));
        assertThatThrownBy(() -> access.requireUser(SECRET, USER_UUID.toString(), "OPERATOR"))
                .isInstanceOfSatisfying(ProfileException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }
}
