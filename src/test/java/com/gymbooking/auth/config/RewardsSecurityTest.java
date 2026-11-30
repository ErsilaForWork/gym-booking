package com.gymbooking.auth.config;

import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.GlobalExceptionHandler;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RewardsSecurityTest {
    private final UserRepository users = mock(UserRepository.class);
    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private FilterChainProxy filter;

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @BeforeEach
    void configureSecurity() {
        ObjectPostProcessor<Object> processor = new ObjectPostProcessor<>() {
            public <O> O postProcess(O object) { return object; }
        };
        var authentication = new AuthenticationManagerBuilder(processor);
        authentication.parentAuthenticationManager(mock(AuthenticationManager.class));
        var http = new HttpSecurity(processor, authentication, new HashMap<>());
        http.setSharedObject(org.springframework.context.ApplicationContext.class, new StaticApplicationContext());
        var jwt = new JwtCookie(mock(JwtEncoder.class), decoder, false, Clock.systemUTC());
        var json = JsonMapper.builder().build();
        var properties = new AuthProperties();
        properties.setAllowedOrigins("http://localhost:5173");
        SecurityFilterChain configured = new SecurityConfig().apiSecurity(http, jwt, users,
                new UserMapper(), new GlobalExceptionHandler(json), json, properties);
        filter = new FilterChainProxy(configured);
    }

    @Test
    void passwordRecoveryIsPublicAndProfileChangeRequiresVerifiedRole() throws Exception {
        String profile = "/api/v1/auth/me/password";
        assertRequest(filter, users, decoder, "POST", "/api/v1/auth/forgot-password", null, 200, null);
        assertRequest(filter, users, decoder, "PATCH", profile, null, 401, "AUTHENTICATION_REQUIRED");
        for (UserRole role : UserRole.values()) {
            assertRequest(filter, users, decoder, "PATCH", profile,
                    UserEntity.builder().id(9L).role(role).verified(false).build(), 403, "EMAIL_NOT_VERIFIED");
            assertRequest(filter, users, decoder, "PATCH", profile,
                    UserEntity.builder().id(9L).role(role).verified(true).build(), 200, null);
        }
    }

    @Test
    void rewardsNamespaceRequiresVerifiedStudentAndUsesExistingApiErrors() throws Exception {
        for (String path : List.of("/api/v1/rewards/my", "/api/v1/rewards/my/purchases", "/api/v1/rewards/future")) {
            for (String method : List.of("GET", "POST")) {
                assertRequest(filter, users, decoder, method, path, null, 401, "AUTHENTICATION_REQUIRED");
                for (var role : UserRole.values()) {
                    assertRequest(filter, users, decoder, method, path,
                            UserEntity.builder().id(9L).role(role).verified(false).build(), 403, "EMAIL_NOT_VERIFIED");
                    assertRequest(filter, users, decoder, method, path,
                            UserEntity.builder().id(9L).role(role).verified(true).build(),
                            role == UserRole.STUDENT ? 200 : 403, role == UserRole.STUDENT ? null : "ACCESS_DENIED");
                }
            }
        }
    }

    @Test
    void paymentRoutesEnforceVerifiedRoles() throws Exception {
        Map<String,Set<UserRole>> routes=Map.of(
                "GET /api/v1/wallet/my",Set.of(UserRole.STUDENT,UserRole.TRAINER),
                "POST /api/v1/wallet/my/top-ups",Set.of(UserRole.STUDENT),
                "POST /api/v1/wallet/my/withdrawals",Set.of(UserRole.TRAINER),
                "POST /api/v1/trainings/42/bookings/quote",Set.of(UserRole.STUDENT),
                "POST /api/v1/trainings/42/bookings",Set.of(UserRole.STUDENT),
                "GET /api/v1/rewards/my/trainers/8",Set.of(UserRole.STUDENT));
        for(var entry:routes.entrySet()) {
            String[] route=entry.getKey().split(" ");
            assertRequest(filter,users,decoder,route[0],route[1],null,401,"AUTHENTICATION_REQUIRED");
            for(var role:UserRole.values()) {
                assertRequest(filter,users,decoder,route[0],route[1],UserEntity.builder().id(9L).role(role).verified(false).build(),403,"EMAIL_NOT_VERIFIED");
                boolean allowed=entry.getValue().contains(role);
                assertRequest(filter,users,decoder,route[0],route[1],UserEntity.builder().id(9L).role(role).verified(true).build(),allowed?200:403,allowed?null:"ACCESS_DENIED");
            }
        }
    }

    @Test
    void administratorRoutesRequireAnAuthenticatedAdministrator() throws Exception {
        Map<String, String> routes = Map.of(
                "GET /api/v1/admin/users", "GET",
                "DELETE /api/v1/admin/trainings/42", "DELETE");
        for (String route : routes.keySet()) {
            String[] parts = route.split(" ", 2);
            assertRequest(filter, users, decoder, parts[0], parts[1], null, 401, "AUTHENTICATION_REQUIRED");
            for (UserRole role : UserRole.values()) {
                assertRequest(filter, users, decoder, parts[0], parts[1],
                        UserEntity.builder().id(9L).role(role).verified(false).build(),
                        403, "EMAIL_NOT_VERIFIED");
                boolean allowed = role == UserRole.ADMIN;
                assertRequest(filter, users, decoder, parts[0], parts[1],
                        UserEntity.builder().id(9L).role(role).verified(true).build(),
                        allowed ? 200 : 403, allowed ? null : "ACCESS_DENIED");
            }
        }
    }

    private void assertRequest(Filter filter, UserRepository users, JwtDecoder decoder, String method,
                               String path, UserEntity user, int expected, String code) throws Exception {
        SecurityContextHolder.clearContext();
        var request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        if (user != null) {
            var token = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("test-token")
                    .header("alg", "HS256").subject("9").build();
            when(decoder.decode("test-token")).thenReturn(token);
            when(users.findById(9L)).thenReturn(Optional.of(user));
            request.setCookies(new jakarta.servlet.http.Cookie("jwt_token", "test-token"));
        }
        var response = new MockHttpServletResponse();
        FilterChain endpoint = (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(200);
        filter.doFilter(request, response, endpoint);
        assertEquals(expected, response.getStatus(), method + " " + path + ", user=" + user);
        if (code != null) assertTrue(response.getContentAsString().contains("\"code\":\"" + code + "\""), response.getContentAsString());
    }
}
