package com.gymbooking.training.service;

import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.exception.EntityNotFoundException;
import com.gymbooking.training.mapper.FeedbackMapper;
import com.gymbooking.training.mapper.TrainingMapper;
import com.gymbooking.training.model.TrainerReview;
import com.gymbooking.training.model.TrainerReviewEntity;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingStatus;
import com.gymbooking.training.repository.TrainerReviewRepository;
import com.gymbooking.training.repository.TrainingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainerCatalogServiceTest {
    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");
    private final UserRepository users = mock(UserRepository.class);
    private final TrainerReviewRepository reviews = mock(TrainerReviewRepository.class);
    private final TrainingRepository trainings = mock(TrainingRepository.class);
    private final TrainerCatalogService service = new TrainerCatalogService(users, reviews, trainings,
            new TrainingMapper(), new FeedbackMapper(), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void catalogSearchAndRatingAreAppliedBeforePagination() {
        UserEntity ayan = trainer(3, "Ayan", "Ali", "AyanCoach");
        when(users.catalog(eq("%ayanc%"), eq(new BigDecimal("4.5")), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ayan)));
        when(reviews.summarize(3)).thenReturn(summary(new BigDecimal("4.50"), 2));

        var result = service.catalog(student(), "ayanc", new BigDecimal("4.5"), new PageRequest());

        assertEquals(1, result.getItems().size());
        assertEquals("AyanCoach", result.getItems().getFirst().nickName());
        assertEquals(0, new BigDecimal("4.50").compareTo(result.getItems().getFirst().averageRating()));
        verify(users).catalog(eq("%ayanc%"), eq(new BigDecimal("4.5")), any(Pageable.class));
    }

    @Test
    void ratingThresholdIsInclusiveAndRaisesPast45() {
        assertEquals(true, TrainerCatalogService.ratingMatches(new BigDecimal("4.50"), new BigDecimal("4.5")));
        assertEquals(false, TrainerCatalogService.ratingMatches(new BigDecimal("4.50"), new BigDecimal("4.6")));
        assertEquals(false, TrainerCatalogService.ratingMatches(null, new BigDecimal("1")));
    }

    @Test
    void profileIncludesTwoUpcomingTrainingsOneFullAndPublicReviews() {
        UserEntity ayan = trainer(3, "Ayan", "Ali", "AyanCoach");
        when(users.findById(3L)).thenReturn(java.util.Optional.of(ayan));
        TrainingEntity available = training(10, 3, NOW.plusSeconds(3600), 5, 2);
        TrainingEntity full = training(11, 3, NOW.plusSeconds(7200), 5, 5);
        when(trainings.findByTrainerIdAndStatusAndStartTimeAfterOrderByStartTimeAsc(3, TrainingStatus.OPEN, NOW))
                .thenReturn(List.of(available, full));
        when(reviews.findAllByTrainerIdOrderByCreatedAtDescIdDesc(3))
                .thenReturn(List.of(review(20, 3, 9)));
        when(reviews.summarize(3)).thenReturn(summary(new BigDecimal("4.50"), 1));

        var profile = service.profile(student(), 3, null);

        assertEquals("AyanCoach", profile.nickName());
        assertEquals(2, profile.upcomingTrainings().size());
        assertEquals(5, profile.upcomingTrainings().get(1).getMaxCapacity());
        assertEquals(5, profile.upcomingTrainings().get(1).getBookedCount());
        assertEquals(1, profile.publicReviews().size());
    }

    @Test
    void catalogAndProfileRequireAVerifiedAllowedRole() {
        User unverified = new User(9, "student@example.test", "S", "T", "student",
                UserRole.STUDENT, false, NOW, NOW);
        assertThrows(com.gymbooking.auth.exception.EmailNotVerifiedException.class,
                () -> service.catalog(unverified, null, null, new PageRequest()));
        assertThrows(com.gymbooking.auth.exception.EmailNotVerifiedException.class,
                () -> service.profile(unverified, 3, null));
    }

    @Test
    void profileRejectsUnknownOrNonTrainerUser() {
        when(users.findById(99L)).thenReturn(java.util.Optional.empty());
        assertThrows(EntityNotFoundException.class, () -> service.profile(student(), 99, null));
    }

    private User student() {
        return new User(9, "student@example.test", "S", "T", "student",
                UserRole.STUDENT, true, NOW, NOW);
    }

    private static UserEntity trainer(long id, String firstName, String lastName, String nickName) {
        return UserEntity.builder().id(id).email(nickName + "@example.test").firstName(firstName).lastName(lastName)
                .nickName(nickName).role(UserRole.TRAINER).verified(true).createdAt(NOW).updatedAt(NOW).build();
    }

    private static TrainingEntity training(long id, long trainerId, Instant start, int capacity, int booked) {
        return TrainingEntity.builder().id(id).trainerId(trainerId).title("Session").location("Hall")
                .startTime(start).endTime(start.plusSeconds(3600)).maxCapacity(capacity).bookedCount(booked)
                .status(TrainingStatus.OPEN).createdAt(NOW).updatedAt(NOW).build();
    }

    private static TrainerReviewEntity review(long id, long trainerId, long studentId) {
        return TrainerReviewEntity.builder().id(id).trainerId(trainerId)
                .student(UserEntity.builder().id(studentId).firstName("Student").lastName("One")
                        .nickName("student").email("student@example.test").passwordHash("hash")
                        .role(UserRole.STUDENT).verified(true).createdAt(NOW).updatedAt(NOW).build())
                .rating((short) 5).text("Great").createdAt(NOW).updatedAt(NOW).build();
    }

    private static TrainerReviewRepository.RatingSummary summary(BigDecimal average, long count) {
        return new TrainerReviewRepository.RatingSummary() {
            @Override public BigDecimal getAverageRating() { return average; }
            @Override public long getReviewCount() { return count; }
        };
    }
}
