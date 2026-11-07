package com.gymbooking.training.mapper;

import com.gymbooking.training.model.Training;
import com.gymbooking.training.model.TrainingEntity;
import com.gymbooking.training.model.TrainingStatus;

import java.time.Instant;

public class TrainingMapper {
    public Training toModel(TrainingEntity training, Instant now) {
        TrainingStatus status = training.getStatus();
        if (status == TrainingStatus.OPEN && !training.getEndTime().isAfter(now)) {
            status = TrainingStatus.COMPLETED;
        }
        return new Training(training.getId(), training.getTrainerId(), training.getTitle(), training.getDescription(),
                training.getLocation(), training.getStartTime(), training.getEndTime(), training.getMaxCapacity(),
                training.getBookedCount(), status, training.getCreatedAt(), training.getUpdatedAt());
    }
}
