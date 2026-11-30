package com.gymbooking.subscription;

import com.gymbooking.subscription.model.StudentSubscriptionEntity;
import com.gymbooking.subscription.model.SubscriptionStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StudentSubscriptionEntityTest {
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-01T10:00:00Z");

    @Test
    void consumingLastSessionExhaustsSubscription() {
        var subscription = subscriptionWithSessions(1);

        subscription.consume();

        assertEquals(0, subscription.getRemainingSessions());
        assertEquals(SubscriptionStatus.EXHAUSTED, subscription.effectiveStatus(EXPIRES_AT.minusSeconds(1)));
    }

    @Test
    void consumedSessionCountCannotDropBelowZero() {
        var subscription = subscriptionWithSessions(0);

        assertThrows(IllegalStateException.class, subscription::consume);

        assertEquals(0, subscription.getRemainingSessions());
    }

    @Test
    void restoringSessionsReactivatesSubscriptionAndStopsAtCapacity() {
        var subscription = subscriptionWithSessions(0);

        subscription.restore();

        assertEquals(1, subscription.getRemainingSessions());
        assertEquals(SubscriptionStatus.ACTIVE, subscription.effectiveStatus(EXPIRES_AT.minusSeconds(1)));

        subscription.restore();
        subscription.restore();

        assertEquals(2, subscription.getRemainingSessions());
    }

    @Test
    void expiryTakesPrecedenceOverExhaustionAtTheExactExpiryTime() {
        var subscription = subscriptionWithSessions(0);

        assertEquals(SubscriptionStatus.EXPIRED, subscription.effectiveStatus(EXPIRES_AT));
    }

    private StudentSubscriptionEntity subscriptionWithSessions(int remaining) {
        return StudentSubscriptionEntity.builder()
                .totalSessions(2)
                .remainingSessions(remaining)
                .expiresAt(EXPIRES_AT)
                .build();
    }
}
