package com.gymbooking.rewards.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.util.UUID;

final class PurchaseJson {
    private PurchaseJson() { }

    static final class Percent extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "Expected an integer percent.");
            }
            return parser.getIntValue();
        }
    }

    static final class RequestId extends ValueDeserializer<UUID> {
        @Override
        public UUID deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                String value = parser.getString();
                try {
                    UUID id = UUID.fromString(value);
                    if (id.toString().equalsIgnoreCase(value)) return id;
                } catch (IllegalArgumentException ignored) {
                    // Use the same validation response as other malformed request fields.
                }
            }
            return context.reportInputMismatch(UUID.class, "Expected a UUID in canonical format.");
        }
    }
}
