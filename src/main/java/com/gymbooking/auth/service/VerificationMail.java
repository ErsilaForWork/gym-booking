package com.gymbooking.auth.service;

import com.gymbooking.auth.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@Slf4j
@RequiredArgsConstructor
class VerificationMail {
    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final AuthProperties properties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void queue(VerificationEmailRequested request) {
        try {
            executor.execute(() -> send(request));
        } catch (RuntimeException failure) {
            log.warn("Failed to queue verification email [userId={}, exception={}]", request.getUserId(),
                    failure.getClass().getSimpleName());
        }
    }

    private void send(VerificationEmailRequested request) {
        try {
            String link = UriComponentsBuilder.fromUriString(properties.getPublicBaseUrl())
                    .pathSegment("api", "v1", "auth", "verify-email").queryParam("token", request.getToken()).toUriString();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.getMailFrom());
            message.setTo(request.getEmail());
            message.setSubject("Confirm your Gym Booking email");
            message.setText("Confirm your email within 24 hours:\n\n" + link);
            sender.send(message);
            log.info("Sent verification email [userId={}]", request.getUserId());
        } catch (RuntimeException failure) {
            log.warn("Failed to send verification email [userId={}, exception={}]", request.getUserId(),
                    failure.getClass().getSimpleName());
        }
    }
}
