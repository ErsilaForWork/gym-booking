package com.gymbooking.auth;

import com.gymbooking.common.Api;
import com.gymbooking.common.ApiErrors;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
class SecurityConfig {
    private static final String API = "/api/v1";
    private static final String REQUEST_HEADER = "X-Requested-With";
    private static final String REQUEST_HEADER_VALUE = "GymBooking";
    private static final Api.Error AUTHENTICATION_REQUIRED =
            new Api.Error("AUTHENTICATION_REQUIRED", "Sign in to continue.");

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    WebSecurityCustomizer rejectedRequests(ApiErrors errors) {
        return web -> web.requestRejectedHandler((request, response, exception) ->
                errors.write(response, HttpStatus.BAD_REQUEST,
                        new Api.Error("VALIDATION_FAILED", "The request is invalid.")));
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JwtCookie jwt, UserRepository users, ApiErrors errors,
                                    ObjectMapper mapper, @Value("${app.allowed-origins}") String origins) {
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
                            Api.Error error = principal instanceof User user && !user.verified()
                                    ? AuthService.emailNotVerified().error() : Api.forbidden().error();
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
                .addFilterBefore(corsFilter(origins, mapper), CsrfFilter.class)
                .addFilterBefore(new CookieFilter(jwt, users, errors), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private CorsFilter corsFilter(String origins, ObjectMapper mapper) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origins.split(",")).map(String::strip)
                .filter(origin -> !origin.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "HEAD", "POST", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Content-Type", REQUEST_HEADER));
        config.setExposedHeaders(List.of("Location"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        CorsFilter filter = new CorsFilter(source);
        filter.setCorsProcessor(new DefaultCorsProcessor() {
            @Override
            protected void rejectRequest(ServerHttpResponse response) throws IOException {
                response.setStatusCode(HttpStatus.FORBIDDEN);
                response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                mapper.writeValue(response.getBody(), new Api.Error("ORIGIN_NOT_ALLOWED",
                        "This cross-origin request is not allowed."));
            }
        });
        return filter;
    }

    private static class CookieFilter extends OncePerRequestFilter {
        private final JwtCookie jwt;
        private final UserRepository users;
        private final ApiErrors errors;

        CookieFilter(JwtCookie jwt, UserRepository users, ApiErrors errors) {
            this.jwt = jwt;
            this.users = users;
            this.errors = errors;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String method = request.getMethod();
            if (!List.of("GET", "HEAD", "OPTIONS").contains(method)
                    && !REQUEST_HEADER_VALUE.equals(request.getHeader(REQUEST_HEADER))) {
                errors.write(response, HttpStatus.FORBIDDEN,
                        new Api.Error("CSRF_CHECK_FAILED", "Send the X-Requested-With header with value GymBooking."));
                return;
            }

            Cookie[] cookies = request.getCookies();
            if (cookies != null) {
                try {
                    Arrays.stream(cookies).filter(cookie -> JwtCookie.NAME.equals(cookie.getName()))
                            .findFirst().flatMap(cookie -> jwt.userId(cookie.getValue()))
                            .flatMap(users::find).ifPresent(this::authenticate);
                } catch (RuntimeException failure) {
                    errors.write(response, HttpStatus.INTERNAL_SERVER_ERROR, errors.unexpected(method, failure));
                    return;
                }
            }
            chain.doFilter(request, response);
        }

        private void authenticate(User user) {
            List<SimpleGrantedAuthority> authorities = user.verified()
                    ? List.of(new SimpleGrantedAuthority(user.role().authority())) : List.of();
            SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(user, null, authorities));
        }
    }
}
