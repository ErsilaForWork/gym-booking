package com.gymbooking.payment.model;
import java.math.BigDecimal;
public record BookingQuote(BigDecimal originalPrice, Long discountPurchaseId, int discountPercent, BigDecimal total, String currency) { }
