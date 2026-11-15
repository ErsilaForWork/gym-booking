package com.gymbooking.training.repository;

import com.gymbooking.training.model.TrainingFeedbackEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TrainingFeedbackRepository extends JpaRepository<TrainingFeedbackEntity, Long> {
    Optional<TrainingFeedbackEntity> findByTrainingIdAndStudentId(long trainingId, long studentId);

    @EntityGraph(attributePaths = "student")
    Page<TrainingFeedbackEntity> findByTrainingId(long trainingId, Pageable pageable);
}
