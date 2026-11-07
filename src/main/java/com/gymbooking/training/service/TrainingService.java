package com.gymbooking.training.service;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.Api;
import com.gymbooking.common.ApiFailure;
import com.gymbooking.common.Audit;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.training.dto.CreateTrainingRequest;
import com.gymbooking.training.mapper.BookingMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.Attendee;
import com.gymbooking.training.model.Booking;
import com.gymbooking.training.model.BookingEntity;
import com.gymbooking.training.model.BookingStatus;
import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.repository.BookingReference;
import com.gymbooking.training.repository.BookingRepository;
import com.gymbooking.training.repository.TrainingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class TrainingService {
    private final TrainingRepository trainings;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final TrainingMapper trainingMapper;
    private final BookingMapper bookingMapper;
    private final Clock clock;

    @Transactional
    public Training create(User trainer, CreateTrainingRequest request) {
        Instant start = date(request.getStartTime(), "startTime");
        Instant end = date(request.getEndTime(), "endTime");
        Instant now = now();
        if (!start.isAfter(now)) {
            throw Api.validation("startTime", "must be in the future");
        }
        if (!end.isAfter(start)) {
            throw Api.validation("endTime", "must be after startTime");
        }
        TrainingEntity training = trainings.save(TrainingEntity.builder()
                .trainerId(trainer.getId())
                .title(request.getTitle())
                .description(request.getDescription())
                .location(request.getLocation())
                .startTime(start)
                .endTime(end)
                .maxCapacity(request.getMaxCapacity())
                .status(TrainingStatus.OPEN)
                .createdAt(now)
                .updatedAt(now)
                .build());
        Audit.changed("training_created", trainer.getId(), training.getId());
        return trainingMapper.toModel(training, now);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Training> catalog(TrainingStatus status, OffsetDateTime from, PageRequest page) {
        Instant now = now();
        Instant lowerBound = from == null ? null : date(from, "from");
        return page.read(Sort.by("startTime", "id"), pageable ->
                trainings.catalog(status, lowerBound, now, pageable)
                        .map(training -> trainingMapper.toModel(training, now)));
    }

    public Training find(long id) {
        return trainingMapper.toModel(training(id), now());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Training> published(User trainer, PageRequest page) {
        Instant now = now();
        return page.read(Sort.by(Sort.Direction.DESC, "startTime", "id"), pageable ->
                trainings.findByTrainerId(trainer.getId(), pageable)
                        .map(training -> trainingMapper.toModel(training, now)));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Attendee> attendees(User actor, long id, PageRequest page) {
        requireManager(actor, training(id));
        return page.read(Sort.by("createdAt", "id"), pageable ->
                bookings.findByTrainingIdAndStatus(id, BookingStatus.CONFIRMED, pageable)
                        .map(bookingMapper::toAttendee));
    }

    @Transactional
    public Training cancel(User actor, long id) {
        TrainingEntity training = lock(id);
        requireManager(actor, training);
        Instant now = now();
        if (training.getStatus() == TrainingStatus.CANCELLED) {
            return trainingMapper.toModel(training, now);
        }
        if (!openForChanges(training, now)) {
            throw Api.conflict("TRAINING_NOT_CANCELLABLE", "Only upcoming open trainings can be cancelled.");
        }
        bookings.cancelForTraining(id, now);
        training.cancel(now);
        Audit.changed("training_cancelled", actor.getId(), id);
        return trainingMapper.toModel(training, now);
    }

    @Transactional
    public void delete(User admin, long id) {
        trainings.delete(lock(id));
        Audit.changed("training_deleted", admin.getId(), id);
    }

    @Transactional
    public Booking book(User student, long trainingId) {
        TrainingEntity training = lock(trainingId);
        Instant now = now();
        if (!openForChanges(training, now)) {
            throw Api.conflict("TRAINING_NOT_BOOKABLE", "Only upcoming open trainings can be booked.");
        }
        if (bookings.existsByTrainingIdAndStudentIdAndStatus(trainingId, student.getId(), BookingStatus.CONFIRMED)) {
            throw alreadyBooked();
        }
        if (training.getBookedCount() >= training.getMaxCapacity()) {
            throw Api.conflict("TRAINING_FULL", "This training has no available seats.");
        }
        BookingEntity booking = bookings.save(BookingEntity.builder()
                .training(training)
                .student(users.getReferenceById(student.getId()))
                .status(BookingStatus.CONFIRMED)
                .createdAt(now)
                .updatedAt(now)
                .build());
        training.changeBookedCount(1, now);
        Audit.changed("booking_created", student.getId(), booking.getId());
        return bookingMapper.toModel(booking, now);
    }

    @Transactional
    public void cancelBooking(User student, long id) {
        BookingReference reference = bookings.findReferenceById(id).orElseThrow(() -> Api.notFound("Booking"));
        if (reference.getStudentId() != student.getId()) {
            throw Api.forbidden();
        }
        TrainingEntity training = lock(reference.getTrainingId());
        BookingEntity current = bookings.findById(id).orElseThrow(() -> Api.notFound("Booking"));
        if (current.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        Instant now = now();
        if (!openForChanges(training, now)) {
            throw Api.conflict("BOOKING_NOT_CANCELLABLE", "Only bookings for upcoming open trainings can be cancelled.");
        }
        current.cancel(now);
        training.changeBookedCount(-1, now);
        Audit.changed("booking_cancelled", student.getId(), id);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Booking> studentBookings(User student, PageRequest page) {
        Instant now = now();
        return page.read(Sort.by(Sort.Direction.DESC, "createdAt", "id"), pageable ->
                bookings.findByStudentId(student.getId(), pageable)
                        .map(booking -> bookingMapper.toModel(booking, now)));
    }

    private TrainingEntity lock(long id) {
        return trainings.findLockedById(id).orElseThrow(() -> Api.notFound("Training"));
    }

    private TrainingEntity training(long id) {
        return trainings.findById(id).orElseThrow(() -> Api.notFound("Training"));
    }

    private static void requireManager(User actor, TrainingEntity training) {
        if (actor.getRole() != UserRole.ADMIN && training.getTrainerId() != actor.getId()) {
            throw Api.forbidden();
        }
    }

    private static boolean openForChanges(TrainingEntity training, Instant now) {
        return training.getStatus() == TrainingStatus.OPEN && training.getStartTime().isAfter(now);
    }

    private static ApiFailure alreadyBooked() {
        return Api.conflict("ALREADY_BOOKED", "You already have an active booking for this training.");
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static Instant date(OffsetDateTime value, String field) {
        OffsetDateTime utc = value.withOffsetSameInstant(ZoneOffset.UTC);
        if (utc.getYear() < 1 || utc.getYear() > 9999) {
            throw Api.validation(field, "must fall in the UTC year range 0001–9999");
        }
        return utc.toInstant().truncatedTo(ChronoUnit.MICROS);
    }
}
