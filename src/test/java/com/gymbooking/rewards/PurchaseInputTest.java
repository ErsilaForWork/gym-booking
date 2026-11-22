package com.gymbooking.rewards;

import com.gymbooking.rewards.dto.PurchaseRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class PurchaseInputTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private static final String KEY = "c87e89ed-ed1e-45d4-920f-98c661f4717c";

    @Test
    void acceptsIntegerPercentAndCanonicalUuidOnly() {
        var request = json.readValue("{\"percent\":25,\"requestId\":\"" + KEY + "\"}", PurchaseRequest.class);
        assertEquals(25, request.percent());
        assertEquals(KEY, request.requestId().toString());
        for (String value : new String[]{"25.0", "25.5", "\"25\"", "true", "[]", "2147483648"}) {
            assertThrows(RuntimeException.class, () -> json.readValue(
                    "{\"percent\":" + value + ",\"requestId\":\"" + KEY + "\"}", PurchaseRequest.class));
        }
        for (String value : new String[]{"\"bad\"", "\"1-1-1-1-1\"", "12", "true", "{}", "\"\""}) {
            assertThrows(RuntimeException.class, () -> json.readValue(
                    "{\"percent\":25,\"requestId\":" + value + "}", PurchaseRequest.class));
        }
    }

    @Test
    void missingAndNullFieldsFailValidation() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            for (String body : new String[]{"{}", "{\"percent\":25}", "{\"requestId\":\"" + KEY + "\"}",
                    "{\"percent\":null,\"requestId\":null}"}) {
                assertFalse(factory.getValidator().validate(json.readValue(body, PurchaseRequest.class)).isEmpty());
            }
        }
    }

    @Test
    void clientCannotSubmitAnotherStudentOrSetThePrice() {
        for (String field : new String[]{"studentId", "priceStars", "stars"}) {
            assertThrows(RuntimeException.class, () -> json.readValue(
                    "{\"percent\":25,\"requestId\":\"" + KEY + "\",\"" + field + "\":12}", PurchaseRequest.class));
        }
    }
}
