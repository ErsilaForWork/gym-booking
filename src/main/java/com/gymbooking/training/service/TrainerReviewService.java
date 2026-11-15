package com.gymbooking.training.service;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.ConflictException;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.NotFoundException;
import com.gymbooking.training.dto.TrainerReviewRequest;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.model.TrainerRating;
import com.gymbooking.training.model.TrainerReview;
import com.gymbooking.training.model.TrainerReviewEntity;
import com.gymbooking.training.repository.TrainerReviewRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class TrainerReviewService {
    private final UserRepository users;
    private final TrainerReviewRepository reviews;
    private final FeedbackMapper mapper;
    private final Clock clock;

    @Transactional
    public TrainerReview create(User student, long trainerId, TrainerReviewRequest request) {
        requireStudent(student);
        requireTrainer(trainerId);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        TrainerReviewEntity review = TrainerReviewEntity.builder()
                .trainerId(trainerId)
                .student(users.getReferenceById(student.getId()))
                .rating(request.rating().shortValue())
                .text(request.text())
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException failure) {
            if (failure.getCause() instanceof ConstraintViolationException violation
                    && "uq_trainer_reviews_trainer_student".equals(violation.getConstraintName())) {
                throw new ConflictException("TRAINER_REVIEW_ALREADY_EXISTS", "You have already reviewed this trainer.");
            }
            throw failure;
        }
        return mapper.toReview(review);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TrainerReview my(User student, long trainerId) {
        requireStudent(student);
        requireTrainer(trainerId);
        return mapper.toReview(reviews.findByTrainerIdAndStudentId(trainerId, student.getId())
                .orElseThrow(TrainerReviewService::missingReview));
    }

    @Transactional
    public TrainerReview update(User student, long trainerId, TrainerReviewRequest request) {
        requireStudent(student);
        requireTrainer(trainerId);
        TrainerReviewEntity review = lockReview(student, trainerId);
        review.edit(request.rating().shortValue(), request.text(), clock.instant().truncatedTo(ChronoUnit.MICROS));
        return mapper.toReview(review);
    }

    @Transactional
    public void delete(User student, long trainerId) {
        requireStudent(student);
        requireTrainer(trainerId);
        reviews.delete(lockReview(student, trainerId));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<TrainerReview> list(long trainerId, PageRequest page) {
        requireTrainer(trainerId);
        return page.read(Sort.by(Sort.Direction.DESC, "createdAt", "id"), pageable ->
                reviews.findByTrainerId(trainerId, pageable).map(mapper::toReview));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TrainerRating rating(long trainerId) {
        requireTrainer(trainerId);
        TrainerReviewRepository.RatingSummary summary = reviews.summarize(trainerId);
        BigDecimal average = summary.getAverageRating();
        return new TrainerRating(trainerId, average == null ? null : average.setScale(2, RoundingMode.HALF_UP),
                summary.getReviewCount());
    }

    private static void requireStudent(User actor) {
        if (!actor.isVerified()) {
            throw new EmailNotVerifiedException();
        }
        if (actor.getRole() != UserRole.STUDENT) {
            throw new ForbiddenException("ACCESS_DENIED", "Only students can manage their own trainer reviews.");
        }
    }

    private void requireTrainer(long id) {
        if (!users.existsByIdAndRoleAndVerifiedTrue(id, UserRole.TRAINER)) {
            throw new EntityNotFoundException("Trainer", id);
        }
    }

    private TrainerReviewEntity lockReview(User student, long trainerId) {
        return reviews.findLockedByTrainerIdAndStudentId(trainerId, student.getId())
                .orElseThrow(TrainerReviewService::missingReview);
    }

    private static NotFoundException missingReview() {
        return new NotFoundException("NOT_FOUND", "Your review for this trainer was not found.");
    }
}
