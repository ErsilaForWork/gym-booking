package com.gymbooking.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class BadRequestException extends BusinessException {
    public BadRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message, Map.of());
    }

    protected BadRequestException(String code, String message, Map<String, String> fields) {
        super(HttpStatus.BAD_REQUEST, code, message, fields);
    }
}
