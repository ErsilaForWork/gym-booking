package com.gymbooking.training.controller;

import com.gymbooking.auth.model.*;
import com.gymbooking.common.GlobalExceptionHandler;
import com.gymbooking.payment.model.BookingQuote;
import com.gymbooking.training.service.TrainingService;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.core.MethodParameter;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.bind.support.WebDataBinderFactory;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class BookingPaymentControllerTest {
    final TrainingService service=mock(TrainingService.class,withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS));
    final User student=new User(9,"e","f","l","n",UserRole.STUDENT,true,Instant.EPOCH,Instant.EPOCH);
    MockMvc mvc;
    @BeforeEach void setup() {
        mvc=MockMvcBuilders.standaloneSetup(new BookingController(service))
                .setControllerAdvice(new GlobalExceptionHandler(JsonMapper.builder().build()))
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    public boolean supportsParameter(MethodParameter p) {return p.getParameterType()==User.class;}
                    public Object resolveArgument(MethodParameter p,ModelAndViewContainer c,NativeWebRequest r,WebDataBinderFactory b) {return student;}
                }).build();
    }
    @Test void quoteReturnsExactPaymentFieldsAndDoesNotBook() throws Exception {
        when(service.quote(student,42,5L)).thenReturn(new BookingQuote(new BigDecimal("4000.00"),5L,25,new BigDecimal("3000.00"),"KZT"));
        var response=mvc.perform(post("/api/v1/trainings/42/bookings/quote").contentType("application/json").content("{\"discountPurchaseId\":5}")).andReturn().getResponse();
        assertEquals(200,response.getStatus());
        var json=JsonMapper.builder().build().readTree(response.getContentAsString());
        assertEquals(3000,json.path("total").asInt());assertEquals(25,json.path("discountPercent").asInt());assertEquals(5,json.path("discountPurchaseId").asLong());
        verify(service,never()).book(any(),anyLong(),any(),any());
    }
    @Test void bookingStillAcceptsNoBodyAndAlsoPassesSelectedDiscount() throws Exception {
        assertEquals(201,mvc.perform(post("/api/v1/trainings/42/bookings")).andReturn().getResponse().getStatus());
        verify(service).book(student,42,null,null);
        assertEquals(201,mvc.perform(post("/api/v1/trainings/42/bookings").param("lang","kk").contentType("application/json").content("{\"discountPurchaseId\":5}")).andReturn().getResponse().getStatus());
        verify(service).book(student,42,"kk",5L);
    }
    @Test void subscriptionRequestAndQuoteExposeWalletChargeSeparately() throws Exception {
        when(service.quoteWithSubscription(student,42,55L)).thenReturn(new BookingQuote(
                new BigDecimal("4000.00"),null,0,BigDecimal.ZERO,"KZT",
                true,55L,1,2,BigDecimal.ZERO));
        var response=mvc.perform(post("/api/v1/trainings/42/bookings/quote").contentType("application/json")
                .content("{\"subscriptionId\":55}")).andReturn().getResponse();
        assertEquals(200,response.getStatus());
        var json=JsonMapper.builder().build().readTree(response.getContentAsString());
        assertEquals(4000,json.path("originalPrice").asInt());
        assertEquals(0,json.path("total").asInt());
        assertEquals(0,json.path("additionalWalletPayment").asInt());
        assertEquals(55,json.path("subscriptionId").asLong());
        assertEquals(2,json.path("subscriptionRemainingSessions").asInt());
        verify(service,never()).bookWithSubscription(any(),anyLong(),any(),anyLong());
        assertEquals(201,mvc.perform(post("/api/v1/trainings/42/bookings").contentType("application/json")
                .content("{\"subscriptionId\":55}")).andReturn().getResponse().getStatus());
        verify(service).bookWithSubscription(student,42,null,55L);
    }

    @Test void bookingRejectsSubscriptionCombinedWithDiscount() throws Exception {
        for (String path : new String[]{"/api/v1/trainings/42/bookings","/api/v1/trainings/42/bookings/quote"}) {
            var response=mvc.perform(post(path).contentType("application/json")
                    .content("{\"subscriptionId\":55,\"discountPurchaseId\":5}")).andReturn().getResponse();
            assertEquals(400,response.getStatus());
            assertTrue(response.getContentAsString().contains("VALIDATION_FAILED"));
        }
        verifyNoInteractions(service);
    }
    @Test void invalidAndTamperedRequestsNeverReachBookingService() throws Exception {
        for(String body:new String[]{"{\"discountPurchaseId\":-1}","{\"discountPurchaseId\":5.5}","{\"paidAmount\":1}","{\"studentId\":10}","{\"discountPercent\":100}"}) {
            var response=mvc.perform(post("/api/v1/trainings/42/bookings").contentType("application/json").content(body)).andReturn().getResponse();
            assertEquals(400,response.getStatus(),body);assertTrue(response.getContentAsString().contains("VALIDATION_FAILED"));
        }
        verifyNoInteractions(service);
    }
}
