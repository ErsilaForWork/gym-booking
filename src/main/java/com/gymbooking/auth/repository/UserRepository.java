package com.gymbooking.auth.repository;

import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserEntity> findFirstByRoleAndPasswordHash(UserRole role, String passwordHash);

    boolean existsByIdAndRoleAndVerifiedTrue(long id, UserRole role);

    // Serialize balance/profile writes without conflicting with FK KEY SHARE locks.
    // IDs never change; FOR UPDATE would unnecessarily block inserts referencing a trainer.
    @Query(value = "select * from users where id = :id for no key update", nativeQuery = true)
    Optional<UserEntity> findLockedById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserEntity> findLockedByEmail(String email);

    @Query("""
            select u from UserEntity u
            where u.role = com.gymbooking.auth.model.UserRole.TRAINER
              and u.verified = true
              and (:search is null
                   or lower(u.firstName) like :search
                   or lower(u.lastName) like :search
                   or lower(u.nickName) like :search
                   or lower(concat(concat(u.firstName, ' '), u.lastName)) like :search)
              and (:minRating is null
                   or (select avg(r.rating) from TrainerReviewEntity r where r.trainerId = u.id) >= :minRating)
            """)
    Page<UserEntity> catalog(@Param("search") String search,
                             @Param("minRating") BigDecimal minRating,
                             Pageable pageable);
}
