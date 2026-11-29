package com.gymbooking.subscription.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SubscriptionPlanResponse(
        Long id,
        Long trainerId,
        String name,
        String description,
        BigDecimal price,
        String currency,
        int sessionCount,
        int validityDays,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
