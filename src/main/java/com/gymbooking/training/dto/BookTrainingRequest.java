package com.gymbooking.training.dto;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.Positive;
public record BookTrainingRequest(
        @Positive @tools.jackson.databind.annotation.JsonDeserialize(using = BookTrainingRequest.DiscountId.class) Long discountPurchaseId,
        @Positive @tools.jackson.databind.annotation.JsonDeserialize(using = BookTrainingRequest.SubscriptionId.class) Long subscriptionId) {
    public BookTrainingRequest(Long discountPurchaseId) {
        this(discountPurchaseId, null);
    }
    @JsonAnySetter public void rejectUnknown(String field, Object value) {
        throw new RequestValidationException(field,"is not a supported booking field");
    }
    static final class DiscountId extends tools.jackson.databind.ValueDeserializer<Long> {
        @Override public Long deserialize(tools.jackson.core.JsonParser parser, tools.jackson.databind.DeserializationContext context) {
            if (!parser.hasToken(tools.jackson.core.JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Long.class,"Expected an integer discount purchase ID.");
            return parser.getLongValue();
        }
    }
    static final class SubscriptionId extends tools.jackson.databind.ValueDeserializer<Long> {
        @Override public Long deserialize(tools.jackson.core.JsonParser parser, tools.jackson.databind.DeserializationContext context) {
            if (!parser.hasToken(tools.jackson.core.JsonToken.VALUE_NUMBER_INT))
                return context.reportInputMismatch(Long.class,"Expected an integer subscription ID.");
            return parser.getLongValue();
        }
    }
}
