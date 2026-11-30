package com.gymbooking.subscription;

import com.gymbooking.subscription.model.SubscriptionPaymentEntity;
import com.gymbooking.subscription.model.SubscriptionPaymentStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.gymbooking.subscription.model.SubscriptionPaymentStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SubscriptionPaymentEntityTest {
    private static final Instant CREATED_AT = Instant.parse("2026-11-30T10:00:00Z");
    private static final Instant RESOLVED_AT = CREATED_AT.plusSeconds(60);
    private static final Instant RETRIED_AT = RESOLVED_AT.plusSeconds(60);

    @Test
    void settlingReservedRecordSetsStatusAndTimestamp() {
        var record = create(RESERVED);

        record.settle(RESOLVED_AT);

        assertEquals(SETTLED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getResolvedAt());
    }

    @Test
    void releasingReservedRecordSetsStatusAndTimestamp() {
        var record = create(RESERVED);

        record.release(RESOLVED_AT);

        assertEquals(RELEASED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getResolvedAt());
    }

    @Test
    void settlementCannotChangeAReleasedRecord() {
        var record = create(RESERVED);
        record.release(RESOLVED_AT);

        record.settle(RETRIED_AT);

        assertEquals(RELEASED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getResolvedAt());
    }

    @Test
    void sessionOperationsCannotChangeAPurchasedPayment() {
        var record = create(PURCHASED);
        record.settle(RESOLVED_AT);
        record.release(RETRIED_AT);

        assertEquals(PURCHASED, record.getStatus());
        assertEquals(null, record.getResolvedAt());
    }

    private SubscriptionPaymentEntity create(SubscriptionPaymentStatus status) {
        return SubscriptionPaymentEntity.builder()
                .status(status)
                .createdAt(CREATED_AT)
                .build();
    }
}
