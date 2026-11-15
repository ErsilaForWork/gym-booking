package com.gymbooking.training.mapper;

import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingEntity;

public class TrainingMapper {
    public Training toModel(TrainingEntity training) {
        return new Training(training.getId(), training.getTrainerId(), training.getTitle(), training.getDescription(),
                training.getLocation(), training.getStartTime(), training.getEndTime(), training.getMaxCapacity(),
                training.getBookedCount(), training.getStatus(), training.getCreatedAt(), training.getUpdatedAt());
    }
}
