package com.gymbooking.auth.controller;

import com.gymbooking.auth.config.JwtCookie;
import com.gymbooking.auth.dto.ChangePasswordRequest;
import com.gymbooking.auth.dto.EmailRequest;
import com.gymbooking.auth.dto.LoginRequest;
import com.gymbooking.auth.dto.RegistrationRequest;
import com.gymbooking.auth.dto.UpdateProfileRequest;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.ApiMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
    private static final Resource VERIFICATION_SUCCESS_PAGE = new ClassPathResource("auth/verification-success.html");
    private final AuthService auth;
    private final JwtCookie jwt;

    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<User> register(@Valid @RequestBody RegistrationRequest request) {
        return signedIn(HttpStatus.CREATED, auth.register(request));
    }

    @GetMapping(path = "/verify-email", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ApiMessage> verify(@RequestParam(required = false) String token) {
        auth.verify(token);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).varyBy(HttpHeaders.ACCEPT)
                .body(new ApiMessage("Your profile was successfully verified. You can return to Gym Booking."));
    }

    @GetMapping(path = "/verify-email", produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<Resource> verifyInBrowser(@RequestParam(required = false) String token) {
        auth.verify(token);
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML)
                .cacheControl(CacheControl.noStore()).varyBy(HttpHeaders.ACCEPT).body(VERIFICATION_SUCCESS_PAGE);
    }

    @RequestMapping(path = "/verify-email", method = RequestMethod.HEAD)
    ResponseEntity<Void> verificationHead() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .header(HttpHeaders.ALLOW, "GET").build();
    }

    @PostMapping(path = "/resend-verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ApiMessage> resend(@Valid @RequestBody EmailRequest request) {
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

    @PostMapping(path = "/forgot-password", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<ApiMessage> forgotPassword(@Valid @RequestBody EmailRequest request) {
        auth.forgotPassword(request.getEmail());
        return ResponseEntity.accepted().body(new ApiMessage(
                "If password recovery is available for this email, we will send a message."));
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

    @PatchMapping(path = "/me", consumes = MediaType.APPLICATION_JSON_VALUE)
    User updateMe(@AuthenticationPrincipal User user, @RequestBody UpdateProfileRequest request) {
        return auth.updateProfile(user.getId(), request);
    }

    @PatchMapping(path = "/me/password", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> changePassword(@AuthenticationPrincipal User user, @RequestBody ChangePasswordRequest request) {
        auth.changePassword(user.getId(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<User> signedIn(HttpStatus status, User user) {
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, jwt.issue(user.getId()).toString()).body(user);
    }
}
