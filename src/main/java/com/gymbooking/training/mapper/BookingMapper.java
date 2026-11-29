package com.gymbooking.training.mapper;

import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.training.model.Attendee;
import com.gymbooking.training.model.Booking;
import com.gymbooking.training.model.BookingEntity;
import com.gymbooking.training.model.TrainingLanguage;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class BookingMapper {
    private final TrainingMapper trainingMapper;

    public Booking toModel(BookingEntity booking, TrainingLanguage language) {
        return new Booking(booking.getId(), booking.getStudent().getId(), booking.getTraining().getId(),
                booking.getStatus(), booking.getAttendance(), booking.getCreatedAt(), booking.getUpdatedAt(),
                trainingMapper.toModel(booking.getTraining(), language), booking.getOriginalPrice(),
                booking.getDiscountPurchaseId(), booking.getDiscountPercent(), booking.getPaidAmount(),
                booking.getSubscriptionId(),booking.getSubscriptionId() == null
                        ? com.gymbooking.training.model.BookingPaymentMethod.WALLET
                        : com.gymbooking.training.model.BookingPaymentMethod.SUBSCRIPTION,
                booking.getPaidAmount());
    }

    public Attendee toAttendee(BookingEntity booking) {
        UserEntity student = booking.getStudent();
        return new Attendee(booking.getId(), student.getId(), student.getFirstName(), student.getLastName(),
                student.getNickName(), booking.getCreatedAt(), booking.getAttendance());
    }
}
