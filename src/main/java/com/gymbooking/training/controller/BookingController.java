package com.gymbooking.training.controller;

import com.gymbooking.auth.model.User;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.model.Booking;
import com.gymbooking.training.service.TrainingService;
import com.gymbooking.training.dto.BookTrainingRequest;
import com.gymbooking.payment.model.BookingQuote;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
class BookingController {
    private final TrainingService trainings;

    @PostMapping("/trainings/{id}/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    Booking book(@AuthenticationPrincipal User student, @PathVariable @Positive long id,
                 @RequestParam(required = false) String lang,
                 @Valid @RequestBody(required = false) BookTrainingRequest request) {
        return trainings.book(student, id, lang, request == null ? null : request.discountPurchaseId());
    }

    @PostMapping("/trainings/{id}/bookings/quote")
    BookingQuote quote(@AuthenticationPrincipal User student, @PathVariable @Positive long id,
                       @Valid @RequestBody(required = false) BookTrainingRequest request) {
        return trainings.quote(student,id,request == null ? null : request.discountPurchaseId());
    }

    @DeleteMapping("/bookings/{bookingId}")
    ResponseEntity<Void> cancel(@AuthenticationPrincipal User student, @PathVariable @Positive long bookingId) {
        trainings.cancelBooking(student, bookingId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/bookings/my")
    PageResponse<Booking> myBookings(@AuthenticationPrincipal User student, @Valid @ModelAttribute PageRequest page,
                                     @RequestParam(required = false) String lang) {
        return trainings.studentBookings(student, page, lang);
    }
}
