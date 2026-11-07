package com.gymbooking.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public final class ApiFailure extends RuntimeException {
    private final HttpStatus status;
    private final ApiError error;

    @Override
    public String getMessage() {
        return error.getMessage();
    }
}
