package com.gymbooking.rewards.repository;

import com.gymbooking.rewards.model.RewardBalanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardBalanceRepository extends JpaRepository<RewardBalanceEntity, Long> {
}
