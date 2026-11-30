package com.gymbooking.payment;

import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.payment.service.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyTest {
    @Test
    void acceptsTheMaximumSinglePaymentAndNormalizesItsScale() {
        var input = Money.MAX.setScale(3);

        assertEquals(Money.MAX, Money.amount(input, "amount", true));
    }

    @Test
    void rejectsSinglePaymentOneTiynAboveMaximum() {
        var input = Money.MAX.add(new BigDecimal("0.01"));

        assertThrows(RequestValidationException.class, () -> Money.amount(input, "amount", true));
    }

    @Test
    void roundsHalfTiynUpWhenCalculatingDiscountedPrice() {
        assertEquals(new BigDecimal("0.03"), Money.total(new BigDecimal("0.05"), 50));
    }

    @Test
    void accumulatedWalletBalanceCanExceedSinglePaymentLimit() {
        assertEquals(new BigDecimal("100000000000000000.00"),
                Money.credit(Money.MAX, new BigDecimal("0.01")));
    }
}
