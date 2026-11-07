package com.gymbooking.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class ApiErrors {
    private final ObjectMapper mapper;

    @ExceptionHandler(ApiFailure.class)
    public ResponseEntity<ApiError> business(ApiFailure failure) {
        return ResponseEntity.status(failure.getStatus()).body(failure.getError());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidFields(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fields.putIfAbsent(error.getField(), error.isBindingFailure()
                        ? "has an invalid value" : error.getDefaultMessage()));
        return invalid(fields);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> invalidParameters(HandlerMethodValidationException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getParameterValidationResults().forEach(result -> {
            if (result instanceof ParameterErrors nested) {
                nested.getFieldErrors().forEach(error ->
                        fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
                return;
            }
            result.getResolvableErrors().forEach(error -> fields.putIfAbsent(
                    result.getMethodParameter().getParameterName(), error.getDefaultMessage()));
        });
        return invalid(fields);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> invalidType(MethodArgumentTypeMismatchException exception) {
        return invalid(Map.of(exception.getName(), "has an invalid value"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableBody() {
        return invalid(Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> other(Exception exception, HttpServletRequest request) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            ApiError body = switch (error.getStatusCode().value()) {
                case 404 -> Api.error("NOT_FOUND", "Route not found.");
                case 405 -> Api.error("METHOD_NOT_ALLOWED", "Method is not allowed for this route.");
                case 406 -> Api.error("NOT_ACCEPTABLE", "The API responds with JSON.");
                case 415 -> Api.error("UNSUPPORTED_MEDIA_TYPE", "Send a JSON request body.");
                default -> Api.error("VALIDATION_FAILED", "Check the request body and parameters.");
            };
            return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                    .contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return ResponseEntity.internalServerError().body(unexpected(request.getMethod(), exception));
    }

    public ApiError unexpected(String method, Exception exception) {
        String errorId = UUID.randomUUID().toString();
        log.error("Unexpected request error errorId={} method={} type={}",
                errorId, method, exception.getClass().getName());
        return Api.error("INTERNAL_ERROR", "Unexpected server error. Reference: " + errorId);
    }

    public void write(HttpServletResponse response, HttpStatus status, ApiError error) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), error);
    }

    private ResponseEntity<ApiError> invalid(Map<String, String> fields) {
        return ResponseEntity.badRequest().body(new ApiError("VALIDATION_FAILED", "Check request fields.", fields));
    }
}
