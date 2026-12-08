package com.nirvana.member.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nirvana.internalauth.InternalAuthFilter;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;

class AuthStaffAccountClientTest {
    private static final String SECRET = "test-internal-token-secret-0123456789";
    private final UUID operatorUuid = UUID.randomUUID();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> token = new AtomicReference<>();
    private final AtomicReference<String> idempotencyKey = new AtomicReference<>();
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final LoadBalancerClient loadBalancer = mock(LoadBalancerClient.class);
    private HttpServer server;
    private AuthStaffAccountClient client;
    private int status;
    private String body;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                method.set(exchange.getRequestMethod());
                path.set(exchange.getRequestURI().getPath());
                token.set(exchange.getRequestHeaders().getFirst(InternalAuthFilter.INTERNAL_TOKEN));
                idempotencyKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                if (bytes.length == 0) {
                    exchange.sendResponseHeaders(status, -1);
                } else {
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                }
            }
        });
        server.start();
        client = new AuthStaffAccountClient("http://127.0.0.1:" + server.getAddress().getPort() + "/",
                SECRET, loadBalancer);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void createsStaffAccountWithIdempotencyKey() {
        respond(201, """
                {"success":true,"data":{"operatorUuid":"%s","status":"ACTIVE"},"error":null}
                """.formatted(operatorUuid));

        assertThat(client.create("key-1", "staff@temple.kr", "Temple!2026", "김직원")).isEqualTo(operatorUuid);
        assertThat(method.get()).isEqualTo("POST");
        assertThat(path.get()).isEqualTo("/internal/operators/staff");
        assertThat(token.get()).isEqualTo(SECRET);
        assertThat(idempotencyKey.get()).isEqualTo("key-1");
        assertThat(requestBody.get()).contains("\"email\":\"staff@temple.kr\"").contains("\"password\":\"Temple!2026\"")
                .contains("\"name\":\"김직원\"");
        verifyNoInteractions(loadBalancer);
    }

    @Test
    void passesThroughOwnerFacingCreationErrors() {
        respond(409, error("EMAIL_ALREADY_USED", ""));
        assertCreateFails(ErrorCode.EMAIL_ALREADY_USED);

        respond(409, error("IDEMPOTENCY_CONFLICT", ""));
        assertCreateFails(ErrorCode.IDEMPOTENCY_CONFLICT);

        respond(400, error("VALIDATION_FAILED",
                ",\"details\":[{\"field\":\"passwordCompositionValid\",\"reason\":\"조합 오류\"}]"));
        assertThatThrownBy(() -> client.create("k", "staff@temple.kr", "weak", "김직원"))
                .isInstanceOfSatisfying(ProfileException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(exception.details()).singleElement()
                            .satisfies(detail -> assertThat(detail.field()).isEqualTo("passwordCompositionValid"));
                });
    }

    @Test
    void treatsOtherCreationFailuresAsUnavailable() {
        respond(401, error("INVALID_INTERNAL_TOKEN", ""));
        assertCreateFails(ErrorCode.SERVICE_UNAVAILABLE);

        respond(500, "{}");
        assertCreateFails(ErrorCode.SERVICE_UNAVAILABLE);

        respond(201, "{\"success\":true,\"data\":null,\"error\":null}");
        assertCreateFails(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @Test
    void deletesStaffAccountAndTreatsMissingAccountAsDeleted() {
        respond(204, "");
        assertThatCode(() -> client.delete(operatorUuid)).doesNotThrowAnyException();
        assertThat(method.get()).isEqualTo("DELETE");
        assertThat(path.get()).isEqualTo("/internal/operators/staff/" + operatorUuid);
        assertThat(token.get()).isEqualTo(SECRET);

        respond(404, error("OPERATOR_NOT_FOUND", ""));
        assertThatCode(() -> client.delete(operatorUuid)).doesNotThrowAnyException();
    }

    @Test
    void treatsOtherDeletionFailuresAsUnavailable() {
        respond(404, error("NOT_FOUND", ""));
        assertDeleteUnavailable(client);

        respond(503, "{}");
        assertDeleteUnavailable(client);
    }

    @Test
    void discoversAuthWithoutExplicitAddress() {
        when(loadBalancer.choose("auth-service")).thenReturn(new DefaultServiceInstance(
                "auth-1", "auth-service", "127.0.0.1", server.getAddress().getPort(), false));
        respond(204, "");

        var discovered = new AuthStaffAccountClient("", SECRET, loadBalancer);
        assertThatCode(() -> discovered.delete(operatorUuid)).doesNotThrowAnyException();
        assertThat(path.get()).isEqualTo("/internal/operators/staff/" + operatorUuid);
    }

    @Test
    void isUnavailableWithoutAuthInstance() {
        assertDeleteUnavailable(new AuthStaffAccountClient("", SECRET, loadBalancer));
    }

    private void respond(int status, String body) {
        this.status = status;
        this.body = body;
    }

    private static String error(String code, String extra) {
        return "{\"success\":false,\"data\":null,\"error\":{\"code\":\"%s\",\"message\":\"x\",\"traceId\":\"t\"%s}}"
                .formatted(code, extra);
    }

    private void assertCreateFails(ErrorCode expected) {
        assertThatThrownBy(() -> client.create("k", "staff@temple.kr", "Temple!2026", "김직원"))
                .isInstanceOfSatisfying(ProfileException.class,
                        exception -> assertThat(exception.errorCode()).isEqualTo(expected));
    }

    private void assertDeleteUnavailable(AuthStaffAccountClient target) {
        assertThatThrownBy(() -> target.delete(operatorUuid)).isInstanceOfSatisfying(ProfileException.class,
                exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    }
}
