package com.gymbooking.auth.config;

import com.gymbooking.auth.dto.EmailRequest;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.auth.service.PasswordPolicyValidator;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapService implements ApplicationRunner {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final AuthProperties properties;
    private final Validator validator;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        initializeIfRequired();
    }

    @Transactional
    public void initializeIfRequired() {
        UserEntity admin = users.findFirstByRoleAndPasswordHash(
                UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH).orElse(null);
        if (admin == null) {
            return;
        }

        String email = properties.getInitialAdminEmail();
        String password = properties.getInitialAdminPassword();
        boolean hasEmail = email != null && !email.isBlank();
        boolean hasPassword = password != null && !password.isBlank();
        if (!hasEmail && !hasPassword) {
            log.warn("Initial administrator is locked; configure APP_INITIAL_ADMIN_EMAIL and APP_INITIAL_ADMIN_PASSWORD.");
            return;
        }
        if (!hasEmail || !hasPassword) {
            throw new IllegalStateException(
                    "Set both APP_INITIAL_ADMIN_EMAIL and APP_INITIAL_ADMIN_PASSWORD to initialize the administrator.");
        }

        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        EmailRequest emailRequest = new EmailRequest();
        emailRequest.setEmail(normalizedEmail);
        if (!validator.validate(emailRequest).isEmpty()) {
            throw new IllegalStateException("APP_INITIAL_ADMIN_EMAIL must be a valid email address.");
        }
        try {
            PasswordPolicyValidator.validate(password);
        } catch (RequestValidationException invalidPassword) {
            throw new IllegalStateException("APP_INITIAL_ADMIN_PASSWORD does not meet the password policy.",
                    invalidPassword);
        }

        users.findByEmail(normalizedEmail)
                .filter(existing -> !existing.getId().equals(admin.getId()))
                .ifPresent(existing -> {
                    throw new IllegalStateException("APP_INITIAL_ADMIN_EMAIL is already assigned to another user.");
                });

        admin.initializeAdminCredentials(normalizedEmail, passwords.encode(password),
                clock.instant().truncatedTo(ChronoUnit.MICROS));
        users.saveAndFlush(admin);
        log.info("Initialized the first administrator from environment configuration.");
    }
}
