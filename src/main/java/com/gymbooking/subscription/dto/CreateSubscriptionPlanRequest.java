package com.gymbooking.subscription.dto;

import com.gymbooking.common.exception.RequestValidationException;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CreateSubscriptionPlanRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 2000) String description,
        @NotNull BigDecimal price,
        @Positive Integer sessionCount,
        @Positive Integer validityDays) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field, "is not a supported subscription plan field");
    }
}
