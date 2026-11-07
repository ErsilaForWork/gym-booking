package com.gymbooking.training.exception;

import com.gymbooking.common.exception.ConflictException;

public final class AlreadyBookedException extends ConflictException {
    public AlreadyBookedException(long trainingId) {
        super("ALREADY_BOOKED", "You already have an active booking for training " + trainingId + ".");
    }
}
