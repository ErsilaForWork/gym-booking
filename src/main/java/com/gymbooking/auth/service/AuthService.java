package com.gymbooking.auth.service;

import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.dto.RegistrationRequest;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.EmailVerificationEntity;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.Api;
import com.gymbooking.common.ApiFailure;
import com.gymbooking.common.Audit;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final Duration VERIFICATION_TTL = Duration.ofDays(1);
    private static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);
    private static final Pattern VERIFICATION_TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final EmailVerificationRepository verifications;
    private final UserMapper userMapper;
    private final PasswordEncoder passwords;
    private final VerificationMail mail;
    private final Clock clock;
    private String dummyHash;

    @PostConstruct
    void initializeDummyHash() {
        dummyHash = passwords.encode("unused-login-password");
    }

    @Transactional
    public User register(RegistrationRequest request) {
        validatePasswordBytes(request.getPassword());
        if (request.getRole() == UserRole.ADMIN) {
            throw Api.validation("role", "must be TRAINER or STUDENT");
        }

        Instant now = now();
        UserEntity account = UserEntity.builder()
                .email(normalizeEmail(request.getEmail()))
                .passwordHash(passwords.encode(request.getPassword()))
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .nickName(request.getNickName())
                .role(request.getRole())
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            users.saveAndFlush(account);
        } catch (DataIntegrityViolationException failure) {
            if (failure.getCause() instanceof ConstraintViolationException violation
                    && "users_email_key".equals(violation.getConstraintName())) {
                throw Api.conflict("EMAIL_ALREADY_REGISTERED", "This email is already registered.");
            }
            throw failure;
        }
        User user = userMapper.toModel(account);
        issueVerification(user, null, now);
        Audit.changed("user_registered", user.getId(), user.getId());
        return user;
    }

    public User login(LoginRequest request) {
        validatePasswordBytes(request.getPassword());
        UserEntity account = users.findByEmail(normalizeEmail(request.getEmail())).orElse(null);
        String hash = account == null ? dummyHash : account.getPasswordHash();
        if (!passwords.matches(request.getPassword(), hash) || account == null) {
            throw Api.failure(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect.");
        }
        if (!account.isVerified()) {
            throw emailNotVerified();
        }
        return userMapper.toModel(account);
    }

    @Transactional
    public void verify(String token) {
        if (token == null || !VERIFICATION_TOKEN.matcher(token).matches()) {
            throw invalidVerification();
        }
        String hash = digest(token);
        long userId = verifications.findUserIdByToken(hash).orElseThrow(AuthService::invalidVerification);
        UserEntity user = users.findLockedById(userId).orElseThrow(AuthService::invalidVerification);
        Instant now = now();
        EmailVerificationEntity verification = verifications.findByUserId(userId)
                .filter(value -> value.getToken().equals(hash) && value.getExpiresAt().isAfter(now))
                .orElseThrow(AuthService::invalidVerification);
        verifications.delete(verification);
        user.verify(now);
        Audit.changed("email_verified", userId, userId);
    }

    @Transactional
    public void resend(String email) {
        UserEntity user = users.findLockedByEmail(normalizeEmail(email)).orElse(null);
        if (user == null || user.isVerified()) {
            return;
        }
        Instant now = now();
        EmailVerificationEntity verification = verifications.findByUserId(user.getId()).orElse(null);
        if (verification != null && verification.getCreatedAt().plus(RESEND_COOLDOWN).isAfter(now)) {
            return;
        }
        issueVerification(userMapper.toModel(user), verification, now);
        Audit.changed("verification_reissued", user.getId(), user.getId());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<User> listUsers(PageRequest page) {
        return page.read(Sort.by("id"), pageable -> users.findAll(pageable).map(userMapper::toModel));
    }

    public static ApiFailure emailNotVerified() {
        return Api.failure(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "Confirm your email before continuing.");
    }

    private void issueVerification(User user, EmailVerificationEntity verification, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = digest(token);
        Instant expiresAt = now.plus(VERIFICATION_TTL);
        if (verification == null) {
            verifications.save(EmailVerificationEntity.builder()
                    .userId(user.getId()).token(hash).createdAt(now).expiresAt(expiresAt).build());
        } else {
            verification.replace(hash, now, expiresAt);
        }
        mail.sendAfterCommit(user, token);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static ApiFailure invalidVerification() {
        return Api.failure(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_TOKEN",
                "This verification link is invalid or expired. Request a new link.");
    }

    private static void validatePasswordBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw Api.validation("password", "must contain at most 72 UTF-8 bytes");
        }
    }

    private static String normalizeEmail(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        if (normalized.length() > 255) {
            throw Api.validation("email", "must contain at most 255 characters");
        }
        return normalized;
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
