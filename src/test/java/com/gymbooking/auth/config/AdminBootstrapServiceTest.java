package com.gymbooking.auth.config;

import com.gymbooking.auth.model.UserEntity;
import com.gymbooking.auth.model.UserRole;
import com.gymbooking.auth.repository.UserRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapServiceTest {
    private static final AutoCloseable VALIDATION_FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR =
            ((jakarta.validation.ValidatorFactory) VALIDATION_FACTORY).getValidator();

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwords = new BCryptPasswordEncoder();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC);
    private final AuthProperties properties = new AuthProperties();
    private final AdminBootstrapService service =
            new AdminBootstrapService(users, passwords, clock, properties, VALIDATOR);

    @AfterAll
    static void closeValidationFactory() throws Exception {
        VALIDATION_FACTORY.close();
    }

    @BeforeEach
    void resetFixtures() {
        reset(users);
        properties.setInitialAdminEmail("");
        properties.setInitialAdminPassword("");
    }

    @Test
    void leavesLegacyAdministratorLockedWhenCredentialsAreNotConfigured() {
        UserEntity admin = pendingAdmin();
        when(users.findFirstByRoleAndPasswordHash(UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH))
                .thenReturn(Optional.of(admin));

        service.initializeIfRequired();

        assertTrue(admin.isAdminBootstrapRequired());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void initializesOnlyThePendingAdministratorWithValidatedCredentials() {
        String password = newTestPassword();
        UserEntity admin = pendingAdmin();
        properties.setInitialAdminEmail(" Demo.Admin@example.test ");
        properties.setInitialAdminPassword(password);
        when(users.findFirstByRoleAndPasswordHash(UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH))
                .thenReturn(Optional.of(admin));
        when(users.findByEmail("demo.admin@example.test")).thenReturn(Optional.empty());
        when(users.saveAndFlush(admin)).thenReturn(admin);

        service.initializeIfRequired();

        assertEquals("demo.admin@example.test", admin.getEmail());
        assertEquals(UserRole.ADMIN, admin.getRole());
        assertTrue(admin.isVerified());
        assertFalse(admin.isAdminBootstrapRequired());
        assertTrue(passwords.matches(password, admin.getPasswordHash()));
        assertNotEquals(password, admin.getPasswordHash());
        verify(users).saveAndFlush(admin);
    }

    @Test
    void refusesToReplaceAnotherUsersEmail() {
        UserEntity admin = pendingAdmin();
        UserEntity student = UserEntity.builder().id(20L).role(UserRole.STUDENT).build();
        properties.setInitialAdminEmail("student@example.test");
        properties.setInitialAdminPassword(newTestPassword());
        when(users.findFirstByRoleAndPasswordHash(UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH))
                .thenReturn(Optional.of(admin));
        when(users.findByEmail("student@example.test")).thenReturn(Optional.of(student));

        assertThrows(IllegalStateException.class, service::initializeIfRequired);
        assertTrue(admin.isAdminBootstrapRequired());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void rejectsIncompleteOrWeakBootstrapCredentials() {
        UserEntity admin = pendingAdmin();
        when(users.findFirstByRoleAndPasswordHash(UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH))
                .thenReturn(Optional.of(admin));
        properties.setInitialAdminEmail("demo.admin@example.test");

        assertThrows(IllegalStateException.class, service::initializeIfRequired);

        properties.setInitialAdminPassword("weak");
        assertThrows(IllegalStateException.class, service::initializeIfRequired);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void doesNotTouchAdministratorsThatNoLongerHaveTheBootstrapMarker() {
        when(users.findFirstByRoleAndPasswordHash(UserRole.ADMIN, UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH))
                .thenReturn(Optional.empty());
        properties.setInitialAdminEmail("demo.admin@example.test");
        properties.setInitialAdminPassword(newTestPassword());

        assertDoesNotThrow(service::initializeIfRequired);

        verify(users, never()).findByEmail(anyString());
        verify(users, never()).saveAndFlush(any());
    }

    private static UserEntity pendingAdmin() {
        Instant now = Instant.parse("2026-11-01T00:00:00Z");
        return UserEntity.builder().id(1L).email("legacy@example.test")
                .passwordHash(UserEntity.ADMIN_BOOTSTRAP_REQUIRED_HASH)
                .firstName("Demo").lastName("Administrator").nickName("demo_admin")
                .role(UserRole.ADMIN).verified(true).createdAt(now).updatedAt(now).build();
    }

    private static String newTestPassword() {
        while (true) {
            String candidate = "Aa1!" + UUID.randomUUID().toString().replace("-", "");
            try {
                com.gymbooking.auth.service.PasswordPolicyValidator.validate(candidate);
                return candidate;
            } catch (com.gymbooking.common.exception.RequestValidationException rejected) {
                // Retry a randomly generated value if it happens to contain a disallowed sequence.
            }
        }
    }
}
