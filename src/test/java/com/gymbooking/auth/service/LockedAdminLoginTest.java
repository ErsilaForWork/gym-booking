package com.gymbooking.auth.service;

import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.auth.exception.InvalidCredentialsException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class LockedAdminLoginTest {
    @Test
    void bootstrapMarkerIsNeverPassedToThePasswordEncoder() {
        UserRepository users = mock(UserRepository.class);
        var encoder = new BCryptPasswordEncoder();
        AuthService auth = new AuthService(users, mock(EmailVerificationRepository.class), new UserMapper(),
                encoder, mock(ApplicationEventPublisher.class),
                Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC));
        auth.initializeDummyHash();
        LoginRequest request = new LoginRequest();
        request.setEmail("legacy@example.test");
        request.setPassword("attempt-" + UUID.randomUUID());
        when(users.findByEmail("legacy@example.test")).thenReturn(Optional.of(
                UserEntity.builder().id(1L).email("legacy@example.test")
                        .passwordHash(UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH)
                        .role(UserRole.ADMIN).verified(true).build()));

        assertThrows(InvalidCredentialsException.class, () -> auth.login(request));
    }
}
