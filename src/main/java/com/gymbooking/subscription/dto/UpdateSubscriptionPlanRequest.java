package com.gymbooking.subscription.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class UpdateSubscriptionPlanRequest {
    @Size(max = 100)
    private String name;
    @Size(max = 2000)
    private String description;
    private BigDecimal price;
    private Integer sessionCount;
    private Integer validityDays;
    private boolean descriptionProvided;

    public UpdateSubscriptionPlanRequest() {
    }

    public UpdateSubscriptionPlanRequest(String name, String description, BigDecimal price,
                                         Integer sessionCount, Integer validityDays) {
        this(name,description,price,sessionCount,validityDays,description != null);
    }

    public UpdateSubscriptionPlanRequest(String name, String description, BigDecimal price,
                                         Integer sessionCount, Integer validityDays, boolean descriptionProvided) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.sessionCount = sessionCount;
        this.validityDays = validityDays;
        this.descriptionProvided = descriptionProvided;
    }

    public String name() { return name; }
    public String description() { return description; }
    public BigDecimal price() { return price; }
    public Integer sessionCount() { return sessionCount; }
    public Integer validityDays() { return validityDays; }
    public boolean descriptionProvided() { return descriptionProvided; }

    public void setName(String name) { this.name = name; }

    @JsonSetter("description")
    public void setDescription(String description) {
        this.description = description;
        this.descriptionProvided = true;
    }

    public void setPrice(BigDecimal price) { this.price = price; }
    public void setSessionCount(Integer sessionCount) { this.sessionCount = sessionCount; }
    public void setValidityDays(Integer validityDays) { this.validityDays = validityDays; }

    @JsonAnySetter
    public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field, "is not a supported subscription plan field");
    }
}
