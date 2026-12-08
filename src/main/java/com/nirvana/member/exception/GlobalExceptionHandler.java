package com.nirvana.member.exception;

import com.nirvana.internalauth.InternalAuthException;
import com.nirvana.member.dto.response.ApiResponse;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ProfileException.class)
    ResponseEntity<ApiResponse<Void>> profileError(ProfileException exception) {
        ErrorCode code = exception.errorCode();
        return ResponseEntity.status(code.status())
                .body(ApiResponse.failure(code.code(), code.message(), MDC.get("traceId"), exception.details()));
    }

    @ExceptionHandler(InternalAuthException.class)
    ResponseEntity<ApiResponse<Void>> internalAuthError(InternalAuthException exception) {
        return respond(switch (exception.reason()) {
            case INVALID_INTERNAL_TOKEN -> ErrorCode.INVALID_INTERNAL_TOKEN;
            case UNAUTHORIZED -> ErrorCode.AUTHENTICATION_REQUIRED;
            case FORBIDDEN -> ErrorCode.FORBIDDEN;
        });
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception instanceof MethodArgumentNotValidException invalid) {
            ErrorCode code = ErrorCode.VALIDATION_FAILED;
            var details = invalid.getBindingResult().getFieldErrors().stream()
                    .map(error -> new ApiResponse.ErrorDetail(error.getField(),
                            Objects.requireNonNullElse(error.getDefaultMessage(), code.message())))
                    .toList();
            var response = ApiResponse.failure(code.code(), code.message(), MDC.get("traceId"), details);
            return super.handleExceptionInternal(exception, response, headers, code.status(), request);
        }
        if (exception instanceof MethodArgumentTypeMismatchException
                || exception instanceof HttpMessageNotReadableException) {
            ErrorCode code = ErrorCode.INVALID_REQUEST;
            return super.handleExceptionInternal(exception, errorBody(code), headers, code.status(), request);
        }
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> unexpectedError(Exception exception) {
        log.error("Unexpected Member API error", exception);
        return respond(ErrorCode.INTERNAL_ERROR);
    }

    private ResponseEntity<ApiResponse<Void>> respond(ErrorCode code) {
        return ResponseEntity.status(code.status()).body(errorBody(code));
    }

    private ApiResponse<Void> errorBody(ErrorCode code) {
        return ApiResponse.failure(code.code(), code.message(), MDC.get("traceId"));
    }
}
