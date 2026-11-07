package com.gymbooking.auth;

import com.gymbooking.common.Audit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
class VerificationMail {
    private static final Logger log = LoggerFactory.getLogger(VerificationMail.class);
    private final JavaMailSender sender;
    private final TaskExecutor executor;
    private final String publicBaseUrl;
    private final String from;

    VerificationMail(JavaMailSender sender, TaskExecutor executor,
                     @Value("${app.public-base-url}") String publicBaseUrl, @Value("${app.mail-from}") String from) {
        this.sender = sender;
        this.executor = executor;
        this.publicBaseUrl = publicBaseUrl;
        this.from = from;
    }

    void sendAfterCommit(User user, String token) {
        Audit.afterCommit(() -> {
            try {
                executor.execute(() -> send(user, token));
            } catch (RuntimeException failure) {
                log.warn("Verification email enqueue failed userId={} type={}", user.id(), failure.getClass().getName());
            }
        });
    }

    private void send(User user, String token) {
        try {
            String link = UriComponentsBuilder.fromUriString(publicBaseUrl)
                    .pathSegment("api", "v1", "auth", "verify-email").queryParam("token", token).toUriString();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(user.email());
            message.setSubject("Confirm your Gym Booking email");
            message.setText("Confirm your email within 24 hours:\n\n" + link);
            sender.send(message);
            log.info("Verification email sent userId={}", user.id());
        } catch (RuntimeException failure) {
            log.warn("Verification email failed userId={} type={}", user.id(), failure.getClass().getName());
        }
    }
}
