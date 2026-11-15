package com.gymbooking.training.model;

import java.math.BigDecimal;

public record TrainerRating(long trainerId, BigDecimal averageRating, long reviewCount) {
}
