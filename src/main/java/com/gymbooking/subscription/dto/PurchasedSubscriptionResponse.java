package com.gymbooking.subscription.dto;

import com.gymbooking.subscription.model.SubscriptionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PurchasedSubscriptionResponse(
        Long id,
        Long planId,
        Long trainerId,
        String name,
        BigDecimal price,
        String currency,
        int totalSessions,
        int remainingSessions,
        SubscriptionStatus status,
        Instant purchasedAt,
        Instant expiresAt) {
}
