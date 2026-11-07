package com.gymbooking.auth;

import com.gymbooking.common.Api;
import com.gymbooking.common.Audit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
class AuthController {
    private final AuthService auth;
    private final JwtCookie jwt;

    AuthController(AuthService auth, JwtCookie jwt) {
        this.auth = auth;
        this.jwt = jwt;
    }

    @PostMapping(path = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<User> register(@Valid @RequestBody Registration request) {
        return signedIn(HttpStatus.CREATED, auth.register(request));
    }

    @GetMapping("/verify-email")
    Api.Message verify(@RequestParam(required = false) String token) {
        auth.verify(token);
        return new Api.Message("Email verified.");
    }

    @RequestMapping(path = "/verify-email", method = RequestMethod.HEAD)
    ResponseEntity<Void> verificationHead() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .header(HttpHeaders.ALLOW, "GET").build();
    }

    @PostMapping(path = "/resend-verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Api.Message> resend(@Valid @RequestBody Resend request) {
        auth.resend(request.email());
        return ResponseEntity.accepted().body(new Api.Message(
                "If the email needs verification, a link will be sent when available."));
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<User> login(@Valid @RequestBody Login request) {
        User user = auth.login(request);
        Audit.changed("user_logged_in", user.id(), user.id());
        return signedIn(HttpStatus.OK, user);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal User user) {
        Audit.changed("user_logged_out", user.id(), user.id());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, jwt.clear().toString()).build();
    }

    @GetMapping("/me")
    User me(@AuthenticationPrincipal User user) {
        return user;
    }

    private ResponseEntity<User> signedIn(HttpStatus status, User user) {
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, jwt.issue(user.id()).toString()).body(user);
    }

    record Registration(
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Size(max = 100) String nickName,
            @NotNull User.Role role) {
        Registration {
            firstName = firstName == null ? null : firstName.strip();
            lastName = lastName == null ? null : lastName.strip();
            nickName = nickName == null ? null : nickName.strip();
        }
    }

    record Login(@NotBlank @Email @Size(max = 255) String email,
                 @NotNull @Size(min = 1, max = 72) String password) {}

    record Resend(@NotBlank @Email @Size(max = 255) String email) {}
}
