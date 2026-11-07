package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.service.TrainingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
class AdminController {
    private final AuthService auth;
    private final TrainingService trainings;

    @GetMapping("/users")
    PageResponse<User> users(@Valid @ModelAttribute PageRequest page) {
        return auth.listUsers(page);
    }

    @DeleteMapping("/trainings/{id}")
    ResponseEntity<Void> deleteTraining(@AuthenticationPrincipal User admin, @PathVariable @Positive long id) {
        trainings.delete(admin, id);
        return ResponseEntity.noContent().build();
    }
}
