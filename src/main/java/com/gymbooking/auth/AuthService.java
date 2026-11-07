package com.gymbooking.auth;

import com.gymbooking.common.Api;
import com.gymbooking.common.Audit;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
class AuthService {
    private static final Duration VERIFICATION_TTL = Duration.ofDays(1);
    private static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);
    private static final Pattern VERIFICATION_TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final VerificationMail mail;
    private final Clock clock;
    private final String dummyHash;

    AuthService(UserRepository users, PasswordEncoder passwords, VerificationMail mail, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.mail = mail;
        this.clock = clock;
        this.dummyHash = passwords.encode("unused-login-password");
    }

    @Transactional
    public User register(AuthController.Registration request) {
        validatePasswordBytes(request.password());
        if (request.role() == User.Role.ADMIN) {
            throw Api.validation("role", "must be TRAINER or STUDENT");
        }

        User user = users.insert(normalizeEmail(request.email()), passwords.encode(request.password()), request)
                .orElseThrow(() -> Api.conflict("EMAIL_ALREADY_REGISTERED", "This email is already registered."));
        issueVerification(user, clock.instant());
        Audit.changed("user_registered", user.id(), user.id());
        return user;
    }

    User login(AuthController.Login request) {
        validatePasswordBytes(request.password());
        UserRepository.Credentials account = users.credentials(normalizeEmail(request.email())).orElse(null);
        String hash = account == null ? dummyHash : account.hash();
        if (!passwords.matches(request.password(), hash) || account == null) {
            throw new Api.Failure(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect.");
        }
        if (!account.user().verified()) {
            throw emailNotVerified();
        }
        return account.user();
    }

    @Transactional
    public void verify(String token) {
        if (token == null || !VERIFICATION_TOKEN.matcher(token).matches()) {
            throw invalidVerification();
        }
        String hash = digest(token);
        long userId = users.verificationUser(hash).orElseThrow(AuthService::invalidVerification);
        users.lockById(userId);
        Instant now = clock.instant();
        if (!users.consumeVerification(userId, hash, now)) {
            throw invalidVerification();
        }
        users.markVerified(userId, now);
        Audit.changed("email_verified", userId, userId);
    }

    @Transactional
    public void resend(String email) {
        User user = users.lockByEmail(normalizeEmail(email)).orElse(null);
        if (user == null || user.verified()) {
            return;
        }
        Instant now = clock.instant();
        boolean coolingDown = users.verificationCreatedAt(user.id())
                .filter(created -> created.plus(RESEND_COOLDOWN).isAfter(now)).isPresent();
        if (!coolingDown) {
            issueVerification(user, now);
            Audit.changed("verification_reissued", user.id(), user.id());
        }
    }

    static Api.Failure emailNotVerified() {
        return new Api.Failure(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "Confirm your email before continuing.");
    }

    private void issueVerification(User user, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        users.replaceVerification(user.id(), digest(token), now, now.plus(VERIFICATION_TTL));
        mail.sendAfterCommit(user, token);
    }

    private static Api.Failure invalidVerification() {
        return new Api.Failure(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_TOKEN",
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
