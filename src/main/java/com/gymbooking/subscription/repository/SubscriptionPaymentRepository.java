package com.gymbooking.subscription.repository;

import com.gymbooking.subscription.model.SubscriptionPaymentEntity;
import com.gymbooking.subscription.model.SubscriptionPaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SubscriptionPaymentRepository extends JpaRepository<SubscriptionPaymentEntity, Long> {
    List<SubscriptionPaymentEntity> findByUsageIdAndStatus(long usageId, SubscriptionPaymentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SubscriptionPaymentEntity p where p.usageId = :usageId and p.status = :status")
    List<SubscriptionPaymentEntity> findLockedByUsageIdAndStatus(@Param("usageId") long usageId,
                                                                 @Param("status") SubscriptionPaymentStatus status);
}
