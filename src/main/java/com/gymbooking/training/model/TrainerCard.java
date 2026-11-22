package com.gymbooking.training.model;

import java.math.BigDecimal;

public record TrainerCard(long id, String firstName, String lastName, String nickName,
                          BigDecimal averageRating, long reviewCount) {
}
