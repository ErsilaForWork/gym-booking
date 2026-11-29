package com.gymbooking.subscription.repository;

import com.gymbooking.subscription.model.StudentSubscriptionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentSubscriptionRepository extends JpaRepository<StudentSubscriptionEntity, Long> {
    Optional<StudentSubscriptionEntity> findByStudentIdAndRequestId(long studentId, UUID requestId);
    Page<StudentSubscriptionEntity> findByStudentId(long studentId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudentSubscriptionEntity> findLockedById(long id);
    Optional<StudentSubscriptionEntity> findByIdAndStudentId(long id, long studentId);
}
