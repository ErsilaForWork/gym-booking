package com.gymbooking.training.mapper;

import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.training.model.Attendee;
import com.gymbooking.training.model.Booking;
import com.gymbooking.training.model.BookingEntity;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class BookingMapper {
    private final TrainingMapper trainingMapper;

    public Booking toModel(BookingEntity booking) {
        return new Booking(booking.getId(), booking.getStudent().getId(), booking.getTraining().getId(),
                booking.getStatus(), booking.getAttendance(), booking.getCreatedAt(), booking.getUpdatedAt(),
                trainingMapper.toModel(booking.getTraining()));
    }

    public Attendee toAttendee(BookingEntity booking) {
        UserEntity student = booking.getStudent();
        return new Attendee(booking.getId(), student.getId(), student.getFirstName(), student.getLastName(),
                student.getNickName(), booking.getCreatedAt(), booking.getAttendance());
    }
}
