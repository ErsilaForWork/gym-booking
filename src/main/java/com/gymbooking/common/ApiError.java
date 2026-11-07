package com.gymbooking.common;

import java.util.Map;

import lombok.Value;

@Value
public class ApiError {
    String code;
    String message;
    Map<String, String> fields;
}
