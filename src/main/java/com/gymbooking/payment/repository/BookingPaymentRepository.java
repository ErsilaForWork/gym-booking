package com.gymbooking.payment.repository;

import com.gymbooking.payment.model.PaymentStatus;
import com.gymbooking.payment.model.BookingPaymentEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BookingPaymentRepository extends JpaRepository<BookingPaymentEntity,Long> {
    Optional<BookingPaymentEntity> findByBookingId(long bookingId);
    @Query("select p.studentId from BookingPaymentEntity p where p.bookingId = :bookingId "
            + "and p.status = com.gymbooking.payment.model.PaymentStatus.HELD")
    Optional<Long> findHeldStudentIdByBookingId(@Param("bookingId") long bookingId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BookingPaymentEntity p where p.bookingId = :bookingId and p.status = com.gymbooking.payment.model.PaymentStatus.HELD")
    Optional<BookingPaymentEntity> findLockedHeldByBookingId(@Param("bookingId") long bookingId);
    List<BookingPaymentEntity> findByTrainingIdAndStatus(long trainingId,PaymentStatus status);
    @Query("select p.studentId from BookingPaymentEntity p where p.trainingId = :trainingId and p.status = :status")
    List<Long> findStudentIdsByTrainingIdAndStatus(@Param("trainingId") long trainingId,
                                                   @Param("status") PaymentStatus status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BookingPaymentEntity p where p.trainingId = :trainingId and p.status = :status")
    List<BookingPaymentEntity> findLockedByTrainingIdAndStatus(@Param("trainingId") long trainingId,
                                                               @Param("status") PaymentStatus status);
}
