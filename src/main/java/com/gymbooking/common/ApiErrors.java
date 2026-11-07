package com.gymbooking.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
public class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);
    private final ObjectMapper mapper;

    public ApiErrors(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @ExceptionHandler(Api.Failure.class)
    public ResponseEntity<Api.Error> business(Api.Failure failure) {
        return ResponseEntity.status(failure.status()).body(failure.error());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Api.Error> invalidFields(MethodArgumentNotValidException exception) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fields.putIfAbsent(error.getField(), error.isBindingFailure()
                        ? "has an invalid value" : error.getDefaultMessage()));
        return invalid(fields);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Api.Error> invalidParameters(HandlerMethodValidationException exception) {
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
    public ResponseEntity<Api.Error> invalidType(MethodArgumentTypeMismatchException exception) {
        return invalid(Map.of(exception.getName(), "has an invalid value"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Api.Error> unreadableBody() {
        return invalid(Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Api.Error> other(Exception exception, HttpServletRequest request) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            Api.Error body = switch (error.getStatusCode().value()) {
                case 404 -> new Api.Error("NOT_FOUND", "Route not found.");
                case 405 -> new Api.Error("METHOD_NOT_ALLOWED", "Method is not allowed for this route.");
                case 406 -> new Api.Error("NOT_ACCEPTABLE", "The API responds with JSON.");
                case 415 -> new Api.Error("UNSUPPORTED_MEDIA_TYPE", "Send a JSON request body.");
                default -> new Api.Error("VALIDATION_FAILED", "Check the request body and parameters.");
            };
            return ResponseEntity.status(error.getStatusCode()).headers(error.getHeaders())
                    .contentType(MediaType.APPLICATION_JSON).body(body);
        }
        return ResponseEntity.internalServerError().body(unexpected(request.getMethod(), exception));
    }

    public Api.Error unexpected(String method, Exception exception) {
        String errorId = UUID.randomUUID().toString();
        log.error("Unexpected request error errorId={} method={} type={}",
                errorId, method, exception.getClass().getName());
        return new Api.Error("INTERNAL_ERROR", "Unexpected server error. Reference: " + errorId);
    }

    public void write(HttpServletResponse response, HttpStatus status, Api.Error error) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), error);
    }

    private ResponseEntity<Api.Error> invalid(Map<String, String> fields) {
        return ResponseEntity.badRequest().body(new Api.Error("VALIDATION_FAILED", "Check request fields.", fields));
    }
}
