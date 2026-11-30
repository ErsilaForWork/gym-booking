package com.gymbooking.auth.model;

import com.gymbooking.auth.mapper.UserRoleConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Convert;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Objects;

@Entity
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "users")
public class UserEntity {
    public static final String ADMIN_BOOTSTRAP_REQUIRED_HASH = "!ADMIN_BOOTSTRAP_REQUIRED!";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 100)
    private String firstName;

    @Column(nullable = false, length = 100)
    private String lastName;

    @Column(nullable = false, length = 100, unique = true)
    private String nickName;

    @Convert(converter = UserRoleConverter.class)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(name = "is_verified", nullable = false)
    private boolean verified;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public void verify(Instant now) {
        verified = true;
        updatedAt = now;
    }

    public void changePasswordHash(String hash, Instant now) {
        passwordHash = hash;
        updatedAt = now;
    }

    public boolean isAdminBootstrapRequired() {
        return role == UserRole.ADMIN && ADMIN_BOOTSTRAP_REQUIRED_HASH.equals(passwordHash);
    }

    public void initializeAdminCredentials(String email, String hash, Instant now) {
        if (!isAdminBootstrapRequired()) {
            throw new IllegalStateException("Administrator credentials can only be initialized once.");
        }
        this.email = Objects.requireNonNull(email);
        passwordHash = Objects.requireNonNull(hash);
        verified = true;
        updatedAt = now;
    }

    public boolean editProfile(String firstName, String lastName, String nickName, Instant now) {
        String nextFirstName = Objects.requireNonNullElse(firstName, this.firstName);
        String nextLastName = Objects.requireNonNullElse(lastName, this.lastName);
        String nextNickName = Objects.requireNonNullElse(nickName, this.nickName);
        if (nextFirstName.equals(this.firstName) && nextLastName.equals(this.lastName)
                && nextNickName.equals(this.nickName)) {
            return false;
        }
        this.firstName = nextFirstName;
        this.lastName = nextLastName;
        this.nickName = nextNickName;
        updatedAt = now;
        return true;
    }
}
