package com.gymbooking.rewards.repository;

import com.gymbooking.rewards.model.RewardPurchaseEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardPurchaseRepository extends JpaRepository<RewardPurchaseEntity, Long> {
    Optional<RewardPurchaseEntity> findByStudentIdAndRequestId(long studentId, UUID requestId);

    @Query("select p.percent as percent, count(p) as availableCount from RewardPurchaseEntity p "
            + "where p.studentId = :studentId group by p.percent")
    List<DiscountCount> countDiscounts(@Param("studentId") long studentId);
}
