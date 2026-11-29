package com.gymbooking.payment.model;

import com.gymbooking.payment.service.Money;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity @Getter @Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE) @NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "wallets")
public class WalletEntity {
    @Id private Long userId;
    @Builder.Default @Column(nullable = false, columnDefinition = "numeric")
    private BigDecimal balance = Money.ZERO;

    public void credit(BigDecimal amount) { balance = Money.credit(balance, amount); }
    public void debit(BigDecimal amount) {
        amount = Money.amount(amount,"amount",false);
        if (balance.compareTo(amount) < 0) throw new com.gymbooking.common.exception.ConflictException("INSUFFICIENT_FUNDS", "The wallet has insufficient funds.");
        balance = balance.subtract(amount);
    }
}
