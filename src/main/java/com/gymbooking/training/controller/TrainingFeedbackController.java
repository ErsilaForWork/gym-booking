package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.dto.TrainingFeedbackRequest;
import com.gymbooking.training.model.TrainingFeedback;
import com.gymbooking.training.service.TrainingFeedbackService;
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
@RequestMapping("/api/v1/trainings/{id}/feedbacks")
@RequiredArgsConstructor
class TrainingFeedbackController {
    private final TrainingFeedbackService feedbacks;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    TrainingFeedback create(@AuthenticationPrincipal User student, @PathVariable @Positive long id,
                            @Valid @RequestBody TrainingFeedbackRequest request) {
        return feedbacks.create(student, id, request);
    }

    @GetMapping("/my")
    TrainingFeedback my(@AuthenticationPrincipal User student, @PathVariable @Positive long id) {
        return feedbacks.my(student, id);
    }

    @PatchMapping(path = "/my", consumes = MediaType.APPLICATION_JSON_VALUE)
    TrainingFeedback update(@AuthenticationPrincipal User student, @PathVariable @Positive long id,
                            @Valid @RequestBody TrainingFeedbackRequest request) {
        return feedbacks.update(student, id, request);
    }

    @DeleteMapping("/my")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal User student, @PathVariable @Positive long id) {
        feedbacks.delete(student, id);
    }

    @GetMapping
    PageResponse<TrainingFeedback> list(@AuthenticationPrincipal User actor, @PathVariable @Positive long id,
                                        @Valid @ModelAttribute PageRequest page) {
        return feedbacks.list(actor, id, page);
    }
}
