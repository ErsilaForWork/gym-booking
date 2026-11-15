package com.gymbooking.training.mapper;

import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.training.model.FeedbackAuthor;
import com.gymbooking.training.model.TrainerReview;
import com.gymbooking.training.model.TrainerReviewEntity;
import com.gymbooking.training.model.TrainingFeedback;
import com.gymbooking.training.model.TrainingFeedbackEntity;

public class FeedbackMapper {
    public TrainingFeedback toFeedback(TrainingFeedbackEntity feedback) {
        return new TrainingFeedback(feedback.getId(), feedback.getTrainingId(), feedback.getRating(),
                feedback.getPositiveText(), feedback.getImprovementText(), feedback.getCreatedAt(),
                feedback.getUpdatedAt(), author(feedback.getStudent()));
    }

    public TrainerReview toReview(TrainerReviewEntity review) {
        return new TrainerReview(review.getId(), review.getTrainerId(), review.getRating(), review.getText(),
                review.getCreatedAt(), review.getUpdatedAt(), author(review.getStudent()));
    }

    private static FeedbackAuthor author(UserEntity student) {
        return new FeedbackAuthor(student.getId(), student.getFirstName(), student.getLastName(), student.getNickName());
    }
}
