package com.gymbooking.training.model;

import lombok.Value;

import java.time.Instant;

@Value
public class Booking {
    long id;
    long studentId;
    long trainingId;
    BookingStatus status;
    AttendanceStatus attendance;
    Instant createdAt;
    Instant updatedAt;
    Training training;
    java.math.BigDecimal originalPrice;
    Long discountPurchaseId;
    int discountPercent;
    java.math.BigDecimal paidAmount;
    Long subscriptionId;
    BookingPaymentMethod paymentMethod;
    java.math.BigDecimal additionalWalletPayment;
}
