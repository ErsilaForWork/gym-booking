package com.gymbooking.training;

import java.time.Instant;

public record Booking(long id, long studentId, long trainingId, Status status,
                      Instant createdAt, Instant updatedAt, Training training) {
    public enum Status { CONFIRMED, CANCELLED }
}
