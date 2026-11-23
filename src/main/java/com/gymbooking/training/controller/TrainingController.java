package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.dto.CreateTrainingRequest;
import com.gymbooking.training.dto.AttendanceRequest;
import com.gymbooking.training.model.Attendee;
import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.service.TrainingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
class TrainingController {
    private final TrainingService trainings;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Training> create(@AuthenticationPrincipal User trainer, @Valid @RequestBody CreateTrainingRequest request,
                                    @RequestParam(required = false) String lang) {
        Training training = trainings.create(trainer, request, lang);
        return ResponseEntity.created(URI.create("/api/v1/trainings/" + training.getId())).body(training);
    }

    @GetMapping
    PageResponse<Training> catalog(@RequestParam(defaultValue = "OPEN") TrainingStatus status,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                               OffsetDateTime from,
                               @Valid @ModelAttribute PageRequest page, @RequestParam(required = false) String lang) {
        return trainings.catalog(status, from, page, lang);
    }

    @GetMapping("/{id}")
    Training detail(@PathVariable @Positive long id, @RequestParam(required = false) String lang) {
        return trainings.find(id, lang);
    }

    @GetMapping("/my-published")
    PageResponse<Training> published(@AuthenticationPrincipal User trainer, @Valid @ModelAttribute PageRequest page,
                                      @RequestParam(required = false) String lang) {
        return trainings.published(trainer, page, lang);
    }

    @PatchMapping("/{id}/cancel")
    Training cancel(@AuthenticationPrincipal User actor, @PathVariable @Positive long id,
                     @RequestParam(required = false) String lang) {
        return trainings.cancel(actor, id, lang);
    }

    @PatchMapping("/{id}/complete")
    Training complete(@AuthenticationPrincipal User actor, @PathVariable @Positive long id,
                       @RequestParam(required = false) String lang) {
        return trainings.complete(actor, id, lang);
    }

    @GetMapping("/{id}/attendees")
    PageResponse<Attendee> attendees(@AuthenticationPrincipal User actor, @PathVariable @Positive long id,
                                                   @Valid @ModelAttribute PageRequest page) {
        return trainings.attendees(actor, id, page);
    }

    @PatchMapping(value = "/{id}/attendees/{bookingId}/attendance", consumes = MediaType.APPLICATION_JSON_VALUE)
    Attendee markAttendance(@AuthenticationPrincipal User trainer, @PathVariable @Positive long id,
                            @PathVariable @Positive long bookingId, @Valid @RequestBody AttendanceRequest request) {
        return trainings.markAttendance(trainer, id, bookingId, request.attendance());
    }
}
