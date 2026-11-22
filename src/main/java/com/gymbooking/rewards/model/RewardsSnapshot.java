package com.gymbooking.rewards.model;

import java.util.List;

public record RewardsSnapshot(long stars, List<Discount> discounts) {
    public record Discount(int percent, int priceStars, long availableCount) { }
}
