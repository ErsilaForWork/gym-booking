package com.gymbooking.training.model;

import java.time.Instant;

public record TrainingFeedback(long id, long trainingId, short rating, String positiveText, String improvementText,
                               Instant createdAt, Instant updatedAt, FeedbackAuthor author) {
}
