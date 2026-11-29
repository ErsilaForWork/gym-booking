package com.gymbooking.subscription.repository;

import com.gymbooking.subscription.model.SubscriptionUsageEntity;
import com.gymbooking.subscription.model.SubscriptionUsageStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SubscriptionUsageRepository extends JpaRepository<SubscriptionUsageEntity, Long> {
    Optional<SubscriptionUsageEntity> findByBookingId(long bookingId);
    @Query("select u.id as id, u.studentId as studentId, u.trainerId as trainerId "
            + "from SubscriptionUsageEntity u where u.bookingId = :bookingId")
    Optional<SubscriptionUsageReference> findReferenceByBookingId(@Param("bookingId") long bookingId);
    List<SubscriptionUsageEntity> findByTrainingIdAndStatus(long trainingId, SubscriptionUsageStatus status);
    @Query("select u.id as id, u.studentId as studentId, u.trainerId as trainerId "
            + "from SubscriptionUsageEntity u where u.trainingId = :trainingId and u.status = :status")
    List<SubscriptionUsageReference> findReferencesByTrainingIdAndStatus(
            @Param("trainingId") long trainingId,@Param("status") SubscriptionUsageStatus status);
    List<SubscriptionUsageEntity> findByTrainingIdAndStatusIn(long trainingId, List<SubscriptionUsageStatus> statuses);
    List<SubscriptionUsageEntity> findBySubscriptionIdAndStatus(long subscriptionId, SubscriptionUsageStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SubscriptionUsageEntity> findLockedById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from SubscriptionUsageEntity u where u.trainingId = :trainingId and u.status = :status")
    List<SubscriptionUsageEntity> findLockedByTrainingIdAndStatus(@Param("trainingId") long trainingId,
                                                                  @Param("status") SubscriptionUsageStatus status);

    @Query("select u.allocationSlot from SubscriptionUsageEntity u where u.subscriptionId = :subscriptionId "
            + "and u.status in (com.gymbooking.subscription.model.SubscriptionUsageStatus.RESERVED, "
            + "com.gymbooking.subscription.model.SubscriptionUsageStatus.SETTLED)")
    List<Integer> findAllocatedSlots(@Param("subscriptionId") long subscriptionId);
}
