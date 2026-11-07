package com.gymbooking.auth.config;

import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.User;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.Api;
import com.gymbooking.common.ApiError;
import com.gymbooking.common.ApiErrors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
import org.springframework.security.web.csrf.CsrfFilter;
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
    private static final ApiError AUTHENTICATION_REQUIRED =
            Api.error("AUTHENTICATION_REQUIRED", "Sign in to continue.");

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
    WebSecurityCustomizer rejectedRequests(ApiErrors errors) {
        return web -> web.requestRejectedHandler((request, response, exception) ->
                errors.write(response, HttpStatus.BAD_REQUEST,
                        Api.error("VALIDATION_FAILED", "The request is invalid.")));
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtCookie jwt, UserRepository users, UserMapper userMapper,
                                    ApiErrors errors, ObjectMapper mapper, AuthProperties properties) {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.NO_REFERRER)))
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, exception) ->
                                errors.write(response, HttpStatus.UNAUTHORIZED, AUTHENTICATION_REQUIRED))
                        .accessDeniedHandler((request, response, exception) -> {
                            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
                            ApiError error = principal instanceof User user && !user.isVerified()
                                    ? AuthService.emailNotVerified().getError() : Api.forbidden().getError();
                            errors.write(response, HttpStatus.FORBIDDEN, error);
                        }))
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers(HttpMethod.POST, API + "/auth/register", API + "/auth/login",
                                API + "/auth/resend-verification").permitAll()
                        .requestMatchers(HttpMethod.GET, API + "/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.HEAD, API + "/auth/verify-email").permitAll()
                        .requestMatchers(HttpMethod.POST, API + "/auth/logout").authenticated()
                        .requestMatchers(HttpMethod.GET, API + "/auth/me").authenticated()
                        .requestMatchers(API + "/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, API + "/trainings").hasRole("TRAINER")
                        .requestMatchers(HttpMethod.POST, API + "/trainings/{id}/bookings").hasRole("STUDENT")
                        .requestMatchers(API + "/bookings/**").hasRole("STUDENT")
                        .requestMatchers(API + "/trainings/my-published").hasRole("TRAINER")
                        .requestMatchers(API + "/trainings/{id}/attendees").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, API + "/trainings/{id}/cancel").hasAnyRole("TRAINER", "ADMIN")
                        .requestMatchers(API + "/trainings", API + "/trainings/**")
                        .hasAnyRole("STUDENT", "TRAINER", "ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(corsFilter(properties.getAllowedOrigins(), mapper), CsrfFilter.class)
                .addFilterBefore(new CookieFilter(jwt, users, userMapper, errors), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private CorsFilter corsFilter(String origins, ObjectMapper mapper) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip)
                .filter(origin -> !origin.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "HEAD", "POST", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", CookieFilter.REQUEST_HEADER));
        config.setExposedHeaders(List.of("Location"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        CorsFilter filter = new CorsFilter(source);
        filter.setCorsProcessor(new ApiCorsProcessor(mapper));
        return filter;
    }
}
