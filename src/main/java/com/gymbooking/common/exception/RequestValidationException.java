package com.gymbooking.common.exception;

import java.util.Map;

public final class RequestValidationException extends BadRequestException {
    public RequestValidationException(String field, String reason) {
        this(Map.of(field, reason));
    }

    public RequestValidationException(Map<String, String> fields) {
        super("VALIDATION_FAILED", "Correct the listed request fields and try again.", fields);
    }
}
