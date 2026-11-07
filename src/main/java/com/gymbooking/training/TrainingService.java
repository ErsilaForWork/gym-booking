package com.gymbooking.training;

import com.gymbooking.auth.User;
import com.gymbooking.common.Api;
import com.gymbooking.common.Audit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Service
class TrainingService {
    private final TrainingRepository trainings;
    private final BookingRepository bookings;
    private final Clock clock;

    TrainingService(TrainingRepository trainings, BookingRepository bookings, Clock clock) {
        this.trainings = trainings;
        this.bookings = bookings;
        this.clock = clock;
    }

    @Transactional
    public Training create(User trainer, TrainingController.Create request) {
        Instant start = date(request.startTime(), "startTime");
        Instant end = date(request.endTime(), "endTime");
        if (!start.isAfter(clock.instant())) {
            throw Api.validation("startTime", "must be in the future");
        }
        if (!end.isAfter(start)) {
            throw Api.validation("endTime", "must be after startTime");
        }
        Training training = trainings.insert(trainer.id(), request, start, end);
        Audit.changed("training_created", trainer.id(), training.id());
        return training;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.Page<Training> catalog(Training.Status status, OffsetDateTime from, Api.PageRequest page) {
        return trainings.catalog(status, from == null ? null : date(from, "from"), page);
    }

    Training find(long id) {
        return trainings.find(id).orElseThrow(() -> Api.notFound("Training"));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.Page<Training> published(User trainer, Api.PageRequest page) {
        return trainings.published(trainer.id(), page);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.Page<BookingRepository.Attendee> attendees(User actor, long id, Api.PageRequest page) {
        requireManager(actor, find(id));
        return bookings.attendees(id, page);
    }

    @Transactional
    public Training cancel(User actor, long id) {
        Training training = lock(id);
        requireManager(actor, training);
        if (training.status() == Training.Status.CANCELLED) {
            return training;
        }
        Instant now = clock.instant();
        if (!openForChanges(training, now)) {
            throw Api.conflict("TRAINING_NOT_CANCELLABLE", "Only upcoming open trainings can be cancelled.");
        }
        bookings.cancelForTraining(id, now);
        Training cancelled = trainings.cancel(id, now);
        Audit.changed("training_cancelled", actor.id(), id);
        return cancelled;
    }

    @Transactional
    public void delete(User admin, long id) {
        if (!trainings.delete(id)) {
            throw Api.notFound("Training");
        }
        Audit.changed("training_deleted", admin.id(), id);
    }

    @Transactional
    public Booking book(User student, long trainingId) {
        Training training = lock(trainingId);
        Instant now = clock.instant();
        if (!openForChanges(training, now)) {
            throw Api.conflict("TRAINING_NOT_BOOKABLE", "Only upcoming open trainings can be booked.");
        }
        if (bookings.hasActiveBooking(trainingId, student.id())) {
            throw alreadyBooked();
        }
        if (training.bookedCount() >= training.maxCapacity()) {
            throw Api.conflict("TRAINING_FULL", "This training has no available seats.");
        }
        long bookingId = bookings.insert(trainingId, student.id(), now).orElseThrow(TrainingService::alreadyBooked);
        trainings.changeBookedCount(trainingId, 1, now);
        Audit.changed("booking_created", student.id(), bookingId);
        return booking(bookingId);
    }

    @Transactional
    public void cancelBooking(User student, long id) {
        Booking initial = booking(id);
        if (initial.studentId() != student.id()) {
            throw Api.forbidden();
        }
        Training training = lock(initial.trainingId());
        Booking current = booking(id);
        if (current.status() == Booking.Status.CANCELLED) {
            return;
        }
        Instant now = clock.instant();
        if (!openForChanges(training, now)) {
            throw Api.conflict("BOOKING_NOT_CANCELLABLE", "Only bookings for upcoming open trainings can be cancelled.");
        }
        bookings.cancel(id, now);
        trainings.changeBookedCount(training.id(), -1, now);
        Audit.changed("booking_cancelled", student.id(), id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.Page<Booking> studentBookings(User student, Api.PageRequest page) {
        return bookings.forStudent(student.id(), page);
    }

    private Training lock(long id) {
        return trainings.lock(id).orElseThrow(() -> Api.notFound("Training"));
    }

    private Booking booking(long id) {
        return bookings.find(id).orElseThrow(() -> Api.notFound("Booking"));
    }

    private static void requireManager(User actor, Training training) {
        if (actor.role() != User.Role.ADMIN && training.trainerId() != actor.id()) {
            throw Api.forbidden();
        }
    }

    private static boolean openForChanges(Training training, Instant now) {
        return training.status() == Training.Status.OPEN && training.startTime().isAfter(now);
    }

    private static Api.Failure alreadyBooked() {
        return Api.conflict("ALREADY_BOOKED", "You already have an active booking for this training.");
    }

    private static Instant date(OffsetDateTime value, String field) {
        OffsetDateTime utc = value.withOffsetSameInstant(ZoneOffset.UTC);
        if (utc.getYear() < 1 || utc.getYear() > 9999) {
            throw Api.validation(field, "must fall in the UTC year range 0001–9999");
        }
        return utc.toInstant().truncatedTo(ChronoUnit.MICROS);
    }
}
