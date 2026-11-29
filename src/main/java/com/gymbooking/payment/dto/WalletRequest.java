package com.gymbooking.payment.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;

public record WalletRequest(@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 17, fraction = 2) BigDecimal amount,
                            @NotNull UUID requestId) {
    @JsonAnySetter public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field,"is not a supported wallet field");
    }
}
