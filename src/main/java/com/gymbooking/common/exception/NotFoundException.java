package com.gymbooking.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class NotFoundException extends BusinessException {
    public NotFoundException(String code, String message) {
        super(HttpStatus.NOT_FOUND, code, message, Map.of());
    }
}
