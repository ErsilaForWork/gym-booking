package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.dto.TrainerReviewRequest;
import com.gymbooking.training.model.TrainerRating;
import com.gymbooking.training.model.TrainerReview;
import com.gymbooking.training.service.TrainerReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trainers/{trainerId}")
@RequiredArgsConstructor
class TrainerReviewController {
    private final TrainerReviewService reviews;

    @PostMapping(path = "/reviews", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    TrainerReview create(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId,
                         @Valid @RequestBody TrainerReviewRequest request) {
        return reviews.create(student, trainerId, request);
    }

    @GetMapping("/reviews/my")
    TrainerReview my(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId) {
        return reviews.my(student, trainerId);
    }

    @PatchMapping(path = "/reviews/my", consumes = MediaType.APPLICATION_JSON_VALUE)
    TrainerReview update(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId,
                         @Valid @RequestBody TrainerReviewRequest request) {
        return reviews.update(student, trainerId, request);
    }

    @DeleteMapping("/reviews/my")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal User student, @PathVariable @Positive long trainerId) {
        reviews.delete(student, trainerId);
    }

    @GetMapping("/reviews")
    PageResponse<TrainerReview> list(@PathVariable @Positive long trainerId, @Valid @ModelAttribute PageRequest page) {
        return reviews.list(trainerId, page);
    }

    @GetMapping("/rating")
    TrainerRating rating(@PathVariable @Positive long trainerId) {
        return reviews.rating(trainerId);
    }
}
