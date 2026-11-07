package com.gymbooking.auth.repository;

import com.gymbooking.auth.model.EmailVerificationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerificationEntity, Long> {
    Optional<EmailVerificationEntity> findByUserId(long userId);

    @Query("select v.userId from EmailVerificationEntity v where v.token = :token")
    Optional<Long> findUserIdByToken(@Param("token") String token);
}
