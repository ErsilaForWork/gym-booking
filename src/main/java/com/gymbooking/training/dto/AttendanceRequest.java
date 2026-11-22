package com.gymbooking.training.dto;

import com.gymbooking.training.model.AttendanceStatus;
import jakarta.validation.constraints.NotNull;

public record AttendanceRequest(@NotNull AttendanceStatus attendance) {
}
