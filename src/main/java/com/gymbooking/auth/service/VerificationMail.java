package com.gymbooking.auth.service;

import com.gymbooking.auth.config.AuthProperties;
import com.gymbooking.auth.model.User;
import com.gymbooking.common.Audit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@Slf4j
@RequiredArgsConstructor
class VerificationMail {
    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final AuthProperties properties;

    void sendAfterCommit(User user, String token) {
        Audit.afterCommit(() -> {
            try {
                executor.execute(() -> send(user, token));
            } catch (RuntimeException failure) {
                log.warn("Verification email enqueue failed userId={} type={}", user.getId(), failure.getClass().getName());
            }
        });
    }

    private void send(User user, String token) {
        try {
            String link = UriComponentsBuilder.fromUriString(properties.getPublicBaseUrl())
                    .pathSegment("api", "v1", "auth", "verify-email").queryParam("token", token).toUriString();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.getMailFrom());
            message.setTo(user.getEmail());
            message.setSubject("Confirm your Gym Booking email");
            message.setText("Confirm your email within 24 hours:\n\n" + link);
            sender.send(message);
            log.info("Verification email sent userId={}", user.getId());
        } catch (RuntimeException failure) {
            log.warn("Verification email failed userId={} type={}", user.getId(), failure.getClass().getName());
        }
    }
}
