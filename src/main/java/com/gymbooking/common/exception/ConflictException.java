package com.gymbooking.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ConflictException extends BusinessException {
    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message, Map.of());
    }
}
