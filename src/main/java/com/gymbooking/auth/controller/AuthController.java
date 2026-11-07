package com.gymbooking.auth.controller;

import com.gymbooking.auth.config.JwtCookie;
import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.dto.RegistrationRequest;
import com.gymbooking.auth.dto.ResendVerificationRequest;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.ApiMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
class AuthController {
    private final AuthService auth;
    private final JwtCookie jwt;

    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<User> register(@Valid @RequestBody RegistrationRequest request) {
        return signedIn(HttpStatus.CREATED, auth.register(request));
    }

    @GetMapping("/verify-email")
    ApiMessage verify(@RequestParam(required = false) String token) {
        auth.verify(token);
        return new ApiMessage("Email verified.");
    }

    @RequestMapping(path = "/verify-email", method = RequestMethod.HEAD)
    ResponseEntity<Void> verificationHead() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .header(HttpHeaders.ALLOW, "GET").build();
    }

    @PostMapping(path = "/resend-verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ApiMessage> resend(@Valid @RequestBody ResendVerificationRequest request) {
        auth.resend(request.getEmail());
        return ResponseEntity.accepted().body(new ApiMessage(
                "If the email needs verification, a link will be sent when available."));
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<User> login(@Valid @RequestBody LoginRequest request) {
        User user = auth.login(request);
        ResponseEntity<User> response = signedIn(HttpStatus.OK, user);
        log.info("Signed in user [userId={}, role={}]", user.getId(), user.getRole());
        return response;
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal User user) {
        log.info("Signed out user [userId={}]", user.getId());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, jwt.clear().toString()).build();
    }

    @GetMapping("/me")
    User me(@AuthenticationPrincipal User user) {
        return user;
    }

    private ResponseEntity<User> signedIn(HttpStatus status, User user) {
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, jwt.issue(user.getId()).toString()).body(user);
    }
}
