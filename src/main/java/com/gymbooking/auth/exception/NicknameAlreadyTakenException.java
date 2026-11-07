package com.gymbooking.auth.exception;

import com.gymbooking.common.exception.ConflictException;

public final class NicknameAlreadyTakenException extends ConflictException {
    public NicknameAlreadyTakenException() {
        super("NICKNAME_ALREADY_TAKEN", "This nickname is already taken. Choose a different nickname.");
    }
}
