package com.gymbooking.subscription;

import com.gymbooking.subscription.model.SubscriptionUsageEntity;
import com.gymbooking.subscription.model.SubscriptionUsageStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.gymbooking.subscription.model.SubscriptionUsageStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SubscriptionUsageEntityTest {
    private static final Instant CREATED_AT = Instant.parse("2026-11-30T10:00:00Z");
    private static final Instant RESOLVED_AT = CREATED_AT.plusSeconds(60);
    private static final Instant RETRIED_AT = RESOLVED_AT.plusSeconds(60);

    @Test
    void settlingReservedRecordSetsStatusAndTimestamp() {
        var record = create(RESERVED);

        record.settle(RESOLVED_AT);

        assertEquals(SETTLED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getUpdatedAt());
    }

    @Test
    void releasingReservedRecordSetsStatusAndTimestamp() {
        var record = create(RESERVED);

        record.release(RESOLVED_AT);

        assertEquals(RELEASED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getUpdatedAt());
    }

    @Test
    void settlementCannotChangeAReleasedRecord() {
        var record = create(RESERVED);
        record.release(RESOLVED_AT);

        record.settle(RETRIED_AT);

        assertEquals(RELEASED, record.getStatus());
        assertEquals(RESOLVED_AT, record.getUpdatedAt());
    }

    @Test
    void releaseCannotChangeASettledRecord() {
        var record = create(SETTLED);
        record.release(RETRIED_AT);

        assertEquals(SETTLED, record.getStatus());
        assertEquals(CREATED_AT, record.getUpdatedAt());
    }

    private SubscriptionUsageEntity create(SubscriptionUsageStatus status) {
        return SubscriptionUsageEntity.builder()
                .status(status)
                .createdAt(CREATED_AT)
                .updatedAt(CREATED_AT)
                .build();
    }
}
