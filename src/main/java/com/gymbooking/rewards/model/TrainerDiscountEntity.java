package com.gymbooking.rewards.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Getter @Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE) @NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "trainer_discounts", uniqueConstraints = @UniqueConstraint(columnNames = {"student_id","request_id"}))
public class TrainerDiscountEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, updatable = false) private long studentId;
    @Column(nullable = false, updatable = false) private long trainerId;
    @Column(nullable = false, updatable = false) private int percent;
    @Column(nullable = false, updatable = false) private int priceStars;
    @Column(nullable = false, updatable = false) private UUID requestId;
    @Column(nullable = false, updatable = false) private Instant createdAt;
    @Column(nullable = false) private boolean consumed;
    public void consume() { consumed=true; }
    public void restore() { consumed=false; }
}
