package com.gymbooking.training.service;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.TrainerCard;
import com.gymbooking.training.model.TrainerProfile;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.model.TrainingLanguage;
import com.gymbooking.training.repository.TrainerReviewRepository;
import com.gymbooking.training.repository.TrainingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrainerCatalogService {
    private final UserRepository users;
    private final TrainerReviewRepository reviews;
    private final TrainingRepository trainings;
    private final TrainingMapper trainingMapper;
    private final FeedbackMapper feedbackMapper;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<TrainerCard> catalog(User actor, String search, BigDecimal minRating, PageRequest page) {
        requireAllowed(actor);
        String pattern = search == null || search.isBlank() ? null : "%" + search.strip().toLowerCase() + "%";
        return page.read(Sort.by(Sort.Direction.ASC, "firstName", "lastName", "id"), pageable ->
                users.catalog(pattern, minRating, pageable).map(entity -> card(entity)));
    }

    @Transactional(readOnly = true)
    public TrainerProfile profile(User actor, long trainerId, String lang) {
        TrainingLanguage language = TrainingLanguage.parse(lang);
        requireAllowed(actor);
        UserEntity trainer = users.findById(trainerId)
                .filter(value -> value.getRole() == UserRole.TRAINER && value.isVerified())
                .orElseThrow(() -> new EntityNotFoundException("Trainer", trainerId));

        TrainerReviewRepository.RatingSummary summary = reviews.summarize(trainerId);
        BigDecimal average = summary.getAverageRating();
        BigDecimal rating = average == null ? null : average.setScale(2, RoundingMode.HALF_UP);
        var upcoming = trainings.findByTrainerIdAndStatusAndStartTimeAfterOrderByStartTimeAsc(
                        trainerId, TrainingStatus.OPEN, clock.instant())
                .stream().map(training -> trainingMapper.toModel(training, language)).toList();
        var publicReviews = reviews.findAllByTrainerIdOrderByCreatedAtDescIdDesc(trainerId)
                .stream().map(feedbackMapper::toReview).toList();

        return new TrainerProfile(trainer.getId(), trainer.getFirstName(), trainer.getLastName(), trainer.getNickName(),
                rating, summary.getReviewCount(), upcoming, publicReviews);
    }

    public static boolean ratingMatches(BigDecimal average, BigDecimal minimum) {
        return minimum == null || average != null && average.compareTo(minimum) >= 0;
    }

    private TrainerCard card(UserEntity trainer) {
        TrainerReviewRepository.RatingSummary summary = reviews.summarize(trainer.getId());
        BigDecimal average = summary.getAverageRating();
        BigDecimal rating = average == null ? null : average.setScale(2, RoundingMode.HALF_UP);
        return new TrainerCard(trainer.getId(), trainer.getFirstName(), trainer.getLastName(), trainer.getNickName(),
                rating, summary.getReviewCount());
    }

    private static void requireAllowed(User actor) {
        if (!actor.isVerified()) {
            throw new EmailNotVerifiedException();
        }
        if (actor.getRole() != UserRole.STUDENT && actor.getRole() != UserRole.TRAINER
                && actor.getRole() != UserRole.ADMIN) {
            throw new ForbiddenException("ACCESS_DENIED", "Your role cannot access trainer profiles.");
        }
    }
}
