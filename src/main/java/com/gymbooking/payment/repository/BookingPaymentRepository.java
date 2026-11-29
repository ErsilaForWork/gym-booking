package com.gymbooking.payment.repository;

import com.gymbooking.payment.model.PaymentStatus;
import com.gymbooking.payment.model.BookingPaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BookingPaymentRepository extends JpaRepository<BookingPaymentEntity,Long> {
    Optional<BookingPaymentEntity> findByBookingId(long bookingId);
    List<BookingPaymentEntity> findByTrainingIdAndStatus(long trainingId,PaymentStatus status);
}
