package com.gymbooking.rewards.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.rewards.dto.PurchaseRequest;
import com.gymbooking.rewards.model.RewardsSnapshot;
import com.gymbooking.rewards.model.TrainerRewardsSnapshot;
import jakarta.validation.constraints.Positive;
import com.gymbooking.rewards.service.RewardsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/rewards")
@RequiredArgsConstructor
class RewardsController {
    private final RewardsService rewards;

    @GetMapping("/my/trainers/{trainerId}")
    TrainerRewardsSnapshot trainer(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId) {
        return rewards.my(student,trainerId);
    }

    @PostMapping("/my/trainers/{trainerId}/purchases")
    TrainerRewardsSnapshot purchaseForTrainer(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId,
                                               @Valid @RequestBody PurchaseRequest request) {
        return rewards.purchase(student,trainerId,request);
    }

    @GetMapping("/my")
    RewardsSnapshot my(@AuthenticationPrincipal User student) {
        return rewards.my(student);
    }

    @PostMapping(value = "/my/purchases", consumes = MediaType.APPLICATION_JSON_VALUE)
    RewardsSnapshot purchase(@AuthenticationPrincipal User student, @Valid @RequestBody PurchaseRequest request) {
        return rewards.purchase(student, request);
    }
}
