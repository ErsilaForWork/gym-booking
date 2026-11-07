package com.gymbooking.auth.exception;

import com.gymbooking.common.exception.ForbiddenException;

public final class EmailNotVerifiedException extends ForbiddenException {
    public EmailNotVerifiedException() {
        super("EMAIL_NOT_VERIFIED", "Confirm your email using the verification link before continuing.");
    }
}
