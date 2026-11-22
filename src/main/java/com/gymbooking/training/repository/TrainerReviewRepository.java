package com.gymbooking.training.repository;

import com.gymbooking.training.model.TrainerReviewEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface TrainerReviewRepository extends JpaRepository<TrainerReviewEntity, Long> {
    Optional<TrainerReviewEntity> findByTrainerIdAndStudentId(long trainerId, long studentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TrainerReviewEntity> findLockedByTrainerIdAndStudentId(long trainerId, long studentId);

    @EntityGraph(attributePaths = "student")
    Page<TrainerReviewEntity> findByTrainerId(long trainerId, Pageable pageable);

    @EntityGraph(attributePaths = "student")
    List<TrainerReviewEntity> findAllByTrainerIdOrderByCreatedAtDescIdDesc(long trainerId);

    @Query(value = """
            SELECT AVG(rating) AS "averageRating", COUNT(*) AS "reviewCount"
            FROM trainer_reviews WHERE trainer_id = :trainerId
            """, nativeQuery = true)
    RatingSummary summarize(@Param("trainerId") long trainerId);

    interface RatingSummary {
        BigDecimal getAverageRating();

        long getReviewCount();
    }
}
