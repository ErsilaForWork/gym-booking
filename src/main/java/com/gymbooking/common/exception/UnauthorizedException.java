package com.gymbooking.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class UnauthorizedException extends BusinessException {
    public UnauthorizedException(String code, String message) {
        super(HttpStatus.UNAUTHORIZED, code, message, Map.of());
    }
}
