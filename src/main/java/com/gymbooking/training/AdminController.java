package com.gymbooking.training;

import com.gymbooking.auth.User;
import com.gymbooking.auth.UserRepository;
import com.gymbooking.common.Api;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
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
class AdminController {
    private final UserRepository users;
    private final TrainingService trainings;

    AdminController(UserRepository users, TrainingService trainings) {
        this.users = users;
        this.trainings = trainings;
    }

    @GetMapping("/users")
    Api.Page<User> users(@Valid @ModelAttribute Api.PageRequest page) {
        return users.page(page);
    }

    @DeleteMapping("/trainings/{id}")
    ResponseEntity<Void> deleteTraining(@AuthenticationPrincipal User admin, @PathVariable @Positive long id) {
        trainings.delete(admin, id);
        return ResponseEntity.noContent().build();
    }
}
