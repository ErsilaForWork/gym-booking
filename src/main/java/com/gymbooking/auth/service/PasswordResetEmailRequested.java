package com.gymbooking.auth.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
final class PasswordResetEmailRequested {
    private final long userId;
    private final String email;
    private final String password;
}
