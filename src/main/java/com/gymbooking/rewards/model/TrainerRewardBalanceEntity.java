package com.gymbooking.rewards.model;
import jakarta.persistence.*;
import lombok.*;

@Entity @Getter @Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE) @NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "trainer_reward_balances", uniqueConstraints = @UniqueConstraint(columnNames = {"student_id","trainer_id"}))
public class TrainerRewardBalanceEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, updatable = false) private long studentId;
    @Column(nullable = false, updatable = false) private long trainerId;
    @Column(nullable = false) private long stars;
    public void addAttendanceStar() { stars=Math.addExact(stars,1); }
    public void spend(int price) {
        if (price<=0 || stars<price) throw new IllegalArgumentException("Invalid star debit.");
        stars-=price;
    }
}
