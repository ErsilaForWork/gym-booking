package com.gymbooking.payment;

import com.gymbooking.payment.dto.WalletRequest;

import com.gymbooking.training.dto.BookTrainingRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

class PaymentInputTest {
    final JsonMapper json=JsonMapper.builder().build();
    @Test void discountMustBeAnIntegerIdAndClientCannotSetPriceOrOwner() {
        assertEquals(5L,json.readValue("{\"discountPurchaseId\":5}",BookTrainingRequest.class).discountPurchaseId());
        for(String value:new String[]{"5.1","5.0","\"5\"","true","[]"})
            assertThrows(RuntimeException.class,()->json.readValue("{\"discountPurchaseId\":"+value+"}",BookTrainingRequest.class));
        for(String field:new String[]{"studentId","price","paidAmount","discountPercent"})
            assertThrows(RuntimeException.class,()->json.readValue("{\""+field+"\":1}",BookTrainingRequest.class));
        assertNull(json.readValue("{}",BookTrainingRequest.class).discountPurchaseId());
    }
    @Test void walletRequiresPositiveExactMoneyAndRequestId() {
        try(var factory=Validation.buildDefaultValidatorFactory()) {
            for(String body:new String[]{"{}","{\"amount\":1}","{\"amount\":0,\"requestId\":\"c87e89ed-ed1e-45d4-920f-98c661f4717c\"}","{\"amount\":0.001,\"requestId\":\"c87e89ed-ed1e-45d4-920f-98c661f4717c\"}"})
                assertFalse(factory.getValidator().validate(json.readValue(body,WalletRequest.class)).isEmpty());
        }
        assertThrows(RuntimeException.class,()->json.readValue("{\"amount\":1,\"requestId\":\"bad\"}",WalletRequest.class));
        assertThrows(RuntimeException.class,()->json.readValue("{\"amount\":1,\"userId\":9}",WalletRequest.class));
    }
}
