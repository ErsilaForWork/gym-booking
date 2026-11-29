package com.gymbooking.payment.model;
import java.math.BigDecimal;
public record BookingQuote(BigDecimal originalPrice, Long discountPurchaseId, int discountPercent, BigDecimal total,
                           String currency, Boolean useSubscription, Long subscriptionId,
                           Integer subscriptionSessionsRequired, Integer subscriptionRemainingSessions,
                           BigDecimal additionalWalletPayment) {
    public BookingQuote(BigDecimal originalPrice, Long discountPurchaseId, int discountPercent,
                        BigDecimal total, String currency) {
        this(originalPrice, discountPurchaseId, discountPercent, total, currency,
                false, null, null, null, total);
    }
}
