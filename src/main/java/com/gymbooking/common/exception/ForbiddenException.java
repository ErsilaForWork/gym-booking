package com.gymbooking.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ForbiddenException extends BusinessException {
    public ForbiddenException(String code, String message) {
        super(HttpStatus.FORBIDDEN, code, message, Map.of());
    }
}
