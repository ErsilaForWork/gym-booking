package com.gymbooking.training.dto;

import com.gymbooking.payment.service.Money;

import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
public class CreateTrainingRequest {
    @NotNull
    private LocalizedText title;

    private LocalizedText description;

    @NotNull
    private LocalizedText location;

    @NotNull
    private OffsetDateTime startTime;

    @NotNull
    private OffsetDateTime endTime;

    @NotNull
    @Positive
    private Integer maxCapacity;

    @NotNull
    @jakarta.validation.constraints.DecimalMin("0")
    @jakarta.validation.constraints.Digits(integer = 17, fraction = 2)
    private java.math.BigDecimal price = com.gymbooking.payment.service.Money.ZERO;

    @NotNull
    private Boolean rewardsEnabled = true;

    public void setTitle(LocalizedText title) {
        this.title = title == null ? null : title.stripped();
    }

    public void setLocation(LocalizedText location) {
        this.location = location == null ? null : location.stripped();
    }

    public void validateContent() {
        price = com.gymbooking.payment.service.Money.amount(price,"price",false);
        if (rewardsEnabled == null) throw new RequestValidationException("rewardsEnabled","must not be null");
        Map<String, String> errors = new LinkedHashMap<>();
        if (title == null) errors.put("title", "must not be null");
        else title.validate("title", 150, errors);
        if (location == null) errors.put("location", "must not be null");
        else location.validate("location", 255, errors);
        if (description != null) description.validate("description", 10_000, errors);
        if (!errors.isEmpty()) throw new RequestValidationException(errors);
    }
}
