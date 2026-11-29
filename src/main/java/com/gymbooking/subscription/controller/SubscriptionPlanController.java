package com.gymbooking.subscription.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.subscription.dto.*;
import com.gymbooking.subscription.service.SubscriptionPlanService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/subscription-plans")
@RequiredArgsConstructor
class SubscriptionPlanController {
    private final SubscriptionPlanService plans;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SubscriptionPlanResponse create(@AuthenticationPrincipal User trainer,
                                    @Valid @RequestBody CreateSubscriptionPlanRequest request) {
        return plans.create(trainer,request);
    }

    @GetMapping("/my")
    PageResponse<SubscriptionPlanResponse> my(@AuthenticationPrincipal User trainer,
                                               @Valid @ModelAttribute PageRequest page) {
        return plans.my(trainer,page);
    }

    @PatchMapping("/{planId}")
    SubscriptionPlanResponse update(@AuthenticationPrincipal User trainer,
                                    @PathVariable @Positive long planId,
                                    @Valid @RequestBody UpdateSubscriptionPlanRequest request) {
        return plans.update(trainer,planId,request);
    }

    @PatchMapping("/{planId}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(@AuthenticationPrincipal User trainer,@PathVariable @Positive long planId) {
        plans.deactivate(trainer,planId);
    }

    @GetMapping
    PageResponse<SubscriptionPlanResponse> catalog(@RequestParam(required=false) @Positive Long trainerId,
                                                    @Valid @ModelAttribute PageRequest page) {
        return plans.catalog(trainerId,page);
    }

    @GetMapping("/{planId}")
    SubscriptionPlanResponse detail(@AuthenticationPrincipal User actor,@PathVariable @Positive long planId) {
        return plans.detail(actor,planId);
    }
}
