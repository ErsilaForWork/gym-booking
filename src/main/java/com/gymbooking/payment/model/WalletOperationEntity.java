package com.gymbooking.payment.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity @Getter @Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE) @NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "wallet_operations", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "request_id"}))
public class WalletOperationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, updatable = false) private long userId;
    @Column(nullable = false, updatable = false) private UUID requestId;
    @Column(nullable = false, updatable = false, length = 20) private String kind;
    @Column(nullable = false, updatable = false, precision = 19, scale = 2) private BigDecimal amount;
    @Column(nullable = false, updatable = false, columnDefinition = "numeric") private BigDecimal balanceAfter;
    @Column(nullable = false, updatable = false) private Instant createdAt;
}
