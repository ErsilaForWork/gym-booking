package com.gymbooking.auth.model;

import lombok.Value;

import java.time.Instant;

@Value
public class User {
    long id;
    String email;
    String firstName;
    String lastName;
    String nickName;
    UserRole role;
    boolean verified;
    Instant createdAt;
    Instant updatedAt;
}
