package com.gymbooking.subscription.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "student_subscriptions")
public class StudentSubscriptionEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private long planId;
    @Column(nullable = false) private long studentId;
    @Column(nullable = false) private long trainerId;
    @Column(nullable = false, length = 100) private String planName;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal purchasedPrice;
    @Column(nullable = false) private int totalSessions;
    @Column(nullable = false) private int remainingSessions;
    @Column(nullable = false) private UUID requestId;
    @Column(nullable = false) private Instant purchasedAt;
    @Column(nullable = false) private Instant activatedAt;
    @Column(nullable = false) private Instant expiresAt;

    public void consume() {
        if (remainingSessions <= 0) throw new IllegalStateException("Subscription has no remaining sessions.");
        remainingSessions--;
    }

    public void restore() {
        if (remainingSessions < totalSessions) remainingSessions++;
    }

    public SubscriptionStatus effectiveStatus(Instant now) {
        // Expiration takes precedence over exhaustion at or after expiresAt.
        if (!now.isBefore(expiresAt)) return SubscriptionStatus.EXPIRED;
        if (remainingSessions == 0) return SubscriptionStatus.EXHAUSTED;
        return SubscriptionStatus.ACTIVE;
    }
}
