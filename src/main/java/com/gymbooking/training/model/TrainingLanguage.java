package com.gymbooking.training.model;

import com.gymbooking.common.exception.RequestValidationException;

public enum TrainingLanguage {
    RU, KK, EN;

    public static TrainingLanguage parse(String lang) {
        if (lang == null) return RU;
        return switch (lang) {
            case "ru" -> RU;
            case "kk" -> KK;
            case "en" -> EN;
            default -> throw new RequestValidationException("lang", "must be one of ru, kk, en");
        };
    }
}
