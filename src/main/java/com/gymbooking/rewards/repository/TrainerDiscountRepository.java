package com.gymbooking.rewards.repository;
import com.gymbooking.rewards.model.TrainerDiscountEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface TrainerDiscountRepository extends JpaRepository<TrainerDiscountEntity,Long> {
    Optional<TrainerDiscountEntity> findByStudentIdAndRequestId(long studentId,UUID requestId);
    List<TrainerDiscountEntity> findByStudentIdAndTrainerIdAndConsumedFalse(long studentId,long trainerId);
}
