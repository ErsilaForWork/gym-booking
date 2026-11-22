package com.gymbooking.training.model;

import java.math.BigDecimal;
import java.util.List;

public record TrainerProfile(long id, String firstName, String lastName, String nickName,
                             BigDecimal averageRating, long reviewCount,
                             List<Training> upcomingTrainings, List<TrainerReview> publicReviews) {
}
