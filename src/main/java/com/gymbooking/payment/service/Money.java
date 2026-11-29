package com.gymbooking.payment.service;

import com.gymbooking.common.exception.RequestValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {
    public static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final BigDecimal MAX = new BigDecimal("99999999999999999.99");
    private Money() { }

    public static BigDecimal amount(BigDecimal value, String field, boolean positive) {
        if (value == null || value.signum() < 0 || (positive && value.signum() == 0) || value.compareTo(MAX) > 0) {
            throw new RequestValidationException(field, "must be " + (positive ? "positive" : "non-negative") + " and at most " + MAX);
        }
        try { return value.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException exception) { throw new RequestValidationException(field, "must have at most two decimal places"); }
    }

    public static BigDecimal total(BigDecimal price, int percent) {
        return price.multiply(BigDecimal.valueOf(100L - percent)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal credit(BigDecimal balance, BigDecimal amount) {
        // Accumulated balances and roster settlements may exceed a single payment's limit.
        // Do not cap them: a top-up must never make an already owed refund impossible.
        if (amount == null || amount.signum() < 0) throw new IllegalArgumentException("Invalid wallet credit.");
        return balance.add(amount.setScale(2, RoundingMode.UNNECESSARY));
    }
}
