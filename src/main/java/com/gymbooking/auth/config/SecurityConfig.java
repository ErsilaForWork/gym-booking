package com.gymbooking.auth.config;

import com.gymbooking.auth.exception.EmailNotVerifiedException;
import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.GlobalExceptionHandler;
import com.gymbooking.common.exception.BadRequestException;
import com.gymbooking.common.exception.ForbiddenException;
import com.gymbooking.common.exception.UnauthorizedException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AuthProperties.class)
class SecurityConfig {
    private static final String API = "/api/v1";

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtCookie jwtCookie(AuthProperties properties, Clock clock) {
        byte[] key = properties.getJwtSecret().getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalArgumentException("APP_JWT_SECRET must contain at least 32 UTF-8 bytes.");
        }
        SecretKeySpec secret = new SecretKeySpec(key, "HmacSHA256");
        NimbusJwtEncoder encoder = NimbusJwtEncoder.withSecretKey(secret).algorithm(MacAlgorithm.HS256).build();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secret).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        timestamps.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(timestamps, new JwtIssuerValidator(JwtCookie.ISSUER)));
        return new JwtCookie(encoder, decoder, properties.isCookieSecure(), clock);
    }

    @Bean
    WebSecurityCustomizer rejectedRequests(GlobalExceptionHandler errors) {
        return web -> web.requestRejectedHandler((request, response, exception) ->
                errors.write(request, response, new BadRequestException("VALIDATION_FAILED",
                        "The HTTP request was rejected. Check the request path and headers.")));
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtCookie jwt, UserRepository users, UserMapper userMapper,
                                    GlobalExceptionHandler errors, ObjectMapper mapper, AuthProperties properties) {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.NO_REFERRER)))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                errors.write(request, response, new UnauthorizedException("AUTHENTICATION_REQUIRED",
                                        "A valid jwt_token cookie is required. Sign in and retry.")))
                        .accessDeniedHandler((request, response, exception) -> {
                            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
                            ForbiddenException error = principal instanceof User user && !user.isVerified()
                                    ? new EmailNotVerifiedException()
                                    : new ForbiddenException("ACCESS_DENIED", "Your role cannot access this endpoint.");
                            errors.write(request, response, error);
                        }))
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers(HttpMethod.POST, API + "/auth/register", API + "/auth/login",
                                API + "/auth/resend-verification", API + "/auth/forgot-password").permitAll()
                        .requestMatchers(HttpMethod.GET, API + "/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.HEAD, API + "/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.POST, API + "/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, API + "/auth/me").authenticated()
                        .requestMatchers(HttpMethod.PATCH, API + "/auth/me", API + "/auth/me/password")
                        .hasAnyRole("STUDENT", "TRAINER", "ADMIN")
                        .requestMatchers(API + "/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, API + "/trainings").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.POST, API + "/trainings/{id}/bookings", API + "/trainings/{id}/bookings/quote").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, API + "/wallet/my/top-ups").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, API + "/wallet/my/withdrawals").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.POST, API + "/subscription-plans").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.GET, API + "/subscription-plans/my").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.PATCH, API + "/subscription-plans/{planId}",
                                API + "/subscription-plans/{planId}/deactivate").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.GET, API + "/subscription-plans",
                                API + "/subscription-plans/{planId}").hasAnyRole("STUDENT","TRAINER","ADMIN")
                        .requestMatchers(API + "/subscriptions/**").hasRole("STUDENT")
                        .requestMatchers(API + "/wallet/**").hasAnyRole("STUDENT", "TRAINER")
                        .requestMatchers(API + "/bookings/**").hasRole("STUDENT")
                        .requestMatchers(API + "/rewards/**").hasRole("STUDENT")
                        .requestMatchers(API + "/trainings/my-published").hasRole("TRAINER")
                        .requestMatchers(API + "/trainings/{id}/attendees").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, API + "/trainings/{id}/attendees/{bookingId}/attendance")
                        .hasRole("TRAINER")
                        .requestMatchers(HttpMethod.PATCH, API + "/trainings/{id}/cancel").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, API + "/trainings/{id}/complete").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(API + "/trainings/{id}/feedbacks/my", API + "/trainers/{trainerId}/reviews/my")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, API + "/trainings/{id}/feedbacks",
                                API + "/trainers/{trainerId}/reviews").hasRole("STUDENT")
                        .requestMatchers(API + "/trainings/{id}/feedbacks").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(API + "/trainers/{trainerId}/reviews", API + "/trainers/{trainerId}/rating")
                        .hasAnyRole("STUDENT", "TRAINER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, API + "/trainers", API + "/trainers/{trainerId}")
                        .hasAnyRole("STUDENT", "TRAINER", "ADMIN")
                        .requestMatchers(API + "/trainings", API + "/trainings/**")
                        .hasAnyRole("STUDENT", "TRAINER", "ADMIN")
                        .anyRequest().authenticated())
                .addFilterAt(corsFilter(properties.getAllowedOrigins(), mapper), CorsFilter.class)
                .addFilterBefore(new CookieFilter(jwt, users, userMapper, errors), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private CorsFilter corsFilter(String origins, ObjectMapper mapper) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip)
                .filter(origin -> !origin.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "HEAD", "POST", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", "X-Requested-With"));
        config.setExposedHeaders(List.of("Location"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        CorsFilter filter = new CorsFilter(source);
        filter.setCorsProcessor(new ApiCorsProcessor(mapper));
        return filter;
    }
}
