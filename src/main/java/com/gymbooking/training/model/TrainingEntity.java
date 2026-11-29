package com.gymbooking.training.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.math.BigDecimal;
import com.gymbooking.payment.service.Money;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "trainings")
public class TrainingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long trainerId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false)
    private String location;

    @Column(nullable = false, length = 150)
    private String titleKk;

    @Column(nullable = false, length = 150)
    private String titleEn;

    @Column(nullable = false)
    private String locationKk;

    @Column(nullable = false)
    private String locationEn;

    @Column(columnDefinition = "text")
    private String descriptionKk;

    @Column(columnDefinition = "text")
    private String descriptionEn;

    @Column(nullable = false)
    private Instant startTime;

    @Column(nullable = false)
    private Instant endTime;

    @Column(nullable = false)
    private int maxCapacity;

    @Column(nullable = false)
    private int bookedCount;

    @Builder.Default
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal price = Money.ZERO;

    @Builder.Default
    @Column(nullable = false)
    private boolean rewardsEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TrainingStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public void cancel(Instant now) {
        status = TrainingStatus.CANCELLED;
        bookedCount = 0;
        updatedAt = now;
    }

    public void complete(Instant now) {
        status = TrainingStatus.COMPLETED;
        updatedAt = now;
    }

    public void changeBookedCount(int delta, Instant now) {
        bookedCount += delta;
        updatedAt = now;
    }
}
