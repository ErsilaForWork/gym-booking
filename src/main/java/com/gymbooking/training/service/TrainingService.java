package com.gymbooking.training.service;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.training.dto.CreateTrainingRequest;
import com.gymbooking.training.exception.AlreadyBookedException;
import com.gymbooking.training.exception.TrainingFullException;
import com.gymbooking.training.mapper.BookingMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.Attendee;
import com.gymbooking.training.model.AttendanceStatus;
import com.gymbooking.training.model.Booking;
import com.gymbooking.training.model.BookingEntity;
import com.gymbooking.training.model.BookingStatus;
import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingLanguage;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.repository.BookingReference;
import com.gymbooking.training.repository.BookingRepository;
import com.gymbooking.training.repository.TrainingRepository;
import com.gymbooking.rewards.service.RewardsService;
import com.gymbooking.payment.service.BookingPaymentService;
import com.gymbooking.payment.model.BookingQuote;
import com.gymbooking.payment.service.WalletService;
import com.gymbooking.payment.service.Money;
import com.gymbooking.subscription.service.SubscriptionService;
import com.gymbooking.subscription.dto.PurchasedSubscriptionResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Slf4j
public class TrainingService {
    private final TrainingRepository trainings;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final TrainingMapper trainingMapper;
    private final BookingMapper bookingMapper;
    private final RewardsService rewards;
    private final Clock clock;
    private final BookingPaymentService payments;
    private final SubscriptionService subscriptions;

    // Preserve source compatibility for existing unit tests and callers.
    public TrainingService(TrainingRepository trainings, BookingRepository bookings, UserRepository users,
                           TrainingMapper trainingMapper, BookingMapper bookingMapper, RewardsService rewards,
                           Clock clock, BookingPaymentService payments) {
        this(trainings, bookings, users, trainingMapper, bookingMapper, rewards, clock, payments, null);
    }

    @Autowired
    public TrainingService(TrainingRepository trainings, BookingRepository bookings, UserRepository users,
                           TrainingMapper trainingMapper, BookingMapper bookingMapper, RewardsService rewards,
                           Clock clock, BookingPaymentService payments, SubscriptionService subscriptions) {
        this.trainings = trainings;
        this.bookings = bookings;
        this.users = users;
        this.trainingMapper = trainingMapper;
        this.bookingMapper = bookingMapper;
        this.rewards = rewards;
        this.clock = clock;
        this.payments = payments;
        this.subscriptions = subscriptions;
    }

    @Transactional
    public Training create(User trainer, CreateTrainingRequest request, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        request.validateContent();
        Instant start = date(request.getStartTime(), "startTime");
        Instant end = date(request.getEndTime(), "endTime");
        Instant now = now();
        if (!start.isAfter(now)) {
            log.debug("Rejected training creation because the start time was not in the future [trainerId={}]",
                    trainer.getId());
            throw new RequestValidationException("startTime", "must be in the future");
        }
        if (!end.isAfter(start)) {
            log.debug("Rejected training creation because the end time did not follow the start time [trainerId={}]",
                    trainer.getId());
            throw new RequestValidationException("endTime", "must be after startTime");
        }
        TrainingEntity training = trainings.save(TrainingEntity.builder()
                .trainerId(trainer.getId())
                .title(request.getTitle().ru())
                .titleKk(request.getTitle().kk())
                .titleEn(request.getTitle().en())
                .description(request.getDescription() == null ? null : request.getDescription().ru())
                .descriptionKk(request.getDescription() == null ? null : request.getDescription().kk())
                .descriptionEn(request.getDescription() == null ? null : request.getDescription().en())
                .location(request.getLocation().ru())
                .locationKk(request.getLocation().kk())
                .locationEn(request.getLocation().en())
                .startTime(start)
                .endTime(end)
                .maxCapacity(request.getMaxCapacity())
                .price(request.getPrice())
                .rewardsEnabled(request.getRewardsEnabled())
                .status(TrainingStatus.OPEN)
                .createdAt(now)
                .updatedAt(now)
                .build());
        log.info("Prepared new training [trainingId={}, trainerId={}, capacity={}]",
                training.getId(), trainer.getId(), training.getMaxCapacity());
        return trainingMapper.toModel(training, language);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Training> catalog(TrainingStatus status, OffsetDateTime from, PageRequest page, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        Instant now = now();
        Instant lowerBound = from == null ? null : date(from, "from");
        return page.read(Sort.by("startTime", "id"), pageable ->
                trainings.catalog(status, lowerBound, now, pageable)
                        .map(training -> trainingMapper.toModel(training, language)));
    }

    public Training find(long id, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        return trainingMapper.toModel(training(id), language);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Training> published(User trainer, PageRequest page, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        return page.read(Sort.by(Sort.Direction.DESC, "startTime", "id"), pageable ->
                trainings.findByTrainerId(trainer.getId(), pageable)
                        .map(training -> trainingMapper.toModel(training, language)));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Attendee> attendees(User actor, long id, PageRequest page) {
        requireManager(actor, training(id));
        return page.read(Sort.by("createdAt", "id"), pageable ->
                bookings.findByTrainingIdAndStatus(id, BookingStatus.CONFIRMED, pageable)
                        .map(bookingMapper::toAttendee));
    }

    @Transactional
    public Attendee markAttendance(User actor, long id, long bookingId, AttendanceStatus attendance) {
        // The same lock serializes marking, completion and booking changes for this training.
        TrainingEntity training = lock(id);
        if (actor.getRole() != UserRole.TRAINER || training.getTrainerId() != actor.getId()) {
            throw new ForbiddenException("ACCESS_DENIED",
                    "Only the trainer who published this training can mark attendance.");
        }
        Instant now = now();
        if (training.getStatus() != TrainingStatus.OPEN || now.isBefore(training.getStartTime())) {
            throw new ConflictException("ATTENDANCE_CLOSED",
                    "Attendance is open from the training start until its manual completion.");
        }
        if (attendance == null || attendance == AttendanceStatus.NOT_MARKED) {
            throw new RequestValidationException("attendance", "must be PRESENT or ABSENT");
        }
        BookingEntity booking = bookings.findById(bookingId)
                .filter(value -> value.getTraining().getId() == id)
                .orElseThrow(() -> missingEntity("Booking", bookingId));
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("CONFIRMED_BOOKING_REQUIRED",
                    "Attendance can only be marked for a confirmed booking.");
        }
        booking.markAttendance(attendance, now);
        log.info("Marked attendance [trainingId={}, bookingId={}, trainerId={}, attendance={}]",
                id, bookingId, actor.getId(), attendance);
        return bookingMapper.toAttendee(booking);
    }

    @Transactional
    public Training cancel(User actor, long id, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        TrainingEntity training = lock(id);
        requireManager(actor, training);
        Instant now = now();
        if (training.getStatus() == TrainingStatus.CANCELLED) {
            log.debug("Skipped cancellation for an already cancelled training [trainingId={}]", id);
            return trainingMapper.toModel(training, language);
        }
        requireUpcoming(training, now, "TRAINING_NOT_CANCELLABLE", "The training cannot be cancelled");
        prepareTrainingFinancialUsers(training);
        if (subscriptions != null) subscriptions.releaseTraining(id);
        payments.refundTraining(id);
        int cancelledBookings = bookings.cancelForTraining(id, now);
        training.cancel(now);
        log.info("Marked training as cancelled [trainingId={}, actorId={}, cancelledBookings={}]",
                id, actor.getId(), cancelledBookings);
        return trainingMapper.toModel(training, language);
    }

    @Transactional
    public Training complete(User actor, long id, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        TrainingEntity training = lock(id);
        requireManager(actor, training);
        if (training.getStatus() == TrainingStatus.COMPLETED) {
            return trainingMapper.toModel(training, language);
        }
        Instant now = now();
        if (training.getStatus() != TrainingStatus.OPEN || now.isBefore(training.getEndTime())) {
            throw new ConflictException("TRAINING_NOT_COMPLETABLE",
                    "Only an open training that has reached its end time can be completed.");
        }
        List<BookingEntity> confirmed = bookings.findByTrainingIdAndStatus(id,BookingStatus.CONFIRMED);
        prepareTrainingFinancialUsers(training,confirmed);
        confirmed.stream().filter(booking -> booking.getAttendance() == AttendanceStatus.NOT_MARKED)
                .forEach(booking -> booking.markAttendance(AttendanceStatus.ABSENT, now));
        payments.settle(training, confirmed);
        if (subscriptions != null) subscriptions.settleTraining(id, training.getTrainerId());
        if (training.isRewardsEnabled()) {
            rewards.awardAttendance(training.getTrainerId(), confirmed.stream()
                    .filter(booking -> booking.getAttendance() == AttendanceStatus.PRESENT)
                    .map(booking -> booking.getStudent().getId()).toList());
        }
        training.complete(now);
        log.info("Marked training as completed [trainingId={}, actorId={}]", id, actor.getId());
        return trainingMapper.toModel(training, language);
    }

    @Transactional
    public void delete(User admin, long id) {
        TrainingEntity training = lock(id);
        prepareTrainingFinancialUsers(training);
        if (subscriptions != null) subscriptions.releaseTraining(id);
        payments.refundTraining(id);
        trainings.delete(training);
        log.info("Marked training for deletion [trainingId={}, adminId={}]", id, admin.getId());
    }

    @Transactional
    public Booking book(User student, long trainingId, String lang) {
        return book(student, trainingId, lang, null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BookingQuote quote(User student, long trainingId, Long discountPurchaseId) {
        WalletService.requireRole(student, UserRole.STUDENT);
        TrainingEntity training = training(trainingId);
        requireBookable(student, training, now());
        return payments.quote(student.getId(), training, discountPurchaseId);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BookingQuote quoteWithSubscription(User student, long trainingId, long subscriptionId) {
        WalletService.requireRole(student, UserRole.STUDENT);
        TrainingEntity training = training(trainingId);
        requireBookable(student, training, now());
        if (subscriptions == null) throw new ConflictException("SUBSCRIPTION_NOT_ELIGIBLE","Subscriptions are unavailable.");
        PurchasedSubscriptionResponse subscription = subscriptions.validateQuote(student,training,subscriptionId);
        return new BookingQuote(training.getPrice(),null,0,Money.ZERO,"KZT",
                true,subscription.id(),1,subscription.remainingSessions(),Money.ZERO);
    }

    @Transactional
    public Booking book(User student, long trainingId, String lang, Long discountPurchaseId) {
        WalletService.requireRole(student, UserRole.STUDENT);
        TrainingLanguage language = TrainingLanguage.parse(lang);
        TrainingEntity training = lock(trainingId);
        Instant now = now();
        requireBookable(student, training, now);
        payments.prepare(student.getId());
        BookingEntity booking = bookings.save(BookingEntity.builder()
                .training(training)
                .student(users.getReferenceById(student.getId()))
                .status(BookingStatus.CONFIRMED)
                .createdAt(now)
                .updatedAt(now)
                .build());
        payments.charge(booking, discountPurchaseId);
        training.changeBookedCount(1, now);
        log.info("Prepared new booking [bookingId={}, trainingId={}, studentId={}, bookedCount={}]",
                booking.getId(), trainingId, student.getId(), training.getBookedCount());
        return bookingMapper.toModel(booking, language);
    }

    @Transactional
    public Booking bookWithSubscription(User student, long trainingId, String lang, long subscriptionId) {
        WalletService.requireRole(student, UserRole.STUDENT);
        if (subscriptions == null) throw new ConflictException("SUBSCRIPTION_NOT_ELIGIBLE","Subscriptions are unavailable.");
        TrainingLanguage language = TrainingLanguage.parse(lang);
        TrainingEntity training = lock(trainingId);
        Instant now = now();
        requireBookable(student, training, now);
        payments.prepareUsers(List.of(student.getId(),training.getTrainerId()));
        subscriptions.validateQuote(student,training,subscriptionId);
        BookingEntity booking = bookings.save(BookingEntity.builder()
                .training(training).student(users.getReferenceById(student.getId()))
                .status(BookingStatus.CONFIRMED).createdAt(now).updatedAt(now)
                .subscriptionId(subscriptionId).build());
        booking.recordSubscription(subscriptionId);
        subscriptions.reserve(student,training,subscriptionId,booking.getId(),now);
        training.changeBookedCount(1,now);
        log.info("Prepared subscription booking [bookingId={}, trainingId={}, studentId={}, subscriptionId={}]",
                booking.getId(),trainingId,student.getId(),subscriptionId);
        return bookingMapper.toModel(booking,language);
    }

    // Shared time/capacity/duplicate policy, reusable by a future subscription booking.
    private void requireBookable(User student, TrainingEntity training, Instant now) {
        long trainingId = training.getId();
        requireUpcoming(training, now, "TRAINING_NOT_BOOKABLE", "A booking cannot be created");
        if (bookings.existsByTrainingIdAndStudentIdAndStatus(trainingId, student.getId(), BookingStatus.CONFIRMED)) {
            log.debug("Rejected duplicate booking [trainingId={}, studentId={}]", trainingId, student.getId());
            throw new AlreadyBookedException(trainingId);
        }
        if (training.getBookedCount() >= training.getMaxCapacity()) {
            log.debug("Rejected booking because the training was full [trainingId={}, studentId={}, capacity={}]",
                    trainingId, student.getId(), training.getMaxCapacity());
            throw new TrainingFullException(trainingId);
        }
    }

    @Transactional
    public void cancelBooking(User student, long id) {
        BookingReference reference = bookings.findReferenceById(id)
                .orElseThrow(() -> missingEntity("Booking", id));
        if (reference.getStudentId() != student.getId()) {
            log.debug("Rejected booking cancellation because the student was not the owner [bookingId={}, studentId={}]",
                    id, student.getId());
            throw new ForbiddenException("ACCESS_DENIED", "Only the student who made this booking can cancel it.");
        }
        TrainingEntity training = lock(reference.getTrainingId());
        BookingEntity current = bookings.findById(id).orElseThrow(() -> missingEntity("Booking", id));
        if (current.getStatus() == BookingStatus.CANCELLED) {
            log.debug("Skipped cancellation for an already cancelled booking [bookingId={}]", id);
            return;
        }
        Instant now = now();
        requireUpcoming(training, now, "BOOKING_NOT_CANCELLABLE", "The booking cannot be cancelled");
        payments.prepareUsers(List.of(student.getId(),training.getTrainerId()));
        if (current.getSubscriptionId() == null) payments.refund(current);
        if (subscriptions != null) subscriptions.releaseBooking(id);
        current.cancel(now);
        training.changeBookedCount(-1, now);
        log.info("Marked booking as cancelled [bookingId={}, trainingId={}, studentId={}, bookedCount={}]",
                id, training.getId(), student.getId(), training.getBookedCount());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<Booking> studentBookings(User student, PageRequest page, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        return page.read(Sort.by(Sort.Direction.DESC, "createdAt", "id"), pageable ->
                bookings.findByStudentId(student.getId(), pageable)
                        .map(booking -> bookingMapper.toModel(booking, language)));
    }

    TrainingEntity lock(long id) {
        return trainings.findLockedById(id).orElseThrow(() -> missingEntity("Training", id));
    }

    TrainingEntity training(long id) {
        return trainings.findById(id).orElseThrow(() -> missingEntity("Training", id));
    }

    private static EntityNotFoundException missingEntity(String entity, long id) {
        log.debug("Did not find requested entity [entity={}, id={}]", entity, id);
        return new EntityNotFoundException(entity, id);
    }

    private void prepareTrainingFinancialUsers(TrainingEntity training) {
        prepareTrainingFinancialUsers(training,bookings.findByTrainingIdAndStatus(
                training.getId(),BookingStatus.CONFIRMED));
    }

    private void prepareTrainingFinancialUsers(TrainingEntity training,List<BookingEntity> confirmed) {
        List<Long> userIds = new java.util.ArrayList<>();
        userIds.add(training.getTrainerId());
        userIds.addAll(confirmed.stream().map(booking -> booking.getStudent().getId()).toList());
        userIds.addAll(payments.affectedStudentIds(training.getId()));
        if (subscriptions != null) userIds.addAll(subscriptions.affectedTrainingUserIds(training.getId()));
        payments.prepareUsers(userIds);
    }

    static void requireManager(User actor, TrainingEntity training) {
        if (actor.getRole() != UserRole.ADMIN
                && (actor.getRole() != UserRole.TRAINER || training.getTrainerId() != actor.getId())) {
            log.debug("Denied training management to a non-owner [trainingId={}, actorId={}, role={}]",
                    training.getId(), actor.getId(), actor.getRole());
            throw new ForbiddenException("ACCESS_DENIED",
                    "Only the trainer who published this training or an administrator can perform this operation.");
        }
    }

    private static void requireUpcoming(TrainingEntity training, Instant now, String code, String operation) {
        String subject = operation + " because training " + training.getId();
        if (training.getStatus() != TrainingStatus.OPEN) {
            log.debug("Rejected operation because the training was not open [trainingId={}, status={}, code={}]",
                    training.getId(), training.getStatus(), code);
            throw new ConflictException(code, subject + " has status " + training.getStatus() + ".");
        }
        if (!training.getStartTime().isAfter(now)) {
            log.debug("Rejected operation because the training had already started [trainingId={}, code={}]",
                    training.getId(), code);
            throw new ConflictException(code, subject + " has already started.");
        }
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static Instant date(OffsetDateTime value, String field) {
        OffsetDateTime utc = value.withOffsetSameInstant(ZoneOffset.UTC);
        if (utc.getYear() < 1 || utc.getYear() > 9999) {
            throw new RequestValidationException(field, "must fall in the UTC year range 0001–9999");
        }
        return utc.toInstant().truncatedTo(ChronoUnit.MICROS);
    }
}
