package com.gymbooking.auth.model;

public enum UserRole {
    ADMIN, TRAINER, STUDENT;

    public String authority() {
        return "ROLE_" + name();
    }
}
