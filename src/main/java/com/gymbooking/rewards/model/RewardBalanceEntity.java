package com.gymbooking.rewards.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.*;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "reward_balances")
public class RewardBalanceEntity {
    @Id
    @Column(name = "student_id", updatable = false)
    private Long studentId;

    @Column(nullable = false)
    private long stars;

    public void addAttendanceStar() {
        stars = Math.addExact(stars, 1);
    }

    public void spend(int price) {
        if (price <= 0 || stars < price) throw new IllegalArgumentException("Invalid star debit.");
        stars -= price;
    }
}
