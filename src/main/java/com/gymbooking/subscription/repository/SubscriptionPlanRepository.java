package com.gymbooking.subscription.repository;

import com.gymbooking.subscription.model.SubscriptionPlanEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

import java.util.Optional;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlanEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SubscriptionPlanEntity> findLockedById(long id);

    Page<SubscriptionPlanEntity> findByActiveTrue(Pageable pageable);
    Page<SubscriptionPlanEntity> findByActiveTrueAndTrainerId(long trainerId, Pageable pageable);
    Page<SubscriptionPlanEntity> findByTrainerId(long trainerId, Pageable pageable);
}
