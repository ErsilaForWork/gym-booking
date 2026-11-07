package com.gymbooking.auth.service;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
final class VerificationEmailRequested {
    private final long userId;
    private final String email;
    private final String token;
}
