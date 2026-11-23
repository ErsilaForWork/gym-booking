package com.gymbooking.auth.controller;

import com.gymbooking.auth.dto.ChangePasswordRequest;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class PasswordEndpointsTest {
    private final UserRepository users = mock(UserRepository.class);
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);
    private final AuthService auth = new AuthService(users, mock(EmailVerificationRepository.class), new UserMapper(),
            passwords, mock(ApplicationEventPublisher.class), Clock.systemUTC());

    @Test
    void profileUsesPrincipalAndReturnsEmpty204WithoutReplacingCookie() {
        var account = UserEntity.builder().id(17L).role(UserRole.TRAINER).verified(true)
                .passwordHash(passwords.encode("Y6#kM4!rP")).build();
        when(users.findLockedById(17L)).thenReturn(Optional.of(account));
        var principal = new UserMapper().toModel(account);
        var request = new ChangePasswordRequest();
        request.setNewPassword("R8!mK2$vN");
        var response = new AuthController(auth, null).changePassword(principal, request);
        assertTrue(passwords.matches(request.getNewPassword(), account.getPasswordHash()));
        assertEquals(204, response.getStatusCode().value());
        assertNull(response.getBody());
        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
    }

    @Test
    void recoveryReturnsSameMessageForAllAccountTypesAnd400ForInvalidEmail() throws Exception {
        var json = JsonMapper.builder().build();
        var mvc = MockMvcBuilders.standaloneSetup(new AuthController(auth, null))
                .setControllerAdvice(new GlobalExceptionHandler(json)).build();
        var endpoint = "/api/v1/auth/forgot-password";
        var email = "member@example.test";
        String expected = "{\"message\":\"If password recovery is available for this email, we will send a message.\"}";
        for (var role : UserRole.values()) {
            for (boolean verified : new boolean[] {true, false}) {
                var user = UserEntity.builder().id(1L).email(email).role(role).verified(verified)
                        .passwordHash(passwords.encode("Y6#kM4!rP")).build();
                when(users.findLockedByEmail(email)).thenReturn(Optional.of(user));
                var response = mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"member@example.test\"}")).andReturn().getResponse();
                assertEquals(202, response.getStatus());
                assertEquals(expected, response.getContentAsString());
            }
        }
        var unknown = mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"unknown@example.test\"}")).andReturn().getResponse();
        assertEquals(202, unknown.getStatus());
        assertEquals(expected, unknown.getContentAsString());
        var invalid = mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"bad\"}")).andReturn().getResponse();
        assertEquals(400, invalid.getStatus());
        assertEquals("VALIDATION_FAILED", json.readTree(invalid.getContentAsString()).get("code").asString());
        verify(users, never()).findLockedByEmail("bad");
    }
}
