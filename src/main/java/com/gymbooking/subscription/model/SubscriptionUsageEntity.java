package com.gymbooking.subscription.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "subscription_usages")
public class SubscriptionUsageEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private long subscriptionId;
    @Column private Long bookingId;
    @Column(nullable = false) private long bookingIdSnapshot;
    @Column(nullable = false) private long trainingId;
    @Column(nullable = false) private long studentId;
    @Column(nullable = false) private long trainerId;
    @Column private Integer allocationSlot;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal reservedAmount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20) private SubscriptionUsageStatus status;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;

    public void settle(Instant now) {
        if (status == SubscriptionUsageStatus.RESERVED) {
            status = SubscriptionUsageStatus.SETTLED;
            updatedAt = now;
        }
    }

    public void release(Instant now) {
        if (status == SubscriptionUsageStatus.RESERVED) {
            status = SubscriptionUsageStatus.RELEASED;
            updatedAt = now;
        }
    }
}
