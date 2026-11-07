package com.gymbooking.training;

import com.gymbooking.auth.User;
import com.gymbooking.common.Api;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.OffsetDateTime;

@RestController
@RequestMapping("/api/v1/trainings")
class TrainingController {
    private final TrainingService trainings;

    TrainingController(TrainingService trainings) {
        this.trainings = trainings;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Training> create(@AuthenticationPrincipal User trainer, @Valid @RequestBody Create request) {
        Training training = trainings.create(trainer, request);
        return ResponseEntity.created(URI.create("/api/v1/trainings/" + training.id())).body(training);
    }

    @GetMapping
    Api.Page<Training> catalog(@RequestParam(defaultValue = "OPEN") Training.Status status,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                               OffsetDateTime from,
                               @Valid @ModelAttribute Api.PageRequest page) {
        return trainings.catalog(status, from, page);
    }

    @GetMapping("/{id}")
    Training detail(@PathVariable @Positive long id) {
        return trainings.find(id);
    }

    @GetMapping("/my-published")
    Api.Page<Training> published(@AuthenticationPrincipal User trainer, @Valid @ModelAttribute Api.PageRequest page) {
        return trainings.published(trainer, page);
    }

    @PatchMapping("/{id}/cancel")
    Training cancel(@AuthenticationPrincipal User actor, @PathVariable @Positive long id) {
        return trainings.cancel(actor, id);
    }

    @GetMapping("/{id}/attendees")
    Api.Page<BookingRepository.Attendee> attendees(@AuthenticationPrincipal User actor, @PathVariable @Positive long id,
                                                   @Valid @ModelAttribute Api.PageRequest page) {
        return trainings.attendees(actor, id, page);
    }

    record Create(@NotBlank @Size(max = 150) String title, @Size(max = 10_000) String description,
                  @NotBlank @Size(max = 255) String location, @NotNull OffsetDateTime startTime,
                  @NotNull OffsetDateTime endTime, @NotNull @Positive Integer maxCapacity) {
        Create {
            title = title == null ? null : title.strip();
            location = location == null ? null : location.strip();
        }
    }
}
