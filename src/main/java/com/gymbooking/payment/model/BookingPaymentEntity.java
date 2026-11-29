package com.gymbooking.payment.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity @Getter @Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE) @NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "booking_payments")
public class BookingPaymentEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    // DB sets this link to NULL on cascade deletion; the financial record remains.
    @Column(unique = true) private Long bookingId;
    @Column(nullable = false, updatable = false) private long trainingId;
    @Column(nullable = false, updatable = false) private long trainerId;
    @Column(nullable = false, updatable = false) private long studentId;
    @Column(updatable = false) private Long discountPurchaseId;
    @Column(nullable = false, updatable = false, precision = 19, scale = 2) private BigDecimal originalPrice;
    @Column(nullable = false, updatable = false) private int discountPercent;
    @Column(nullable = false, updatable = false, precision = 19, scale = 2) private BigDecimal paidAmount;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private PaymentStatus status;
    @Column(nullable = false, updatable = false) private Instant createdAt;
    private Instant resolvedAt;

    public void resolve(PaymentStatus status, Instant now) {
        if (this.status != PaymentStatus.HELD || status == PaymentStatus.HELD) throw new IllegalStateException("Payment has already been resolved.");
        this.status=status;this.resolvedAt=now;
    }
}
