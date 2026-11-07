package com.gymbooking.auth.exception;

import com.gymbooking.common.exception.BadRequestException;

public final class InvalidVerificationTokenException extends BadRequestException {
    public InvalidVerificationTokenException() {
        super("INVALID_VERIFICATION_TOKEN",
                "The email verification link is invalid, expired, or already used. Request a new link.");
    }
}
