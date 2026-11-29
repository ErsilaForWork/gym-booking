package com.gymbooking.subscription.service;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.*;
import com.gymbooking.payment.service.Money;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.subscription.dto.*;
import com.gymbooking.subscription.model.SubscriptionPlanEntity;
import com.gymbooking.subscription.repository.SubscriptionPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class SubscriptionPlanService {
    private final SubscriptionPlanRepository plans;
    private final Clock clock;

    @Transactional
    public SubscriptionPlanResponse create(User trainer, CreateSubscriptionPlanRequest request) {
        WalletService.requireRole(trainer, UserRole.TRAINER);
        validateCreate(request);
        BigDecimal price = Money.amount(request.price(), "price", true);
        Instant now = now();
        SubscriptionPlanEntity plan = plans.save(SubscriptionPlanEntity.builder()
                .trainerId(trainer.getId()).name(request.name().strip())
                .description(request.description() == null ? null : request.description().strip())
                .price(price).sessionCount(request.sessionCount()).validityDays(request.validityDays())
                .active(true).createdAt(now).updatedAt(now).build());
        return toResponse(plan);
    }

    @Transactional(readOnly = true)
    public PageResponse<SubscriptionPlanResponse> catalog(Long trainerId, PageRequest page) {
        return page.read(Sort.by(Sort.Direction.DESC,"createdAt","id"), pageable ->
                (trainerId == null ? plans.findByActiveTrue(pageable)
                        : plans.findByActiveTrueAndTrainerId(trainerId,pageable))
                        .map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public PageResponse<SubscriptionPlanResponse> my(User trainer, PageRequest page) {
        WalletService.requireRole(trainer, UserRole.TRAINER);
        return page.read(Sort.by(Sort.Direction.DESC,"createdAt","id"), pageable ->
                plans.findByTrainerId(trainer.getId(),pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public SubscriptionPlanResponse detail(User actor, long planId) {
        SubscriptionPlanEntity plan = plans.findById(planId)
                .orElseThrow(() -> new EntityNotFoundException("SubscriptionPlan",planId));
        if (!plan.isActive() && !(actor.getRole() == UserRole.TRAINER && plan.getTrainerId() == actor.getId())) {
            throw new ForbiddenException("ACCESS_DENIED","Inactive subscription plans are only visible to their trainer.");
        }
        return toResponse(plan);
    }

    @Transactional
    public SubscriptionPlanResponse update(User trainer, long planId, UpdateSubscriptionPlanRequest request) {
        WalletService.requireRole(trainer, UserRole.TRAINER);
        if (request == null || (request.name() == null && !request.descriptionProvided()
                && request.price() == null && request.sessionCount() == null && request.validityDays() == null)) {
            throw new RequestValidationException("subscription plan","must contain at least one field");
        }
        SubscriptionPlanEntity plan = ownedLocked(trainer,planId);
        String name = request.name() == null ? plan.getName() : request.name().strip();
        String description = request.descriptionProvided()
                ? (request.description() == null ? null : request.description().strip())
                : plan.getDescription();
        BigDecimal price = request.price() == null ? plan.getPrice() : Money.amount(request.price(),"price",true);
        int sessionCount = request.sessionCount() == null ? plan.getSessionCount() : request.sessionCount();
        int validityDays = request.validityDays() == null ? plan.getValidityDays() : request.validityDays();
        if (name.isBlank() || name.length() > 100) throw new RequestValidationException("name","must contain 1 to 100 characters");
        if (description != null && description.length() > 2000) throw new RequestValidationException("description","must contain at most 2000 characters");
        if (sessionCount <= 0 || sessionCount > 100000) throw new RequestValidationException("sessionCount","must be positive and at most 100000");
        if (validityDays <= 0 || validityDays > 3650) throw new RequestValidationException("validityDays","must be positive and at most 3650");
        plan.update(name,description == null || description.isBlank() ? null : description,
                price,sessionCount,validityDays,now());
        return toResponse(plans.save(plan));
    }

    @Transactional
    public void deactivate(User trainer, long planId) {
        WalletService.requireRole(trainer, UserRole.TRAINER);
        SubscriptionPlanEntity plan = ownedLocked(trainer,planId);
        plan.deactivate(now());
    }

    private SubscriptionPlanEntity ownedLocked(User trainer,long planId) {
        SubscriptionPlanEntity plan = plans.findLockedById(planId)
                .orElseThrow(() -> new EntityNotFoundException("SubscriptionPlan",planId));
        if (plan.getTrainerId() != trainer.getId()) {
            throw new ForbiddenException("ACCESS_DENIED","You can only manage your own subscription plans.");
        }
        return plan;
    }

    private void validateCreate(CreateSubscriptionPlanRequest request) {
        if (request == null) throw new RequestValidationException("subscription plan","is required");
        if (request.name() == null || request.name().strip().isBlank() || request.name().strip().length() > 100)
            throw new RequestValidationException("name","must contain 1 to 100 characters");
        if (request.description() != null && request.description().length() > 2000)
            throw new RequestValidationException("description","must contain at most 2000 characters");
        if (request.sessionCount() == null || request.sessionCount() <= 0 || request.sessionCount() > 100000)
            throw new RequestValidationException("sessionCount","must be positive and at most 100000");
        if (request.validityDays() == null || request.validityDays() <= 0 || request.validityDays() > 3650)
            throw new RequestValidationException("validityDays","must be positive and at most 3650");
        Money.amount(request.price(),"price",true);
    }

    private SubscriptionPlanResponse toResponse(SubscriptionPlanEntity plan) {
        return new SubscriptionPlanResponse(plan.getId(),plan.getTrainerId(),plan.getName(),plan.getDescription(),
                plan.getPrice(),"KZT",plan.getSessionCount(),plan.getValidityDays(),plan.isActive(),
                plan.getCreatedAt(),plan.getUpdatedAt());
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
