package com.gymbooking.training.repository;

import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.Optional;

public interface TrainingRepository extends JpaRepository<TrainingEntity, Long>, JpaSpecificationExecutor<TrainingEntity> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TrainingEntity> findLockedById(long id);

    Page<TrainingEntity> findByTrainerId(long trainerId, Pageable pageable);

    default Page<TrainingEntity> catalog(TrainingStatus status, Instant from, Instant now, Pageable pageable) {
        Specification<TrainingEntity> filter = (root, query, cb) -> {
            Predicate matchesStatus = switch (status) {
                case OPEN -> cb.and(cb.equal(root.get("status"), TrainingStatus.OPEN),
                        cb.greaterThan(root.get("startTime"), now));
                case COMPLETED -> cb.or(cb.equal(root.get("status"), TrainingStatus.COMPLETED),
                        cb.and(cb.equal(root.get("status"), TrainingStatus.OPEN),
                                cb.lessThanOrEqualTo(root.get("endTime"), now)));
                case CANCELLED -> cb.equal(root.get("status"), TrainingStatus.CANCELLED);
            };
            return from == null ? matchesStatus
                    : cb.and(matchesStatus, cb.greaterThanOrEqualTo(root.get("startTime"), from));
        };
        return findAll(filter, pageable);
    }
}
