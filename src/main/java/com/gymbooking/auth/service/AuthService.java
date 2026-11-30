package com.gymbooking.auth.service;

import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.dto.ProfileFields;
import com.gymbooking.auth.dto.RegistrationRequest;
import com.gymbooking.auth.dto.UpdateProfileRequest;
import com.gymbooking.auth.exception.EmailAlreadyRegisteredException;
import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.exception.InvalidCredentialsException;
import com.gymbooking.auth.exception.InvalidVerificationTokenException;
import com.gymbooking.auth.exception.NicknameAlreadyTakenException;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.EmailVerificationEntity;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.PageRequest;
import com.gymbooking.common.PageResponse;
import com.gymbooking.common.exception.RequestValidationException;
import com.gymbooking.common.exception.UnauthorizedException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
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
@Slf4j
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
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private String dummyHash;

    @PostConstruct
    void initializeDummyHash() {
        dummyHash = passwords.encode("unused-login-password");
    }

    @Transactional
    public User register(RegistrationRequest request) {
        ProfileFields profile = request.validatedProfile();
        PasswordPolicyValidator.validate(request.getPassword());
        Instant now = now();
        UserEntity account = UserEntity.builder()
                .email(normalizeEmail(request.getEmail()))
                .passwordHash(passwords.encode(request.getPassword()))
                .firstName(profile.firstName())
                .lastName(profile.lastName())
                .nickName(profile.nickName())
                .role(UserRole.valueOf(request.getRole().name()))
                .createdAt(now)
                .updatedAt(now)
                .build();
        try {
            users.saveAndFlush(account);
        } catch (DataIntegrityViolationException failure) {
            throw userConflict(failure);
        }
        User user = userMapper.toModel(account);
        issueVerification(user, null, now);
        log.info("Prepared user registration [userId={}, role={}]", user.getId(), user.getRole());
        return user;
    }

    @Transactional
    public User updateProfile(long userId, UpdateProfileRequest request) {
        ProfileFields profile = request.validatedProfile();
        UserEntity account = verifiedProfileForUpdate(userId);
        if (account.editProfile(profile.firstName(), profile.lastName(), profile.nickName(), now())) {
            try {
                users.flush();
            } catch (DataIntegrityViolationException failure) {
                throw userConflict(failure);
            }
        }
        return userMapper.toModel(account);
    }

    public User login(LoginRequest request) {
        validatePasswordBytes(request.getPassword());
        UserEntity account = users.findByEmail(normalizeEmail(request.getEmail())).orElse(null);
        boolean bootstrapLocked = account != null && account.isAdminBootstrapRequired();
        String hash = account == null || bootstrapLocked ? dummyHash : account.getPasswordHash();
        if (!passwords.matches(request.getPassword(), hash) || account == null || bootstrapLocked) {
            log.warn("Rejected sign-in because the credentials did not match");
            throw new InvalidCredentialsException();
        }
        if (!account.isVerified()) {
            log.debug("Rejected sign-in because the email was unverified [userId={}]", account.getId());
            throw new EmailNotVerifiedException();
        }
        return userMapper.toModel(account);
    }

    @Transactional
    public void changePassword(long userId, String newPassword) {
        UserEntity account = verifiedProfileForUpdate(userId);
        PasswordPolicyValidator.validate(newPassword, "newPassword");
        if (passwords.matches(newPassword, account.getPasswordHash())) {
            throw new RequestValidationException("newPassword", "must differ from the current password");
        }
        account.changePasswordHash(passwords.encode(newPassword), now());
    }

    @Transactional
    public void forgotPassword(String email) {
        UserEntity account = users.findLockedByEmail(normalizeEmail(email)).orElse(null);
        if (account == null || !account.isVerified()
                || (account.getRole() != UserRole.STUDENT && account.getRole() != UserRole.TRAINER)) {
            return;
        }
        String password;
        do {
            byte[] bytes = new byte[24];
            random.nextBytes(bytes);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } while (PasswordPolicyValidator.violationReason(password) != null
                || passwords.matches(password, account.getPasswordHash()));
        account.changePasswordHash(passwords.encode(password), now());
        events.publishEvent(new PasswordResetEmailRequested(account.getId(), account.getEmail(), password));
    }

    private UserEntity verifiedProfileForUpdate(long userId) {
        UserEntity account = users.findLockedById(userId)
                .orElseThrow(() -> new UnauthorizedException("AUTHENTICATION_REQUIRED",
                        "A valid jwt_token cookie is required. Sign in and retry."));
        if (!account.isVerified()) {
            throw new EmailNotVerifiedException();
        }
        return account;
    }

    @Transactional
    public void verify(String token) {
        if (token == null || !VERIFICATION_TOKEN.matcher(token).matches()) {
            throw rejectedVerification("MISSING_OR_MALFORMED_TOKEN");
        }
        String hash = digest(token);
        long userId = verifications.findUserIdByToken(hash)
                .orElseThrow(() -> rejectedVerification("TOKEN_NOT_FOUND"));
        UserEntity user = users.findLockedById(userId)
                .orElseThrow(() -> rejectedVerification("USER_NOT_FOUND"));
        Instant now = now();
        EmailVerificationEntity verification = verifications.findByUserId(userId)
                .filter(value -> value.getToken().equals(hash))
                .orElseThrow(() -> rejectedVerification("TOKEN_CONSUMED_OR_REPLACED"));
        if (!verification.getExpiresAt().isAfter(now)) {
            log.debug("Rejected expired verification link [userId={}]", userId);
            throw new InvalidVerificationTokenException();
        }
        verifications.delete(verification);
        user.verify(now);
        log.info("Marked email address as verified [userId={}]", userId);
    }

    @Transactional
    public void resend(String email) {
        UserEntity user = users.findLockedByEmail(normalizeEmail(email)).orElse(null);
        if (user == null) {
            log.debug("Skipped verification resend because no account matched");
            return;
        }
        if (user.isVerified()) {
            log.debug("Skipped verification resend because the email was already verified [userId={}]", user.getId());
            return;
        }
        Instant now = now();
        EmailVerificationEntity verification = verifications.findByUserId(user.getId()).orElse(null);
        if (verification != null && verification.getCreatedAt().plus(RESEND_COOLDOWN).isAfter(now)) {
            log.debug("Skipped verification resend during cooldown [userId={}]", user.getId());
            return;
        }
        issueVerification(userMapper.toModel(user), verification, now);
        log.info("Prepared replacement verification link [userId={}]", user.getId());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<User> listUsers(PageRequest page) {
        return page.read(Sort.by("id"), pageable -> users.findAll(pageable).map(userMapper::toModel));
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
        events.publishEvent(new VerificationEmailRequested(user.getId(), user.getEmail(), token));
    }

    private static InvalidVerificationTokenException rejectedVerification(String reason) {
        log.debug("Rejected email verification [reason={}]", reason);
        return new InvalidVerificationTokenException();
    }

    private static RuntimeException userConflict(DataIntegrityViolationException failure) {
        for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                String constraint = violation.getConstraintName();
                if ("users_email_key".equals(constraint)) {
                    return new EmailAlreadyRegisteredException();
                }
                if ("uq_users_nick_name".equals(constraint)) {
                    return new NicknameAlreadyTakenException();
                }
            }
        }
        return failure;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void validatePasswordBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.debug("Rejected password because it exceeded the byte limit");
            throw new RequestValidationException("password", "must contain at most 72 UTF-8 bytes");
        }
    }

    private static String normalizeEmail(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        if (normalized.length() > 255) {
            log.debug("Rejected email because it exceeded the length limit after normalization");
            throw new RequestValidationException("email", "must contain at most 255 characters");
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
