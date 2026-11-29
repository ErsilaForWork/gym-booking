package com.gymbooking.training.service;

import com.gymbooking.payment.service.BookingPaymentService;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.exception.BusinessException;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.training.mapper.BookingMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.*;
import com.gymbooking.training.repository.BookingRepository;
import com.gymbooking.training.repository.TrainingRepository;
import com.gymbooking.rewards.service.RewardsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrainingAttendanceTest {
    private static final Instant START = Instant.parse("2027-03-01T13:00:00Z");
    private static final Instant END = START.plusSeconds(3600);
    private final TrainingRepository trainings = mock(TrainingRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final RewardsService rewards = mock(RewardsService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final TrainingMapper trainingMapper = new TrainingMapper();
    private final BookingMapper bookingMapper = new BookingMapper(trainingMapper);
    private TrainingEntity training;
    private BookingEntity booking;

    @BeforeEach
    void setUp() {
        training = TrainingEntity.builder().id(42L).trainerId(8L).startTime(START).endTime(END)
                .status(TrainingStatus.OPEN).bookedCount(10).maxCapacity(10)
                .createdAt(START.minusSeconds(7200)).updatedAt(START.minusSeconds(7200)).build();
        booking = booking(17, 9, BookingStatus.CONFIRMED, AttendanceStatus.NOT_MARKED);
        when(trainings.findLockedById(42L)).thenReturn(Optional.of(training));
    }

    @Test
    void opensExactlyAtStartAndDoesNotChangeCapacity() {
        var before = service(START.minusSeconds(1));
        assertCode("ATTENDANCE_CLOSED", assertThrows(ConflictException.class,
                () -> before.markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT)));
        verifyNoInteractions(bookings);
        when(bookings.findById(17L)).thenReturn(Optional.of(booking));
        var result = service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT);
        assertEquals(AttendanceStatus.PRESENT, result.getAttendance());
        assertEquals(AttendanceStatus.PRESENT, booking.getAttendance());
        assertEquals(START, booking.getUpdatedAt());
        assertEquals(10, training.getBookedCount());
        verifyNoInteractions(rewards);
    }

    @Test
    void allowsCorrectionsBothWaysAndAfterScheduledEndUntilManualCompletion() {
        when(bookings.findById(17L)).thenReturn(Optional.of(booking));
        service(START).markAttendance(owner(), 42, 17, AttendanceStatus.ABSENT);
        service(END.plusSeconds(300)).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT);
        assertEquals(AttendanceStatus.PRESENT, booking.getAttendance());
        service(END.plusSeconds(301)).markAttendance(owner(), 42, 17, AttendanceStatus.ABSENT);
        assertEquals(AttendanceStatus.ABSENT, booking.getAttendance());
        assertEquals(10, training.getBookedCount());
    }

    @Test
    void repeatMarkKeepsTimestampAndUnmarkingIsNotAllowed() {
        when(bookings.findById(17L)).thenReturn(Optional.of(booking));
        service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT);
        service(START.plusSeconds(10)).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT);
        assertEquals(START, booking.getUpdatedAt());
        assertThrows(RequestValidationException.class,
                () -> service(START).markAttendance(owner(), 42, 17, AttendanceStatus.NOT_MARKED));
        assertThrows(RequestValidationException.class,
                () -> service(START).markAttendance(owner(), 42, 17, null));
        assertEquals(AttendanceStatus.PRESENT, booking.getAttendance());
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void rejectsAdminStudentAndOtherTrainer(UserRole role) {
        assertCode("ACCESS_DENIED", assertThrows(ForbiddenException.class,
                () -> service(START).markAttendance(user(99, role), 42, 17, AttendanceStatus.PRESENT)));
        verifyNoInteractions(bookings);
        assertEquals(AttendanceStatus.NOT_MARKED, booking.getAttendance());
    }

    @ParameterizedTest
    @EnumSource(value = TrainingStatus.class, names = {"COMPLETED", "CANCELLED"})
    void closedTrainingRejectsEvenAnUnchangedMark(TrainingStatus status) {
        if (status == TrainingStatus.COMPLETED) training.complete(END);
        else training.cancel(START.minusSeconds(1));
        assertCode("ATTENDANCE_CLOSED", assertThrows(ConflictException.class,
                () -> service(END).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT)));
        verifyNoInteractions(bookings);
    }

    @Test
    void rejectsMissingTrainingOrBooking() {
        when(trainings.findLockedById(42L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class,
                () -> service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT));
        when(trainings.findLockedById(42L)).thenReturn(Optional.of(training));
        when(bookings.findById(17L)).thenReturn(Optional.empty());
        assertThrows(EntityNotFoundException.class,
                () -> service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT));
    }

    @Test
    void rejectsCancelledBookingAndBookingFromAnotherTraining() {
        booking.cancel(START.minusSeconds(1));
        when(bookings.findById(17L)).thenReturn(Optional.of(booking));
        assertCode("CONFIRMED_BOOKING_REQUIRED", assertThrows(ConflictException.class,
                () -> service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT)));
        var other = BookingEntity.builder().id(18L)
                .training(TrainingEntity.builder().id(43L).build()).status(BookingStatus.CONFIRMED).build();
        when(bookings.findById(18L)).thenReturn(Optional.of(other));
        assertThrows(EntityNotFoundException.class,
                () -> service(START).markAttendance(owner(), 42, 18, AttendanceStatus.PRESENT));
        assertEquals(AttendanceStatus.NOT_MARKED, booking.getAttendance());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"TRAINER", "ADMIN"})
    void completionFinalizesOnlyUnmarkedConfirmedBookingsAndRepeatPreservesResults(UserRole role) {
        List<BookingEntity> roster = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            roster.add(booking(20 + i, 100 + i, BookingStatus.CONFIRMED,
                    i < 6 ? AttendanceStatus.PRESENT : i == 6 ? AttendanceStatus.ABSENT : AttendanceStatus.NOT_MARKED));
        }
        var cancelled = booking(31, 111, BookingStatus.CANCELLED, AttendanceStatus.NOT_MARKED);
        when(bookings.findByTrainingIdAndStatusAndAttendance(42, BookingStatus.CONFIRMED, AttendanceStatus.NOT_MARKED))
                .thenReturn(roster.subList(7, 10));
        when(bookings.findByTrainingIdAndStatusAndAttendance(42, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT))
                .thenReturn(roster.subList(0, 6));
        var actor = role == UserRole.TRAINER ? owner() : user(1, UserRole.ADMIN);
        var completed = service(END).complete(actor, 42, null);
        assertEquals(TrainingStatus.COMPLETED, completed.getStatus());
        assertEquals(6, roster.stream().filter(b -> b.getAttendance() == AttendanceStatus.PRESENT).count());
        assertEquals(4, roster.stream().filter(b -> b.getAttendance() == AttendanceStatus.ABSENT).count());
        assertEquals(AttendanceStatus.NOT_MARKED, cancelled.getAttendance());
        assertEquals(10, training.getBookedCount());
        assertEquals(END, roster.get(7).getUpdatedAt());
        assertEquals(START.minusSeconds(10), roster.get(0).getUpdatedAt());
        assertEquals(END, service(END.plusSeconds(300)).complete(actor, 42, null).getUpdatedAt());
        verify(bookings, times(1)).findByTrainingIdAndStatusAndAttendance(42, BookingStatus.CONFIRMED, AttendanceStatus.NOT_MARKED);
        verify(rewards, times(1)).awardAttendance(8L, List.of(100L, 101L, 102L, 103L, 104L, 105L));
        assertThrows(ConflictException.class,
                () -> service(END).markAttendance(owner(), 42, 20, AttendanceStatus.ABSENT));
    }

    @Test
    void preservesCompletionRulesAndDoesNotFinalizeRejectedCompletion() {
        assertThrows(ConflictException.class, () -> service(END.minusSeconds(1)).complete(owner(), 42, null));
        assertThrows(ForbiddenException.class, () -> service(END).complete(user(99, UserRole.TRAINER), 42, null));
        assertThrows(ForbiddenException.class, () -> service(END).complete(user(9, UserRole.STUDENT), 42, null));
        training.cancel(START.minusSeconds(1));
        assertThrows(ConflictException.class, () -> service(END).complete(owner(), 42, null));
        verifyNoInteractions(bookings);
        verifyNoInteractions(rewards);
    }

    @Test
    void repeatCompletionDoesNotBackfillLegacyCompletedTraining() {
        training.complete(END.minusSeconds(60));
        service(END).complete(owner(), 42, null);
        verifyNoInteractions(bookings);
        verifyNoInteractions(rewards);
        assertEquals(AttendanceStatus.NOT_MARKED, booking.getAttendance());
    }

    @Test
    void historiesSelectOnlyCurrentStudentAndIncludeAttendance() {
        var second = booking(18, 10, BookingStatus.CONFIRMED, AttendanceStatus.ABSENT);
        when(bookings.findByStudentId(eq(9L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(booking)));
        when(bookings.findByStudentId(eq(10L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(second)));
        var firstHistory = service(END).studentBookings(user(9, UserRole.STUDENT), new PageRequest(), null);
        var secondHistory = service(END).studentBookings(user(10, UserRole.STUDENT), new PageRequest(), null);
        assertEquals(List.of(9L), firstHistory.getItems().stream().map(Booking::getStudentId).toList());
        assertEquals(AttendanceStatus.NOT_MARKED, firstHistory.getItems().getFirst().getAttendance());
        assertEquals(List.of(10L), secondHistory.getItems().stream().map(Booking::getStudentId).toList());
        assertEquals(AttendanceStatus.ABSENT, secondHistory.getItems().getFirst().getAttendance());
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"TRAINER", "ADMIN"})
    void managersSeeAllConfirmedAttendeesWithMarks(UserRole role) {
        when(trainings.findById(42L)).thenReturn(Optional.of(training));
        when(bookings.findByTrainingIdAndStatus(eq(42L), eq(BookingStatus.CONFIRMED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(booking,
                        booking(18, 10, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT))));
        var result = service(START).attendees(role == UserRole.TRAINER ? owner() : user(1, role), 42, new PageRequest());
        assertEquals(List.of(AttendanceStatus.NOT_MARKED, AttendanceStatus.PRESENT),
                result.getItems().stream().map(Attendee::getAttendance).toList());
    }

    @Test
    void studentsAndOtherTrainersCannotReadRoster() {
        when(trainings.findById(42L)).thenReturn(Optional.of(training));
        assertThrows(ForbiddenException.class,
                () -> service(START).attendees(user(9, UserRole.STUDENT), 42, new PageRequest()));
        assertThrows(ForbiddenException.class,
                () -> service(START).attendees(user(99, UserRole.TRAINER), 42, new PageRequest()));
        verifyNoInteractions(bookings);
    }

    private TrainingService service(Instant now) {
        return new TrainingService(trainings, bookings, users, trainingMapper, bookingMapper, rewards,
                Clock.fixed(now, ZoneOffset.UTC), mock(com.gymbooking.payment.service.BookingPaymentService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS)));
    }

    @Test
    void onlyFinalAttendanceEarnsStarsAndCancelledBookingIsExcluded() {
        var correctedToPresent = booking(18, 10, BookingStatus.CONFIRMED, AttendanceStatus.ABSENT);
        var cancelled = booking(19, 11, BookingStatus.CANCELLED, AttendanceStatus.PRESENT);
        when(bookings.findById(17L)).thenReturn(Optional.of(booking));
        when(bookings.findById(18L)).thenReturn(Optional.of(correctedToPresent));
        service(START).markAttendance(owner(), 42, 17, AttendanceStatus.PRESENT);
        service(START.plusSeconds(1)).markAttendance(owner(), 42, 17, AttendanceStatus.ABSENT);
        service(START.plusSeconds(2)).markAttendance(owner(), 42, 18, AttendanceStatus.PRESENT);
        verifyNoInteractions(rewards);
        List<BookingEntity> roster = List.of(booking, correctedToPresent, cancelled);
        when(bookings.findByTrainingIdAndStatusAndAttendance(42, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT))
                .thenAnswer(call -> roster.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED
                        && b.getAttendance() == AttendanceStatus.PRESENT).toList());
        service(END).complete(owner(), 42, null);
        verify(rewards).awardAttendance(8L, List.of(10L));
    }

    @Test
    void awardFailureRollsBackTheEntireCompletionTransaction() {
        when(bookings.findByTrainingIdAndStatusAndAttendance(42, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT))
                .thenReturn(List.of(booking(18, 10, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT),
                        booking(19, 11, BookingStatus.CONFIRMED, AttendanceStatus.PRESENT)));
        doThrow(new IllegalStateException("second student's write failed"))
                .when(rewards).awardAttendance(8L, List.of(10L, 11L));
        var manager = mock(org.springframework.transaction.PlatformTransactionManager.class);
        var status = mock(org.springframework.transaction.TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(status);
        var factory = new org.springframework.aop.framework.ProxyFactory(service(END));
        factory.addAdvice(new org.springframework.transaction.interceptor.TransactionInterceptor(manager,
                new org.springframework.transaction.annotation.AnnotationTransactionAttributeSource()));
        var proxy = (TrainingService) factory.getProxy();
        assertThrows(IllegalStateException.class, () -> proxy.complete(owner(), 42, null));
        verify(manager).rollback(status);
        verify(manager, never()).commit(any());
    }

    @Test
    void deletingTrainingNeverRecalculatesOrDeletesRewards() {
        service(END).delete(user(1, UserRole.ADMIN), 42);
        verify(trainings).delete(training);
        verifyNoInteractions(rewards);
    }

    private BookingEntity booking(long id, long studentId, BookingStatus status, AttendanceStatus attendance) {
        return BookingEntity.builder().id(id).training(training)
                .student(UserEntity.builder().id(studentId).firstName("Student").lastName("Name").nickName("Student_").build())
                .status(status).attendance(attendance).createdAt(START.minusSeconds(10)).updatedAt(START.minusSeconds(10)).build();
    }

    private static User owner() { return user(8, UserRole.TRAINER); }

    private static User user(long id, UserRole role) {
        return new User(id, "user@example.test", "First", "Last", "Nick", role, true, START, START);
    }

    private static void assertCode(String expected, BusinessException error) {
        assertEquals(expected, error.getCode());
    }
}
