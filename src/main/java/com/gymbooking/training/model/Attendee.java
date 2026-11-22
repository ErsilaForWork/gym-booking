package com.gymbooking.training.model;

import lombok.Value;

import java.time.Instant;

@Value
public class Attendee {
    long bookingId;
    long studentId;
    String firstName;
    String lastName;
    String nickName;
    Instant bookedAt;
    AttendanceStatus attendance;
}
