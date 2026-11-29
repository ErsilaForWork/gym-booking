package com.gymbooking.training.model;

import lombok.Value;

import java.time.Instant;

@Value
public class Training {
    long id;
    long trainerId;
    String title;
    String description;
    String location;
    Instant startTime;
    Instant endTime;
    int maxCapacity;
    int bookedCount;
    TrainingStatus status;
    Instant createdAt;
    Instant updatedAt;
    java.math.BigDecimal price;
    boolean rewardsEnabled;
}
