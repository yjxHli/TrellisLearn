package com.trellislearn.common.error;

import com.trellislearn.common.logging.SensitiveDataRedactor;
import com.trellislearn.common.web.TraceIdFilter;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

/**
 * 统一异常映射（plan.md 4.5）：响应只暴露 code/message/traceId/details，
 * 未知异常不外泄堆栈、SQL、密钥或服务商完整响应。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String INTERNAL_ERROR_MESSAGE = "服务器内部错误";

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex) {
        ErrorCode errorCode = ex.errorCode();
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(errorCode.status());
        if (ex instanceof RateLimitException rateLimit) {
            builder.header("Retry-After", String.valueOf(rateLimit.retryAfterSeconds()));
        }
        return builder.body(ApiErrorResponse.of(errorCode.name(), ex.getMessage(), currentTraceId()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        return validationFailure(ex.getBindingResult().getFieldErrors());
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiErrorResponse> handleBindException(BindException ex) {
        return validationFailure(ex.getBindingResult().getFieldErrors());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        List<ApiErrorResponse.FieldViolation> details = ex.getConstraintViolations().stream()
                .map(this::toViolation)
                .toList();
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(new ApiErrorResponse(ErrorCode.VALIDATION_FAILED.name(), "请求参数校验失败",
                        currentTraceId(), details));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> handleMalformedRequest(Exception ex) {
        return ResponseEntity.status(ErrorCode.INVALID_INPUT.status())
                .body(ApiErrorResponse.of(ErrorCode.INVALID_INPUT.name(), "请求参数格式错误", currentTraceId()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex) {
        String traceId = currentTraceId();
        log.error("未处理异常 traceId={} type={} message={}", traceId, ex.getClass().getName(),
                SensitiveDataRedactor.redact(ex.getMessage()));
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.status())
                .body(ApiErrorResponse.of(ErrorCode.INTERNAL_ERROR.name(), INTERNAL_ERROR_MESSAGE, traceId));
    }

    private ResponseEntity<ApiErrorResponse> validationFailure(List<FieldError> fieldErrors) {
        List<ApiErrorResponse.FieldViolation> details = fieldErrors.stream()
                .map(error -> new ApiErrorResponse.FieldViolation(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.status(ErrorCode.VALIDATION_FAILED.status())
                .body(new ApiErrorResponse(ErrorCode.VALIDATION_FAILED.name(), "请求参数校验失败",
                        currentTraceId(), details));
    }

    private ApiErrorResponse.FieldViolation toViolation(ConstraintViolation<?> violation) {
        return new ApiErrorResponse.FieldViolation(violation.getPropertyPath().toString(), violation.getMessage());
    }

    private String currentTraceId() {
        return TraceIdFilter.currentTraceId();
    }
}
