package com.gymbooking.subscription.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record PurchaseSubscriptionRequest(
        @Positive Long planId,
        UUID requestId) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field, "is not a supported subscription purchase field");
    }
}
