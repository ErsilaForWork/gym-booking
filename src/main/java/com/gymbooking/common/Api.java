package com.gymbooking.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.HttpStatus;

import java.util.Map;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Api {
    public static ApiError error(String code, String message) {
        return new ApiError(code, message, Map.of());
    }

    public static ApiFailure failure(HttpStatus status, String code, String message) {
        return new ApiFailure(status, error(code, message));
    }

    public static ApiFailure validation(String field, String message) {
        return new ApiFailure(HttpStatus.BAD_REQUEST,
                new ApiError("VALIDATION_FAILED", "Check request fields.", Map.of(field, message)));
    }

    public static ApiFailure notFound(String resource) {
        return failure(HttpStatus.NOT_FOUND, "NOT_FOUND", resource + " not found.");
    }

    public static ApiFailure forbidden() {
        return failure(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have access to this operation.");
    }

    public static ApiFailure conflict(String code, String message) {
        return failure(HttpStatus.CONFLICT, code, message);
    }
}
