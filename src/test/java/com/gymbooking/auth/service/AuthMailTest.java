package com.gymbooking.auth.service;

import com.gymbooking.auth.config.AuthProperties;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthMailTest {
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private final AuthProperties properties = new AuthProperties();

    private AuthMail mail() {
        properties.setMailFrom("no-reply@example.test");
        properties.setPublicBaseUrl("http://localhost:8080");
        when(sender.createMimeMessage()).thenReturn(message);
        return new AuthMail(sender, Runnable::run, properties);
    }

    @Test
    void resetListenerRunsOnlyAfterCommitAndHandlesSmtpFailure() throws Exception {
        var listener = AuthMail.class.getDeclaredMethod("queue", PasswordResetEmailRequested.class)
                .getAnnotation(TransactionalEventListener.class);
        assertEquals(TransactionPhase.AFTER_COMMIT, listener.phase());
        assertFalse(listener.fallbackExecution());
        doThrow(new MailSendException("SMTP unavailable")).when(sender).send(message);
        var mail = mail();
        assertDoesNotThrow(() -> mail.queue(new PasswordResetEmailRequested(7L, "student@example.test", "R8!mK2$vN")));
        verify(sender).send(message);
    }

    @Test
    void verificationStillSendsOneMessageWithLinkInBothAlternatives() throws Exception {
        mail().queue(new VerificationEmailRequested(7L, "student@example.test", "verification-token"));
        verify(sender).send(message);
        message.saveChanges();
        assertEquals("student@example.test", message.getAllRecipients()[0].toString());
        String url = "http://localhost:8080/api/v1/auth/verify-email?token=verification-token";
        Multipart mixed = (Multipart) message.getContent();
        Multipart alternatives = (Multipart) mixed.getBodyPart(0).getContent();
        assertEquals(2, alternatives.getCount());
        for (int i = 0; i < 2; i++) {
            assertTrue(((String) alternatives.getBodyPart(i).getContent()).contains(url));
        }
    }
}
