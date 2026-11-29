package com.gymbooking.subscription.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.subscription.dto.PurchaseSubscriptionRequest;
import com.gymbooking.subscription.dto.PurchasedSubscriptionResponse;
import com.gymbooking.subscription.service.SubscriptionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
class SubscriptionController {
    private final SubscriptionService subscriptions;

    @PostMapping("/purchase")
    PurchasedSubscriptionResponse purchase(@AuthenticationPrincipal User student,
                                           @Valid @RequestBody PurchaseSubscriptionRequest request) {
        return subscriptions.purchase(student,request);
    }

    @GetMapping("/my")
    PageResponse<PurchasedSubscriptionResponse> my(@AuthenticationPrincipal User student,
                                                    @Valid @ModelAttribute PageRequest page) {
        return subscriptions.my(student,page);
    }

    @GetMapping("/{subscriptionId}")
    PurchasedSubscriptionResponse detail(@AuthenticationPrincipal User student,
                                         @PathVariable @Positive long subscriptionId) {
        return subscriptions.detail(student,subscriptionId);
    }
}
