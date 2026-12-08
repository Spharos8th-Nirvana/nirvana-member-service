package com.nirvana.member.client;

import com.nirvana.internalauth.InternalAuthFilter;
import com.nirvana.member.dto.response.ApiResponse;
import com.nirvana.member.exception.ErrorCode;
import com.nirvana.member.exception.ProfileException;
import com.nirvana.member.service.StaffAccountGateway;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Auth POST·DELETE /internal/operators/staff. 공통 내부 토큰(X-Internal-Token)으로 인증한다.
 * Auth의 4xx 업무 코드 중 OWNER 화면에 그대로 보여 줄 코드만 전달하고, 나머지 실패는 SERVICE_UNAVAILABLE로 바꾼다.
 */
@Slf4j
@Component
class AuthStaffAccountClient implements StaffAccountGateway {
    private static final String AUTH_SERVICE_ID = "auth-service";
    private static final String STAFF_PATH = "/internal/operators/staff";
    private static final Map<String, ErrorCode> PASS_THROUGH = Map.of(
            "VALIDATION_FAILED", ErrorCode.VALIDATION_FAILED,
            "EMAIL_ALREADY_USED", ErrorCode.EMAIL_ALREADY_USED,
            "IDEMPOTENCY_CONFLICT", ErrorCode.IDEMPOTENCY_CONFLICT);

    private final RestClient client;
    private final LoadBalancerClient loadBalancer;
    private final String baseUrl;

    AuthStaffAccountClient(@Value("${member.auth.base-url:}") String baseUrl,
                           @Value("${INTERNAL_TOKEN_SECRET}") String internalTokenSecret,
                           LoadBalancerClient loadBalancer) {
        this.baseUrl = baseUrl.strip().replaceFirst("/+$", "");
        this.loadBalancer = loadBalancer;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().requestFactory(factory)
                .defaultHeader(InternalAuthFilter.INTERNAL_TOKEN, internalTokenSecret).build();
    }

    @Override
    public UUID create(String idempotencyKey, String email, String password, String name) {
        try {
            var response = client.post().uri(authBaseUrl() + STAFF_PATH)
                    .header("Idempotency-Key", idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CreateRequest(email, password, name))
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<CreateResponse>>() {});
            if (response == null || !response.success() || response.data() == null
                    || response.data().operatorUuid() == null) {
                log.warn("Auth staff account creation returned no account. step=STAFF_ACCOUNT_CREATE");
                throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE);
            }
            return response.data().operatorUuid();
        } catch (HttpClientErrorException exception) {
            var error = errorOf(exception);
            var code = error.map(ApiResponse.ApiError::code).map(PASS_THROUGH::get);
            if (code.isPresent()) {
                if (code.get() == ErrorCode.IDEMPOTENCY_CONFLICT) {
                    log.error("Auth rejected staff creation with IDEMPOTENCY_CONFLICT. step=STAFF_ACCOUNT_CREATE");
                }
                List<ApiResponse.ErrorDetail> details = error.map(ApiResponse.ApiError::details)
                        .orElse(List.of());
                throw new ProfileException(code.get(), details == null ? List.of() : details);
            }
            log.warn("Auth staff account creation failed. step=STAFF_ACCOUNT_CREATE status={}",
                    exception.getStatusCode().value());
            throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE, exception);
        } catch (RestClientException exception) {
            log.warn("Auth staff account creation failed. step=STAFF_ACCOUNT_CREATE cause={}",
                    exception.getClass().getSimpleName());
            throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE, exception);
        }
    }

    @Override
    public void delete(UUID operatorUuid) {
        try {
            client.delete().uri(authBaseUrl() + STAFF_PATH + "/{operatorUuid}", operatorUuid)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound exception) {
            if (errorOf(exception).map(ApiResponse.ApiError::code).filter("OPERATOR_NOT_FOUND"::equals).isPresent()) {
                log.info("Staff account already deleted in Auth. operatorUuid={}", operatorUuid);
                return;
            }
            log.warn("Auth staff account deletion failed. step=STAFF_ACCOUNT_DELETE status=404");
            throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE, exception);
        } catch (RestClientException exception) {
            log.warn("Auth staff account deletion failed. step=STAFF_ACCOUNT_DELETE cause={}",
                    exception.getClass().getSimpleName());
            throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE, exception);
        }
    }

    private String authBaseUrl() {
        if (!baseUrl.isEmpty()) {
            return baseUrl;
        }
        var instance = loadBalancer.choose(AUTH_SERVICE_ID);
        if (instance == null) {
            log.warn("Auth staff account API unavailable: no instance for {}", AUTH_SERVICE_ID);
            throw new ProfileException(ErrorCode.SERVICE_UNAVAILABLE);
        }
        return instance.getUri().toString();
    }

    private static Optional<ApiResponse.ApiError> errorOf(HttpClientErrorException exception) {
        try {
            var body = exception.getResponseBodyAs(new ParameterizedTypeReference<ApiResponse<Void>>() {});
            return Optional.ofNullable(body).map(ApiResponse::error);
        } catch (RuntimeException parseFailure) {
            return Optional.empty();
        }
    }

    private record CreateRequest(String email, String password, String name) {
        @Override
        public String toString() {
            return "CreateRequest";
        }
    }

    private record CreateResponse(UUID operatorUuid, String status) {
    }
}
