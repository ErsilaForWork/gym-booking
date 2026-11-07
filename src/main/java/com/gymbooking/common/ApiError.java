package com.gymbooking.common;

import com.gymbooking.common.exception.BusinessException;
import lombok.Value;

import java.util.Map;

@Value
public class ApiError {
    String code;
    String message;
    Map<String, String> fields;

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of());
    }

    public static ApiError from(BusinessException failure) {
        return new ApiError(failure.getCode(), failure.getMessage(), failure.getFields());
    }
}
