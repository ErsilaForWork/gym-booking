package com.gymbooking.auth;

import com.gymbooking.common.Api;
import com.gymbooking.common.Database;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static com.gymbooking.common.Database.instant;
import static com.gymbooking.common.Database.utc;

@Repository
public class UserRepository {
    private static final String COLUMNS = """
            id, email, first_name, last_name, nick_name, role, is_verified, created_at, updated_at
            """;

    private static final RowMapper<User> USER = (row, index) -> new User(
            row.getLong("id"), row.getString("email"), row.getString("first_name"),
            row.getString("last_name"), row.getString("nick_name"),
            User.Role.valueOf(row.getString("role").substring("ROLE_".length())),
            row.getBoolean("is_verified"), instant(row, "created_at"), instant(row, "updated_at"));

    private final JdbcClient jdbc;
    private final Database database;

    public UserRepository(JdbcClient jdbc, Database database) {
        this.jdbc = jdbc;
        this.database = database;
    }

    Optional<User> insert(String email, String hash, AuthController.Registration registration) {
        return jdbc.sql("""
                INSERT INTO users (email, password_hash, first_name, last_name, nick_name, role)
                VALUES (:email, :hash, :first, :last, :nick, :role)
                ON CONFLICT (email) DO NOTHING RETURNING
                """ + COLUMNS)
                .param("email", email).param("hash", hash)
                .param("first", registration.firstName().strip()).param("last", registration.lastName().strip())
                .param("nick", registration.nickName().strip()).param("role", registration.role().authority())
                .query(USER).optional();
    }

    public Optional<User> find(long id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE id = :id")
                .param("id", id).query(USER).optional();
    }

    Optional<Credentials> credentials(String email) {
        return jdbc.sql("SELECT " + COLUMNS + ", password_hash FROM users WHERE email = :email")
                .param("email", email).query((row, index) ->
                        new Credentials(USER.mapRow(row, index), row.getString("password_hash"))).optional();
    }

    Optional<User> lockByEmail(String email) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE email = :email FOR UPDATE")
                .param("email", email).query(USER).optional();
    }

    Optional<Long> verificationUser(String hash) {
        return jdbc.sql("SELECT user_id FROM email_verifications WHERE token = :token")
                .param("token", hash).query(Long.class).optional();
    }

    void lockById(long id) {
        jdbc.sql("SELECT id FROM users WHERE id = :id FOR UPDATE")
                .param("id", id).query(Long.class).optional();
    }

    Optional<Instant> verificationCreatedAt(long userId) {
        return jdbc.sql("SELECT created_at FROM email_verifications WHERE user_id = :id")
                .param("id", userId).query((row, index) -> instant(row, "created_at")).optional();
    }

    void replaceVerification(long userId, String hash, Instant created, Instant expires) {
        jdbc.sql("""
                INSERT INTO email_verifications (user_id, token, created_at, expires_at)
                VALUES (:id, :token, :created, :expires)
                ON CONFLICT (user_id) DO UPDATE SET token = EXCLUDED.token,
                    created_at = EXCLUDED.created_at, expires_at = EXCLUDED.expires_at
                """).param("id", userId).param("token", hash).param("created", utc(created))
                .param("expires", utc(expires)).update();
    }

    boolean consumeVerification(long userId, String hash, Instant now) {
        return jdbc.sql("""
                DELETE FROM email_verifications WHERE user_id = :id AND token = :token AND expires_at > :now
                """).param("id", userId).param("token", hash).param("now", utc(now)).update() == 1;
    }

    void markVerified(long userId, Instant now) {
        jdbc.sql("UPDATE users SET is_verified = TRUE, updated_at = :now WHERE id = :id")
                .param("id", userId).param("now", utc(now)).update();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Api.Page<User> page(Api.PageRequest request) {
        return database.page(COLUMNS, "FROM users", "id", Map.of(), request, USER);
    }

    record Credentials(User user, String hash) {}
}
