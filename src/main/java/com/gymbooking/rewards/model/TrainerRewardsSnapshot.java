package com.gymbooking.rewards.model;
import java.util.List;
public record TrainerRewardsSnapshot(long trainerId, long stars, List<RewardsSnapshot.Discount> discounts,
                                     List<AvailableDiscount> availableDiscounts) {
    public record AvailableDiscount(long id, int percent) { }
}
