package com.gymbooking.training.exception;

import com.gymbooking.common.exception.ConflictException;

public final class TrainingFullException extends ConflictException {
    public TrainingFullException(long trainingId) {
        super("TRAINING_FULL", "Training " + trainingId + " is full. All places have been booked.");
    }
}
