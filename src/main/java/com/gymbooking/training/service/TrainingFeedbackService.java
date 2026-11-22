package com.gymbooking.training.service;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.NotFoundException;
import com.gymbooking.training.dto.TrainingFeedbackRequest;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.model.BookingStatus;
import com.gymbooking.training.model.BookingEntity;
import com.gymbooking.training.model.AttendanceStatus;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingFeedback;
import com.gymbooking.training.model.TrainingFeedbackEntity;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.repository.BookingRepository;
import com.gymbooking.training.repository.TrainingFeedbackRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class TrainingFeedbackService {
    private final TrainingService trainings;
    private final BookingRepository bookings;
    private final TrainingFeedbackRepository feedbacks;
    private final UserRepository users;
    private final FeedbackMapper mapper;
    private final Clock clock;

    @Transactional
    public TrainingFeedback create(User student, long trainingId, TrainingFeedbackRequest request) {
        TrainingEntity training = trainings.lock(trainingId);
        if (training.getStatus() != TrainingStatus.COMPLETED) {
            throw new ConflictException("TRAINING_NOT_COMPLETED", "Feedback requires a completed training.");
        }
        BookingEntity booking = bookings.findByTrainingIdAndStudentIdAndStatus(trainingId, student.getId(), BookingStatus.CONFIRMED)
                .orElseThrow(() -> new ForbiddenException("CONFIRMED_BOOKING_REQUIRED", "Feedback requires your confirmed booking."));
        if (booking.getAttendance() != AttendanceStatus.PRESENT) {
            throw new ForbiddenException("ATTENDANCE_REQUIRED", "Feedback requires your attendance marked as PRESENT.");
        }
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        TrainingFeedbackEntity feedback = TrainingFeedbackEntity.builder()
                .trainingId(trainingId)
                .student(users.getReferenceById(student.getId()))
                .rating(request.rating().shortValue())
                .positiveText(request.positiveText())
                .improvementText(request.improvementText())
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            feedbacks.saveAndFlush(feedback);
        } catch (DataIntegrityViolationException failure) {
            if (failure.getCause() instanceof ConstraintViolationException violation
                    && "uq_training_feedbacks_training_student".equals(violation.getConstraintName())) {
                throw new ConflictException("TRAINING_FEEDBACK_ALREADY_EXISTS",
                        "You have already left feedback for this training.");
            }
            throw failure;
        }
        return mapper.toFeedback(feedback);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TrainingFeedback my(User student, long trainingId) {
        trainings.training(trainingId);
        return mapper.toFeedback(ownFeedback(student, trainingId));
    }

    @Transactional
    public TrainingFeedback update(User student, long trainingId, TrainingFeedbackRequest request) {
        trainings.lock(trainingId);
        TrainingFeedbackEntity feedback = ownFeedback(student, trainingId);
        feedback.edit(request.rating().shortValue(), request.positiveText(), request.improvementText(),
                clock.instant().truncatedTo(ChronoUnit.MICROS));
        return mapper.toFeedback(feedback);
    }

    @Transactional
    public void delete(User student, long trainingId) {
        trainings.lock(trainingId);
        feedbacks.delete(ownFeedback(student, trainingId));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<TrainingFeedback> list(User actor, long trainingId, PageRequest page) {
        TrainingService.requireManager(actor, trainings.training(trainingId));
        return page.read(Sort.by(Sort.Direction.DESC, "createdAt", "id"), pageable ->
                feedbacks.findByTrainingId(trainingId, pageable).map(mapper::toFeedback));
    }

    private TrainingFeedbackEntity ownFeedback(User student, long trainingId) {
        return feedbacks.findByTrainingIdAndStudentId(trainingId, student.getId())
                .orElseThrow(() -> new NotFoundException("NOT_FOUND", "Your feedback for this training was not found."));
    }
}
