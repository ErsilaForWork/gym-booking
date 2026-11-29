package com.gymbooking.payment.repository;

import com.gymbooking.payment.model.WalletOperationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface WalletOperationRepository extends JpaRepository<WalletOperationEntity, Long> {
    Optional<WalletOperationEntity> findByUserIdAndRequestId(long userId, UUID requestId);
}
