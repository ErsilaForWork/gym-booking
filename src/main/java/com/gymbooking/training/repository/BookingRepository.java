package com.gymbooking.training.repository;

import com.gymbooking.training.model.BookingEntity;
import com.gymbooking.training.model.BookingStatus;
import com.gymbooking.training.model.AttendanceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.List;

public interface BookingRepository extends JpaRepository<BookingEntity, Long> {
    boolean existsByTrainingIdAndStudentIdAndStatus(long trainingId, long studentId, BookingStatus status);

    List<BookingEntity> findByTrainingIdAndStatus(long trainingId, BookingStatus status);

    Optional<BookingEntity> findByTrainingIdAndStudentIdAndStatus(long trainingId, long studentId, BookingStatus status);

    List<BookingEntity> findByTrainingIdAndStatusAndAttendance(long trainingId, BookingStatus status,
                                                            AttendanceStatus attendance);

    @Query("select b.training.id as trainingId, b.student.id as studentId from BookingEntity b where b.id = :id")
    Optional<BookingReference> findReferenceById(@Param("id") long id);

    @EntityGraph(attributePaths = "training")
    Page<BookingEntity> findByStudentId(long studentId, Pageable pageable);

    @EntityGraph(attributePaths = "student")
    Page<BookingEntity> findByTrainingIdAndStatus(long trainingId, BookingStatus status, Pageable pageable);

    @Modifying
    @Query("""
            update BookingEntity b set b.status = CANCELLED, b.updatedAt = :now
            where b.training.id = :trainingId and b.status = CONFIRMED
            """)
    int cancelForTraining(@Param("trainingId") long trainingId, @Param("now") Instant now);
}
