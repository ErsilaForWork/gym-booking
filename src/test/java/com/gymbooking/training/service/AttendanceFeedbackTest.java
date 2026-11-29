package com.gymbooking.training.service;

import com.gymbooking.payment.service.BookingPaymentService;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.training.dto.TrainingFeedbackRequest;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.mapper.BookingMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.*;
import com.gymbooking.training.repository.BookingRepository;
import com.gymbooking.training.repository.TrainingFeedbackRepository;
import com.gymbooking.training.repository.TrainingRepository;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AttendanceFeedbackTest {
    private static final Instant NOW = Instant.parse("2027-03-01T15:00:00Z");
    private final TrainingRepository trainingRepository = mock(TrainingRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final TrainingFeedbackRepository feedbacks = mock(TrainingFeedbackRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final FeedbackMapper mapper = new FeedbackMapper();
    private final TrainingService trainings = new TrainingService(trainingRepository, bookings, users,
            new TrainingMapper(), new BookingMapper(new TrainingMapper()),
            mock(com.gymbooking.rewards.service.RewardsService.class, withSettings().mockMaker(MockMakers.SUBCLASS)),
            Clock.fixed(NOW, ZoneOffset.UTC), mock(com.gymbooking.payment.service.BookingPaymentService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS)));
    private final TrainingFeedbackService service = new TrainingFeedbackService(trainings, bookings, feedbacks,
            users, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
    private final User student = new User(9, "student@example.test", "First", "Last", "Nick",
            UserRole.STUDENT, true, NOW, NOW);
    private final TrainingFeedbackRequest request = new TrainingFeedbackRequest(5, "Good", null);

    @ParameterizedTest
    @EnumSource(value = TrainingStatus.class, names = {"OPEN", "CANCELLED"})
    void evenPresentStudentCannotCreateBeforeManualCompletion(TrainingStatus status) {
        locked(status);
        assertEquals("TRAINING_NOT_COMPLETED", assertThrows(ConflictException.class,
                () -> service.create(student, 42, request)).getCode());
        verifyNoInteractions(bookings, feedbacks);
    }

    @Test
    void presentConfirmedStudentCanCreateAfterCompletion() {
        locked(TrainingStatus.COMPLETED);
        confirmed(AttendanceStatus.PRESENT);
        var entity = UserEntity.builder().id(9L).build();
        when(users.getReferenceById(9L)).thenReturn(entity);
        when(feedbacks.saveAndFlush(any(TrainingFeedbackEntity.class))).thenAnswer(invocation -> {
            TrainingFeedbackEntity saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 17L);
            return saved;
        });
        assertEquals(17, service.create(student, 42, request).id());
        var saved = org.mockito.ArgumentCaptor.forClass(TrainingFeedbackEntity.class);
        verify(feedbacks).saveAndFlush(saved.capture());
        assertEquals(42, saved.getValue().getTrainingId());
        assertEquals(9, saved.getValue().getStudent().getId());
        assertEquals(5, saved.getValue().getRating());
    }

    @ParameterizedTest
    @EnumSource(value = AttendanceStatus.class, names = {"ABSENT", "NOT_MARKED"})
    void absentAndLegacyUnmarkedStudentsCannotCreateFeedback(AttendanceStatus attendance) {
        locked(TrainingStatus.COMPLETED);
        confirmed(attendance);
        assertEquals("ATTENDANCE_REQUIRED", assertThrows(ForbiddenException.class,
                () -> service.create(student, 42, request)).getCode());
        verifyNoInteractions(feedbacks);
    }

    @Test
    void missingOrCancelledBookingCannotCreateFeedback() {
        locked(TrainingStatus.COMPLETED);
        when(bookings.findByTrainingIdAndStudentIdAndStatus(42, 9, BookingStatus.CONFIRMED)).thenReturn(Optional.empty());
        assertEquals("CONFIRMED_BOOKING_REQUIRED", assertThrows(ForbiddenException.class,
                () -> service.create(student, 42, request)).getCode());
        verifyNoInteractions(feedbacks);
    }

    @Test
    void existingLegacyFeedbackCanStillBeReadEditedAndDeleted() {
        var feedback = TrainingFeedbackEntity.builder().id(17L).trainingId(42).rating((short) 3)
                .student(UserEntity.builder().id(9L).build())
                .createdAt(NOW.minusSeconds(10)).updatedAt(NOW.minusSeconds(10)).build();
        locked(TrainingStatus.COMPLETED);
        when(trainingRepository.findById(42L)).thenReturn(Optional.of(training(TrainingStatus.COMPLETED)));
        when(feedbacks.findByTrainingIdAndStudentId(42, 9)).thenReturn(Optional.of(feedback));
        service.my(student, 42);
        service.update(student, 42, request);
        assertEquals(5, feedback.getRating());
        service.delete(student, 42);
        verify(feedbacks).delete(feedback);
        verifyNoInteractions(bookings);
    }

    private void confirmed(AttendanceStatus attendance) {
        when(bookings.findByTrainingIdAndStudentIdAndStatus(42, 9, BookingStatus.CONFIRMED))
                .thenReturn(Optional.of(BookingEntity.builder().status(BookingStatus.CONFIRMED).attendance(attendance).build()));
    }

    private TrainingEntity training(TrainingStatus status) {
        return TrainingEntity.builder().id(42L).trainerId(8L).status(status).build();
    }

    private void locked(TrainingStatus status) {
        when(trainingRepository.findLockedById(42L)).thenReturn(Optional.of(training(status)));
    }
}
