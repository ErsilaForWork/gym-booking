package com.gymbooking.auth.exception;

import com.gymbooking.common.exception.UnauthorizedException;

public final class InvalidCredentialsException extends UnauthorizedException {
    public InvalidCredentialsException() {
        super("INVALID_CREDENTIALS", "The email or password is incorrect.");
    }
}
