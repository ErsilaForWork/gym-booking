package com.gymbooking.common;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

public final class Api {
    private Api() {}

    public record Message(String message) {}

    public record Error(String code, String message, Map<String, String> fields) {
        public Error(String code, String message) {
            this(code, message, Map.of());
        }
    }

    public record Page<T>(List<T> items, int page, int size, long total) {}

    public record PageRequest(@Min(0) Integer page, @Min(1) @Max(100) Integer size) {
        public PageRequest {
            page = page == null ? 0 : page;
            size = size == null ? 20 : size;
        }

        public long offset() {
            return (long) page * size;
        }
    }

    public static class Failure extends RuntimeException {
        private final HttpStatus status;
        private final Error error;

        public Failure(HttpStatus status, String code, String message) {
            this(status, new Error(code, message));
        }

        public Failure(HttpStatus status, Error error) {
            super(error.message());
            this.status = status;
            this.error = error;
        }

        public HttpStatus status() {
            return status;
        }

        public Error error() {
            return error;
        }
    }

    public static Failure validation(String field, String message) {
        return new Failure(HttpStatus.BAD_REQUEST,
                new Error("VALIDATION_FAILED", "Check request fields.", Map.of(field, message)));
    }

    public static Failure notFound(String resource) {
        return new Failure(HttpStatus.NOT_FOUND, "NOT_FOUND", resource + " not found.");
    }

    public static Failure forbidden() {
        return new Failure(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have access to this operation.");
    }

    public static Failure conflict(String code, String message) {
        return new Failure(HttpStatus.CONFLICT, code, message);
    }
}
