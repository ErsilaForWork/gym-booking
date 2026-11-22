package com.gymbooking.rewards.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.UUID;

public record PurchaseRequest(
        @NotNull @JsonDeserialize(using = PurchaseJson.Percent.class) Integer percent,
        @NotNull @JsonDeserialize(using = PurchaseJson.RequestId.class) UUID requestId
) {
    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field, "is not a supported purchase field");
    }
}
