package com.gymbooking.rewards.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "reward_purchases", uniqueConstraints = @UniqueConstraint(
        name = "uq_reward_purchases_student_request", columnNames = {"student_id", "request_id"}))
public class RewardPurchaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private long studentId;

    @Column(nullable = false, updatable = false)
    private int percent;

    @Column(nullable = false, updatable = false)
    private int priceStars;

    @Column(nullable = false, updatable = false)
    private UUID requestId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
}
