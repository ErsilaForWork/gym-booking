package com.gymbooking.auth;

import java.time.Instant;

public record User(long id, String email, String firstName, String lastName, String nickName,
                   Role role, boolean verified, Instant createdAt, Instant updatedAt) {
    public enum Role {
        ADMIN, TRAINER, STUDENT;

        String authority() {
            return "ROLE_" + name();
        }
    }
}
