package com.gymbooking.training.mapper;

import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingLanguage;

public class TrainingMapper {
    public Training toModel(TrainingEntity training, TrainingLanguage language) {
        String title = switch (language) {
            case RU -> training.getTitle();
            case KK -> training.getTitleKk();
            case EN -> training.getTitleEn();
        };
        String description = switch (language) {
            case RU -> training.getDescription();
            case KK -> training.getDescriptionKk();
            case EN -> training.getDescriptionEn();
        };
        String location = switch (language) {
            case RU -> training.getLocation();
            case KK -> training.getLocationKk();
            case EN -> training.getLocationEn();
        };
        return new Training(training.getId(), training.getTrainerId(), title, description,
                location, training.getStartTime(), training.getEndTime(), training.getMaxCapacity(),
                training.getBookedCount(), training.getStatus(), training.getCreatedAt(), training.getUpdatedAt(),
                training.getPrice(), training.isRewardsEnabled());
    }
}
