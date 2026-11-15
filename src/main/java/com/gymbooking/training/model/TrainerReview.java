package com.gymbooking.training.model;

import java.time.Instant;

public record TrainerReview(long id, long trainerId, short rating, String text,
                            Instant createdAt, Instant updatedAt, FeedbackAuthor author) {
}
