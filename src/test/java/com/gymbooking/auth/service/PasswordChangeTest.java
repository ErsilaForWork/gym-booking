package com.gymbooking.auth.service;

import com.gymbooking.auth.config.AuthProperties;
import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.exception.InvalidCredentialsException;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.exception.RequestValidationException;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.util.Optional;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordChangeTest {
    private static final String EMAIL = "member@example.test";
    private static final String ORIGINAL = "Y6#kM4!rP";
    private static final String CHOSEN = "R8!mK2$vN";
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final AuthService auth = new AuthService(users, mock(EmailVerificationRepository.class),
            new UserMapper(), passwords, events, Clock.systemUTC());

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void verifiedOwnerChangesPasswordWithoutMail(UserRole role) {
        account(role, true);
        auth.changePassword(7L, CHOSEN);
        assertEquals(7L, auth.login(login(CHOSEN)).getId());
        assertThrows(InvalidCredentialsException.class, () -> auth.login(login(ORIGINAL)));
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"qwerty", ORIGINAL})
    void rejectsWeakOrUnchangedPasswordAndKeepsOriginalHash(String candidate) {
        UserEntity user = account(UserRole.STUDENT, true);
        String hash = user.getPasswordHash();
        var failure = assertThrows(RequestValidationException.class, () -> auth.changePassword(7L, candidate));
        assertTrue(failure.getFields().containsKey("newPassword"));
        assertEquals(hash, user.getPasswordHash());
        assertEquals(7L, auth.login(login(ORIGINAL)).getId());
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"STUDENT", "TRAINER"})
    void eachRecoverySendsOneUsablePasswordAndReplacesThePreviousOne(UserRole role) throws Exception {
        UserEntity user = account(role, true);
        auth.forgotPassword("MEMBER@example.test");
        var first = ArgumentCaptor.forClass(PasswordResetEmailRequested.class);
        verify(events).publishEvent(first.capture());
        String firstPassword = deliveredPassword(first.getValue(), user);
        assertThrows(InvalidCredentialsException.class, () -> auth.login(login(ORIGINAL)));

        auth.forgotPassword(EMAIL);
        var both = ArgumentCaptor.forClass(PasswordResetEmailRequested.class);
        verify(events, times(2)).publishEvent(both.capture());
        deliveredPassword(both.getAllValues().get(1), user);
        assertThrows(InvalidCredentialsException.class, () -> auth.login(login(firstPassword)));
        auth.changePassword(7L, CHOSEN);
        assertEquals(7L, auth.login(login(CHOSEN)).getId());
        verifyNoMoreInteractions(events);
    }

    @Test
    void recoverySkipsUnknownEmailUnverifiedUsersAndAdmin() {
        auth.forgotPassword("unknown@example.test");
        for (UserRole role : UserRole.values()) {
            assertSkipped(role, false);
        }
        assertSkipped(UserRole.ADMIN, true);
        verifyNoInteractions(events);
    }

    private void assertSkipped(UserRole role, boolean verified) {
        UserEntity user = account(role, verified);
        String hash = user.getPasswordHash();
        auth.forgotPassword(EMAIL);
        assertEquals(hash, user.getPasswordHash());
    }

    private String deliveredPassword(PasswordResetEmailRequested event, UserEntity user) throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        AuthProperties properties = new AuthProperties();
        properties.setMailFrom("no-reply@example.test");
        new AuthMail(sender, Runnable::run, properties).queue(event);
        verify(sender).send(message);
        message.saveChanges();
        assertEquals(1, message.getAllRecipients().length);
        assertEquals(EMAIL, message.getAllRecipients()[0].toString());
        Multipart mixed = (Multipart) message.getContent();
        Multipart alternatives = (Multipart) mixed.getBodyPart(0).getContent();
        String plain = (String) alternatives.getBodyPart(0).getContent();
        String password = event.getPassword();
        assertTrue(plain.lines().anyMatch(password::equals));
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate(password));
        assertTrue(passwords.matches(password, user.getPasswordHash()));
        assertEquals(user.getId().longValue(), auth.login(login(password)).getId());
        return password;
    }

    private UserEntity account(UserRole role, boolean verified) {
        UserEntity user = UserEntity.builder().id(7L).email(EMAIL).role(role).verified(verified)
                .passwordHash(passwords.encode(ORIGINAL)).build();
        when(users.findLockedById(7L)).thenReturn(Optional.of(user));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.findLockedByEmail(EMAIL)).thenReturn(Optional.of(user));
        return user;
    }

    private LoginRequest login(String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(EMAIL);
        request.setPassword(password);
        return request;
    }
}
