package com.gymbooking.subscription;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.common.exception.*;
import com.gymbooking.subscription.dto.CreateSubscriptionPlanRequest;
import com.gymbooking.subscription.dto.UpdateSubscriptionPlanRequest;
import com.gymbooking.subscription.model.SubscriptionPlanEntity;
import com.gymbooking.subscription.repository.SubscriptionPlanRepository;
import com.gymbooking.subscription.service.SubscriptionPlanService;
import org.junit.jupiter.api.*;
import org.springframework.data.domain.*;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubscriptionPlanServiceTest {
    final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    final SubscriptionPlanService service = new SubscriptionPlanService(plans, Clock.fixed(
            Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC));
    final User trainer = new User(8L,"trainer@test","Trainer","One","trainer",UserRole.TRAINER,true,
            Instant.now(),Instant.now());

    @Test void trainerCreatesAndOwnsPlan() {
        when(plans.save(any())).thenAnswer(call -> {
            SubscriptionPlanEntity plan = call.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(plan,"id",5L);
            return plan;
        });
        var result = service.create(trainer,new CreateSubscriptionPlanRequest(
                "Monthly Fitness Pass","12 sessions",new BigDecimal("20000.00"),12,30));
        assertEquals(5L,result.id());
        assertEquals("Monthly Fitness Pass",result.name());
    }

    @Test void invalidPlanValuesAreRejected() {
        assertThrows(RequestValidationException.class,() -> service.create(trainer,
                new CreateSubscriptionPlanRequest("Bad","",new BigDecimal("0.00"),12,30)));
        assertThrows(RequestValidationException.class,() -> service.create(trainer,
                new CreateSubscriptionPlanRequest("Bad","",new BigDecimal("100.00"),0,30)));
        assertThrows(RequestValidationException.class,() -> service.create(trainer,
                new CreateSubscriptionPlanRequest("Bad","",new BigDecimal("100.00"),12,0)));
    }

    @Test void anotherTrainerCannotUpdateOrDeactivatePlan() {
        SubscriptionPlanEntity plan = SubscriptionPlanEntity.builder().id(5L).trainerId(8L)
                .name("Pass").price(new BigDecimal("100.00")).sessionCount(10).validityDays(30)
                .active(true).createdAt(Instant.now()).updatedAt(Instant.now()).build();
        when(plans.findLockedById(5L)).thenReturn(Optional.of(plan));
        User other = new User(9L,"other@test","Other","Trainer","other",UserRole.TRAINER,true,
                Instant.now(),Instant.now());
        assertThrows(ForbiddenException.class,() -> service.deactivate(other,5L));
        verify(plans,never()).save(any());
    }

    @Test void partialUpdatesPreserveNullDescriptionAndExplicitNullClearsIt() throws Exception {
        SubscriptionPlanEntity withoutDescription = plan(null);
        when(plans.findLockedById(5L)).thenReturn(Optional.of(withoutDescription));
        when(plans.save(any())).thenAnswer(call -> call.getArgument(0));
        var priceUpdate = new UpdateSubscriptionPlanRequest(null,null,new BigDecimal("200.00"),null,null);
        assertNull(service.update(trainer,5L,priceUpdate).description());

        SubscriptionPlanEntity withDescription = plan("Original");
        when(plans.findLockedById(5L)).thenReturn(Optional.of(withDescription));
        var unrelatedUpdate = new UpdateSubscriptionPlanRequest("Renamed",null,null,null,null);
        assertEquals("Original",service.update(trainer,5L,unrelatedUpdate).description());

        var clearDescription = JsonMapper.builder().build().readValue(
                "{\"description\":null}",UpdateSubscriptionPlanRequest.class);
        assertTrue(clearDescription.descriptionProvided());
        assertNull(service.update(trainer,5L,clearDescription).description());
    }

    private SubscriptionPlanEntity plan(String description) {
        return SubscriptionPlanEntity.builder().id(5L).trainerId(8L).name("Pass").description(description)
                .price(new BigDecimal("100.00")).sessionCount(10).validityDays(30).active(true)
                .createdAt(Instant.now()).updatedAt(Instant.now()).build();
    }
}
