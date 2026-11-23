package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.model.TrainerCard;
import com.gymbooking.training.model.TrainerProfile;
import com.gymbooking.training.service.TrainerCatalogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/trainers")
@RequiredArgsConstructor
class TrainerCatalogController {
    private final TrainerCatalogService trainers;

    @GetMapping
    PageResponse<TrainerCard> catalog(@AuthenticationPrincipal User actor,
                                      @RequestParam(required = false) String search,
                                      @RequestParam(required = false) @DecimalMin("1") @DecimalMax("5")
                                      BigDecimal minRating,
                                      @Valid @ModelAttribute PageRequest page) {
        return trainers.catalog(actor, search, minRating, page);
    }

    @GetMapping("/{trainerId}")
    TrainerProfile profile(@AuthenticationPrincipal User actor, @PathVariable @Positive long trainerId,
                           @RequestParam(required = false) String lang) {
        return trainers.profile(actor, trainerId, lang);
    }
}
