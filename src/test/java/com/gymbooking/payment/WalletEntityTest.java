package com.gymbooking.payment;

import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.payment.model.WalletEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WalletEntityTest {
    @Test
    void newWalletStartsWithZeroBalance() {
        var wallet = WalletEntity.builder().userId(1L).build();

        assertEquals(new BigDecimal("0.00"), wallet.getBalance());
    }

    @Test
    void fullDebitAfterCreditLeavesZeroBalance() {
        var wallet = WalletEntity.builder().userId(1L).build();
        wallet.credit(new BigDecimal("10.50"));

        wallet.debit(new BigDecimal("10.50"));

        assertEquals(new BigDecimal("0.00"), wallet.getBalance());
    }

    @Test
    void insufficientFundsLeaveBalanceUnchanged() {
        var balance = new BigDecimal("10.00");
        var wallet = WalletEntity.builder().balance(balance).build();

        var error = assertThrows(ConflictException.class, () -> wallet.debit(new BigDecimal("10.01")));

        assertEquals("INSUFFICIENT_FUNDS", error.getCode());
        assertEquals(balance, wallet.getBalance());
    }

    @Test
    void debitWithFractionalTiynLeavesBalanceUnchanged() {
        var balance = new BigDecimal("10.00");
        var wallet = WalletEntity.builder().balance(balance).build();

        assertThrows(RequestValidationException.class, () -> wallet.debit(new BigDecimal("0.001")));

        assertEquals(balance, wallet.getBalance());
    }
}
