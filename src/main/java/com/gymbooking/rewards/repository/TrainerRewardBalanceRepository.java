package com.gymbooking.rewards.repository;
import com.gymbooking.rewards.model.TrainerRewardBalanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface TrainerRewardBalanceRepository extends JpaRepository<TrainerRewardBalanceEntity,Long> {
    Optional<TrainerRewardBalanceEntity> findByStudentIdAndTrainerId(long studentId,long trainerId);
}
