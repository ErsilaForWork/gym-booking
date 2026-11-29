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
@Table(name = "subscription_payments")
public class SubscriptionPaymentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private long subscriptionId;
    @Column(nullable = false) private long studentId;
    @Column(nullable = false) private long trainerId;
    @Column private Long usageId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16) private SubscriptionPaymentType paymentType;
    @Column(nullable = false, precision = 19, scale = 2) private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20) private SubscriptionPaymentStatus status;
    @Column(nullable = false) private Instant createdAt;
    private Instant resolvedAt;

    public void settle(Instant now) {
        if (status == SubscriptionPaymentStatus.RESERVED) {
            status = SubscriptionPaymentStatus.SETTLED;
            resolvedAt = now;
        }
    }

    public void release(Instant now) {
        if (status == SubscriptionPaymentStatus.RESERVED) {
            status = SubscriptionPaymentStatus.RELEASED;
            resolvedAt = now;
        }
    }
}
