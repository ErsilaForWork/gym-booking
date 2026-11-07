package com.gymbooking.auth.exception;

import com.gymbooking.common.exception.ConflictException;

public final class EmailAlreadyRegisteredException extends ConflictException {
    public EmailAlreadyRegisteredException() {
        super("EMAIL_ALREADY_REGISTERED", "An account already uses this email address.");
    }
}
