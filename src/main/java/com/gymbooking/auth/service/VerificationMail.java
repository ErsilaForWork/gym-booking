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
class VerificationMail {
    private static final ClassPathResource EMAIL_TEMPLATE = new ClassPathResource("auth/verification-email.html");
    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final AuthProperties properties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queue(VerificationEmailRequested request) {
        try {
            executor.execute(() -> send(request));
        } catch (RuntimeException failure) {
            log.error("Failed to queue verification email [userId={}, exception={}]. Check the mail task executor.",
                    request.getUserId(),
                    failure.getClass().getSimpleName());
        }
    }

    private void send(VerificationEmailRequested request) {
        MimeMessage message;
        try {
            message = prepare(request);
        } catch (IOException | MessagingException | IllegalArgumentException failure) {
            log.error("Failed to prepare verification email [userId={}, phase=PREPARE, exception={}]. Check the mail template, addresses and APP_PUBLIC_BASE_URL.",
                    request.getUserId(), failure.getClass().getSimpleName());
            return;
        }
        try {
            sender.send(message);
            log.info("SMTP server accepted verification email [userId={}]", request.getUserId());
        } catch (RuntimeException failure) {
            log.error("Failed to send verification email [userId={}, exception={}]. {}", request.getUserId(),
                    failure.getClass().getSimpleName(), SmtpFailureDetails.describe(failure));
        }
    }

    private MimeMessage prepare(VerificationEmailRequested request) throws IOException, MessagingException {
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

        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED,
                StandardCharsets.UTF_8.name());
        helper.setFrom(properties.getMailFrom());
        helper.setTo(request.getEmail());
        helper.setSubject("Finish your Gym Booking registration");
        helper.setText(plainText, html);
        return message;
    }
}
