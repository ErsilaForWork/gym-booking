package com.gymbooking.payment.repository;

import com.gymbooking.payment.model.WalletEntity;
import org.springframework.data.jpa.repository.JpaRepository;
public interface WalletRepository extends JpaRepository<WalletEntity, Long> { }
