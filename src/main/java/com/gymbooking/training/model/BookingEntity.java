package com.gymbooking.training.model;

import com.gymbooking.auth.model.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.math.BigDecimal;
import com.gymbooking.payment.service.Money;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "bookings")
public class BookingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "training_id", nullable = false, updatable = false)
    private TrainingEntity training;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private UserEntity student;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus attendance = AttendanceStatus.NOT_MARKED;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Builder.Default @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal originalPrice = Money.ZERO;
    private Long discountPurchaseId;
    @Column(nullable = false) private int discountPercent;
    @Builder.Default @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal paidAmount = Money.ZERO;
    private Long subscriptionId;

    public void recordPayment(BigDecimal originalPrice, Long discountPurchaseId, int discountPercent, BigDecimal paidAmount) {
        this.originalPrice=originalPrice;
        this.discountPurchaseId=discountPurchaseId;
        this.discountPercent=discountPercent;
        this.paidAmount=paidAmount;
    }

    public void recordSubscription(Long subscriptionId) {
        this.subscriptionId = subscriptionId;
        this.originalPrice = training.getPrice();
        this.discountPurchaseId = null;
        this.discountPercent = 0;
        this.paidAmount = Money.ZERO;
    }

    public void cancel(Instant now) {
        status = BookingStatus.CANCELLED;
        updatedAt = now;
    }

    public void markAttendance(AttendanceStatus value, Instant now) {
        if (attendance != value) {
            attendance = value;
            updatedAt = now;
        }
    }
}
