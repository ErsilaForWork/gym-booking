package com.gymbooking.auth.config;

import com.gymbooking.auth.mapper.UserMapper;
import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.EmailVerificationRepository;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.auth.service.AuthService;
import com.gymbooking.common.GlobalExceptionHandler;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.PayloadApplicationEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.MapPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AuthProfileApiTest {
    private static final Instant BEFORE = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant NOW = BEFORE.plusSeconds(60);
    private static final long USER_ID = 20;
    private static final String ME = "/api/v1/auth/me";
    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String VALID_PASSWORD = "R8!mK2$vN";

    private final AtomicInteger mailEvents = new AtomicInteger();
    private AnnotationConfigWebApplicationContext context;
    private ObjectMapper json;
    private MockMvc mvc;
    private UserRepository users;
    private EmailVerificationRepository verifications;
    private PasswordEncoder passwords;
    private PlatformTransactionManager transactions;
    private Cookie cookie;

    @BeforeAll
    void startMvc() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "app.jwt-secret", "profile-tests-secret-of-at-least-32-bytes",
                "app.allowed-origins", "http://localhost:3000")));
        context.addApplicationListener(event -> {
            if (event instanceof PayloadApplicationEvent<?>) {
                mailEvents.incrementAndGet();
            }
        });
        context.register(MvcConfig.class);
        context.refresh();
        users = context.getBean(UserRepository.class);
        verifications = context.getBean(EmailVerificationRepository.class);
        passwords = context.getBean("testPasswords", PasswordEncoder.class);
        transactions = context.getBean(PlatformTransactionManager.class);
        json = context.getBean(ObjectMapper.class);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        var issued = context.getBean(JwtCookie.class).issue(USER_ID);
        cookie = new Cookie(issued.getName(), issued.getValue());
    }

    @AfterAll
    void closeMvc() {
        if (context != null) {
            context.close();
        }
    }

    @BeforeEach
    void resetRepositories() {
        reset(users, verifications, passwords, transactions);
        mailEvents.set(0);
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void updatesOnlyOwnSubmittedFieldsForEveryVerifiedRole(UserRole role) throws Exception {
        UserEntity account = account(role, true, "Legacy9");
        when(users.findById(USER_ID)).thenReturn(Optional.of(account(role, true, "Legacy9")));
        when(users.findLockedById(USER_ID)).thenReturn(Optional.of(account));

        MvcResult result = send(HttpMethod.PATCH, ME, cookie, """
                {"firstName":"  Әлихан-Jean ’О'Ніл  "}
                """, 200);
        JsonNode user = body(result);
        assertEquals(USER_ID, user.path("id").longValue());
        assertEquals("Әлихан-Jean ’О'Ніл", user.path("firstName").stringValue());
        assertEquals("Серік", user.path("lastName").stringValue());
        assertEquals("Legacy9", user.path("nickName").stringValue());
        assertEquals(role.name(), user.path("role").stringValue());
        assertEquals(NOW, account.getUpdatedAt());
        assertNull(result.getResponse().getHeader("Set-Cookie"));
        verify(users).findLockedById(USER_ID);
        verify(users).flush();
        verify(transactions).commit(any());

        when(users.findById(USER_ID)).thenReturn(Optional.of(account));
        assertEquals(user, body(send(HttpMethod.GET, ME, cookie, null, 200)));
    }

    @Test
    void requiresSessionAndVerificationForPatchButAllowsReadingAnUnverifiedProfile() throws Exception {
        assertCode(send(HttpMethod.PATCH, ME, null, "{}", 401), "AUTHENTICATION_REQUIRED");
        var unverified = account(UserRole.STUDENT, false, "Ersultan");
        when(users.findById(USER_ID)).thenReturn(Optional.of(unverified));
        assertCode(send(HttpMethod.PATCH, ME, cookie, "{\"firstName\":\"Alex\"}", 403), "EMAIL_NOT_VERIFIED");
        assertFalse(body(send(HttpMethod.GET, ME, cookie, null, 200)).path("verified").booleanValue());
        verify(users, never()).findLockedById(USER_ID);
    }

    @Test
    void validatesEmptyObjectsExplicitNullsAndUnexpectedFields() throws Exception {
        authenticate(account(UserRole.STUDENT, true, "Ersultan"));
        assertField("{}", "body");
        assertField("{\"firstName\":null}", "firstName");
        assertField("{\"lastName\":null}", "lastName");
        assertField("{\"nickName\":null}", "nickName");
        assertField("{\"firstName\":7}", "firstName");
        assertField("{\"nickName\":\"   \"}", "nickName");
        assertField("{\"firstName\":\"Alex\",\"id\":22}", "id");
        var response = send(HttpMethod.PATCH, ME, cookie, """
                {"email":"new@example.test","role":"ADMIN","verified":true,"password":"never-echo-this"}
                """, 400);
        var errors = body(response).path("fields");
        for (var field : new String[] {"email", "role", "verified", "password"}) {
            assertTrue(errors.has(field));
        }
        assertFalse(response.getResponse().getContentAsString().contains("never-echo-this"));
        assertCode(send(HttpMethod.PATCH, ME, cookie, "[]", 400), "VALIDATION_FAILED");
        assertCode(send(HttpMethod.PATCH, ME, cookie, "null", 400), "VALIDATION_FAILED");
        verify(users, never()).findLockedById(USER_ID);
        verify(users, never()).flush();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Smith2", "😀", "A\tB", "\u0301-’"})
    void rejectsInvalidNamesEvenWhenAnotherFieldIsValid(String name) throws Exception {
        authenticate(account(UserRole.STUDENT, true, "Ersultan"));
        assertField(json.writeValueAsString(Map.of("firstName", name, "nickName", "Valid")), "firstName");
        verify(users, never()).flush();
    }

    @Test
    void countsUnicodeCodePointsAndRejectsNonAsciiNicknamesAndDigits() throws Exception {
        var account = account(UserRole.STUDENT, true, "Ersultan");
        authenticate(account);
        assertField("{\"nickName\":\"Ersultan2\"}", "nickName");
        assertField("{\"nickName\":\"Ерсұлтан\"}", "nickName");
        assertField("{\"nickName\":\"Ersultan Serik\"}", "nickName");
        String letters = "𐐀".repeat(100);
        assertField(json.writeValueAsString(Map.of("lastName", letters + "A")), "lastName");
        var result = send(HttpMethod.PATCH, ME, cookie,
                json.writeValueAsString(Map.of("lastName", letters)), 200);
        assertEquals(letters, body(result).path("lastName").stringValue());
    }

    @Test
    void acceptsOwnUnchangedNicknameWithoutFlushingOrUpdatingTimestamp() throws Exception {
        var account = account(UserRole.STUDENT, true, "Ersultan");
        authenticate(account);
        var result = send(HttpMethod.PATCH, ME, cookie, "{\"nickName\":\"  Ersultan  \"}", 200);
        assertEquals("Ersultan", body(result).path("nickName").stringValue());
        assertEquals(BEFORE, account.getUpdatedAt());
        verify(users, never()).flush();
    }

    @Test
    void mapsUniqueConflictAndRollsBackInsteadOfCommittingThePatch() throws Exception {
        authenticate(account(UserRole.STUDENT, true, "Ersultan"));
        doThrow(nicknameConflict()).when(users).flush();
        assertCode(send(HttpMethod.PATCH, ME, cookie, """
                {"firstName":"Alex","nickName":"Taken"}
                """, 409), "NICKNAME_ALREADY_TAKEN");
        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void registrationUsesTheSameProfileValidationAndRejectsWeakPasswordsBeforeSideEffects() throws Exception {
        var invalidProfile = body(send(HttpMethod.POST, REGISTER, null,
                registration(VALID_PASSWORD, "Alex2", "Nick_1"), 400)).path("fields");
        assertTrue(invalidProfile.has("firstName"));
        assertTrue(invalidProfile.has("nickName"));
        var weakPassword = send(HttpMethod.POST, REGISTER, null, registration("P@ssw0rd9!", "Олег", "Nick_"), 400);
        assertTrue(body(weakPassword).path("fields").path("password").stringValue().contains("common weak word"));
        assertFalse(weakPassword.getResponse().getContentAsString().contains("P@ssw0rd9!"));
        verifyNoInteractions(users, passwords, verifications);
        assertEquals(0, mailEvents.get());
    }

    @Test
    void registrationPassesOriginalPasswordToEncoderAndTranslatesTheSameNicknameConstraint() throws Exception {
        when(passwords.encode(VALID_PASSWORD)).thenReturn("encoded");
        when(users.saveAndFlush(any())).thenThrow(nicknameConflict());
        assertCode(send(HttpMethod.POST, REGISTER, null,
                registration(VALID_PASSWORD, "  Әлихан-О'Ніл  ", "  Ersultan  "), 409), "NICKNAME_ALREADY_TAKEN");
        verify(passwords).encode(VALID_PASSWORD);
        var attempted = ArgumentCaptor.forClass(UserEntity.class);
        verify(users).saveAndFlush(attempted.capture());
        assertEquals("Әлихан-О'Ніл", attempted.getValue().getFirstName());
        assertEquals("Ersultan", attempted.getValue().getNickName());
        assertEquals("encoded", attempted.getValue().getPasswordHash());
        verify(transactions).rollback(any());
        verifyNoInteractions(verifications);
        assertEquals(0, mailEvents.get());
    }

    @Test
    void loginStillAcceptsLegacyPasswordsUnchanged() throws Exception {
        String legacy = " Ab ";
        var account = account(UserRole.STUDENT, true, "Ersultan");
        when(users.findByEmail(account.getEmail())).thenReturn(Optional.of(account));
        when(passwords.matches(legacy, account.getPasswordHash())).thenReturn(true);
        var result = send(HttpMethod.POST, LOGIN, null,
                json.writeValueAsString(Map.of("email", account.getEmail(), "password", legacy)), 200);
        assertTrue(result.getResponse().getHeader("Set-Cookie").startsWith("jwt_token="));
        verify(passwords).matches(legacy, account.getPasswordHash());
    }

    private void authenticate(UserEntity account) {
        when(users.findById(USER_ID)).thenReturn(Optional.of(account));
        when(users.findLockedById(USER_ID)).thenReturn(Optional.of(account));
    }

    private void assertField(String requestBody, String field) throws Exception {
        var result = send(HttpMethod.PATCH, ME, cookie, requestBody, 400);
        assertCode(result, "VALIDATION_FAILED");
        assertTrue(body(result).path("fields").has(field));
    }

    private MvcResult send(HttpMethod method, String path, Cookie session, String body, int expected) throws Exception {
        MockHttpServletRequestBuilder request = request(method, path);
        if (session != null) {
            request.cookie(session);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8));
        }
        MvcResult result = mvc.perform(request).andReturn();
        assertEquals(expected, result.getResponse().getStatus(),
                () -> new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8));
        return result;
    }

    private JsonNode body(MvcResult result) {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private void assertCode(MvcResult result, String code) {
        assertEquals(code, body(result).path("code").stringValue());
    }

    private String registration(String password, String firstName, String nickName) {
        return json.writeValueAsString(Map.of("email", "student@example.test", "role", "STUDENT",
                "password", password, "firstName", firstName, "lastName", "О'Коннор", "nickName", nickName));
    }

    private static UserEntity account(UserRole role, boolean verified, String nickname) {
        return UserEntity.builder().id(USER_ID).email("student@example.test").passwordHash("legacy-hash")
                .firstName("Ерсұлтан").lastName("Серік").nickName(nickname).role(role).verified(verified)
                .createdAt(BEFORE).updatedAt(BEFORE).build();
    }

    private static DataIntegrityViolationException nicknameConflict() {
        return new DataIntegrityViolationException("Duplicate value", new ConstraintViolationException("Duplicate value",
                new SQLException("Unique violation", "23505"), "uq_users_nick_name"));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableTransactionManagement
    @ComponentScan("com.gymbooking.auth.controller")
    @Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthService.class, UserMapper.class})
    static class MvcConfig {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }

        @Bean
        UserRepository users() {
            return mock(UserRepository.class);
        }

        @Bean
        EmailVerificationRepository verifications() {
            return mock(EmailVerificationRepository.class);
        }

        @Bean
        PlatformTransactionManager transactions() {
            return mock(PlatformTransactionManager.class);
        }

        @Bean
        @Primary
        PasswordEncoder testPasswords() {
            return mock(PasswordEncoder.class);
        }
    }
}
