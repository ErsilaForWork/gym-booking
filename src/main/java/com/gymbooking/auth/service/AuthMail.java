package com.gymbooking.auth.service;

import com.gymbooking.auth.config.AuthProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@Slf4j
@RequiredArgsConstructor
class AuthMail {
    private static final ClassPathResource EMAIL_TEMPLATE = new ClassPathResource("auth/verification-email.html");
    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final AuthProperties properties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queue(VerificationEmailRequested request) {
        enqueue("verification", request.getUserId(), message -> prepareVerification(message, request));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queue(PasswordResetEmailRequested request) {
        enqueue("password reset", request.getUserId(), message -> {
            String text = "Your Gym Booking password has been changed. Your new password is:\n\n"
                    + request.getPassword() + "\n";
            String html = "<p>Your Gym Booking password has been changed. Your new password is:</p><p><code>"
                    + HtmlUtils.htmlEscape(request.getPassword()) + "</code></p>";
            prepare(message, request.getEmail(), "Your Gym Booking password has been changed", text, html);
        });
    }

    private void enqueue(String kind, long userId, MimeMessagePreparator preparator) {
        try {
            executor.execute(() -> send(kind, userId, preparator));
        } catch (RuntimeException failure) {
            log.error("Failed to queue {} email [userId={}, exception={}]. Check the mail task executor.",
                    kind, userId, failure.getClass().getSimpleName());
        }
    }

    private void send(String kind, long userId, MimeMessagePreparator preparator) {
        MimeMessage message;
        try {
            message = sender.createMimeMessage();
            preparator.prepare(message);
        } catch (Exception failure) {
            log.error("Failed to prepare {} email [userId={}, phase=PREPARE, exception={}]. Check the mail content and addresses.",
                    kind, userId, failure.getClass().getSimpleName());
            return;
        }
        try {
            sender.send(message);
            log.info("SMTP server accepted {} email [userId={}]", kind, userId);
        } catch (RuntimeException failure) {
            log.error("Failed to send {} email [userId={}, exception={}]. {}", kind, userId,
                    failure.getClass().getSimpleName(), SmtpFailureDetails.describe(failure));
        }
    }

    private void prepareVerification(MimeMessage message, VerificationEmailRequested request) throws IOException, MessagingException {
        String link = UriComponentsBuilder.fromUriString(properties.getPublicBaseUrl())
                .pathSegment("api", "v1", "auth", "verify-email").queryParam("token", request.getToken()).toUriString();
        String plainText = """
                Welcome to Gym Booking!

                Confirm your email to finish creating your account:
                %s

                This link expires in 24 hours. If you did not sign up, you can ignore this email.
                """.formatted(link);
        String html = EMAIL_TEMPLATE.getContentAsString(StandardCharsets.UTF_8)
                .replace("{{verificationLink}}", HtmlUtils.htmlEscape(link));

        prepare(message, request.getEmail(), "Finish your Gym Booking registration", plainText, html);
    }

    private void prepare(MimeMessage message, String email, String subject, String plainText, String html)
            throws MessagingException {
        MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED,
                StandardCharsets.UTF_8.name());
        helper.setFrom(properties.getMailFrom());
        helper.setTo(email);
        helper.setSubject(subject);
        helper.setText(plainText, html);
    }
}
