package com.gymbooking.training;

import java.time.Instant;

public record Training(long id, long trainerId, String title, String description, String location,
                       Instant startTime, Instant endTime, int maxCapacity, int bookedCount, Status status,
                       Instant createdAt, Instant updatedAt) {
    public enum Status { OPEN, CANCELLED, COMPLETED }
}
