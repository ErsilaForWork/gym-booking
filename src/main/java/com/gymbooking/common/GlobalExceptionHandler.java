package com.gymbooking.common;

import com.gymbooking.common.exception.BusinessException;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private final ObjectMapper mapper;

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiError> handleBusinessException(BusinessException failure, HttpServletRequest request) {
        ApiError body = ApiError.from(failure);
        rejected(request, failure.getStatus(), body);
        return ResponseEntity.status(failure.getStatus()).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(Exception failure, HttpServletRequest request) {
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_JSON)
                .body(unexpected(request, failure));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException failure,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        addFieldErrors(failure.getBindingResult(), fields);
        return validation(failure, headers, status, request, fields);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException failure,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (failure.isForReturnValue()) {
            return handleExceptionInternal(failure, null, headers, status, request);
        }
        Map<String, String> fields = new LinkedHashMap<>();
        failure.getParameterValidationResults().forEach(result -> {
            if (result instanceof ParameterErrors nested) {
                addFieldErrors(nested, fields);
            } else {
                result.getResolvableErrors().forEach(error -> fields.putIfAbsent(
                        result.getMethodParameter().getParameterName(), error.getDefaultMessage()));
            }
        });
        return validation(failure, headers, status, request, fields);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException failure, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        if (failure instanceof MethodArgumentTypeMismatchException mismatch) {
            return validation(failure, headers, status, request,
                    Map.of(mismatch.getName(), expectedType(mismatch.getRequiredType())));
        }
        return handleExceptionInternal(failure, null, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException failure,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Throwable cause = failure.getCause();
        if (cause instanceof MismatchedInputException mismatch) {
            String field = mismatch.getPath().stream()
                    .map(reference -> reference.getPropertyName())
                    .filter(name -> name != null && !name.isBlank())
                    .collect(Collectors.joining("."));
            if (!field.isEmpty()) {
                return validation(failure, headers, status, request, Map.of(field, expectedType(mismatch.getTargetType())));
            }
        }
        String message = cause == null ? "A JSON request body is required."
                : "The request body could not be read. Send a valid JSON object for this endpoint.";
        return handleExceptionInternal(failure, ApiError.of("VALIDATION_FAILED", message), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception failure, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpServletRequest servletRequest = ((ServletWebRequest) request).getRequest();
        ApiError error = switch (body) {
            case ApiError apiError -> apiError;
            case null, default -> status.is5xxServerError()
                    ? unexpected(servletRequest, failure) : frameworkError(status, headers);
        };
        if (status.is4xxClientError()) {
            rejected(servletRequest, status, error);
        }
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(failure, error, responseHeaders, status, request);
    }

    public void write(HttpServletRequest request, HttpServletResponse response, BusinessException failure)
            throws IOException {
        ApiError body = ApiError.from(failure);
        rejected(request, failure.getStatus(), body);
        write(response, failure.getStatus(), body);
    }

    public void writeUnexpected(HttpServletRequest request, HttpServletResponse response, Exception failure)
            throws IOException {
        write(response, HttpStatus.INTERNAL_SERVER_ERROR, unexpected(request, failure));
    }

    private void write(HttpServletResponse response, HttpStatus status, ApiError body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), body);
    }

    private ResponseEntity<Object> validation(Exception failure, HttpHeaders headers, HttpStatusCode status,
            WebRequest request, Map<String, String> fields) {
        return handleExceptionInternal(failure, ApiError.from(new RequestValidationException(fields)), headers,
                status, request);
    }

    private static void addFieldErrors(Errors errors, Map<String, String> fields) {
        errors.getFieldErrors().forEach(error -> fields.putIfAbsent(error.getField(), error.isBindingFailure()
                ? expectedType(errors.getFieldType(error.getField())) : error.getDefaultMessage()));
    }

    private static String expectedType(Class<?> type) {
        if (type != null && type.isEnum()) {
            return "must be one of " + Arrays.stream(type.getEnumConstants())
                    .map(value -> ((Enum<?>) value).name()).collect(Collectors.joining(", "));
        }
        if (type == int.class || type == Integer.class || type == long.class || type == Long.class) {
            return "must be a valid integer";
        }
        if (type == OffsetDateTime.class) {
            return "must be an ISO 8601 date and time with an offset, such as 2027-03-01T18:00:00+05:00";
        }
        if (type == String.class) {
            return "must be a string";
        }
        return "has an invalid value";
    }

    private static ApiError frameworkError(HttpStatusCode status, HttpHeaders headers) {
        return switch (status.value()) {
            case 404 -> ApiError.of("NOT_FOUND", "No endpoint matched this request path.");
            case 405 -> ApiError.of("METHOD_NOT_ALLOWED", "This endpoint accepts " + headers.getAllow() + ".");
            case 406 -> ApiError.of("NOT_ACCEPTABLE", "This endpoint returns JSON. Set Accept to application/json.");
            case 415 -> ApiError.of("UNSUPPORTED_MEDIA_TYPE", "Set Content-Type to application/json and send a JSON body.");
            default -> ApiError.of("VALIDATION_FAILED", "The request could not be processed. Check its parameters and headers.");
        };
    }

    private static void rejected(HttpServletRequest request, HttpStatusCode status, ApiError body) {
        log.debug("Request was rejected [method={}, route={}, status={}, code={}, fields={}]",
                request.getMethod(), request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),
                status.value(), body.getCode(), body.getFields().keySet());
    }

    private static ApiError unexpected(HttpServletRequest request, Exception failure) {
        String errorId = UUID.randomUUID().toString();
        Throwable root = NestedExceptionUtils.getMostSpecificCause(failure);
        StackTraceElement location = Arrays.stream(failure.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith("com.gymbooking."))
                .findFirst().orElseGet(() -> Arrays.stream(root.getStackTrace()).findFirst().orElse(null));
        log.error("Request failed unexpectedly [errorId={}, method={}, route={}, exception={}, cause={}, location={}]",
                errorId, request.getMethod(), request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),
                failure.getClass().getSimpleName(), root.getClass().getSimpleName(), location);
        return ApiError.of("INTERNAL_ERROR", "The server could not complete the request. Reference: " + errorId);
    }
}
