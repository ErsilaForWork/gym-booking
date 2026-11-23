package com.gymbooking.training.dto;

import java.util.Map;

public record LocalizedText(String ru, String kk, String en) {
    public LocalizedText stripped() {
        return new LocalizedText(strip(ru), strip(kk), strip(en));
    }

    void validate(String field, int max, Map<String, String> errors) {
        validateVersion(field + ".ru", ru, max, errors);
        validateVersion(field + ".kk", kk, max, errors);
        validateVersion(field + ".en", en, max, errors);
    }

    private static void validateVersion(String field, String value, int max, Map<String, String> errors) {
        if (value == null || value.isBlank()) errors.put(field, "must not be blank");
        else if (value.length() > max) errors.put(field, "size must be at most " + max);
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
