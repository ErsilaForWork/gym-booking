package com.gymbooking.seed;

import com.gymbooking.auth.dto.RegistrationRequest;
import com.gymbooking.auth.service.PasswordPolicyValidator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** Resource/credential unit checks only: no application context, JDBC or migrations are run. */
class DemoSeedResourcesTest {
    private static final String MIGRATION = "seed/V11__seed_demo_data.sql";
    private static final String PASSWORD = "Fit!8rK2mP";

    @Test
    void demoDataIsOptInAndKeepsTheExistingSchemaMigrations() {
        Properties defaults = yaml("application.yml");
        assertFalse(defaults.getProperty("spring.flyway.locations", "").contains("seed"));
        Properties demo = yaml("application-demo.yml");
        assertEquals("classpath:db/migration", demo.getProperty("spring.flyway.locations[0]"));
        assertEquals("classpath:seed", demo.getProperty("spring.flyway.locations[1]"));
        assertTrue(new ClassPathResource("db/migration/V10__secure_legacy_admin_bootstrap.sql").exists());
    }

    @Test
    void rootSeedSqlIsAvailableOnTheRuntimeClasspathWithoutNodeOrExternalFiles() throws Exception {
        assertEquals(Files.readString(Path.of(MIGRATION)), migration());
        assertFalse(new ClassPathResource("seed/demo-seed.mjs").exists());
    }

    @Test
    void allFifteenDocumentedAccountsHaveValidUniqueProfilesAndThePublishedPassword() throws Exception {
        String sql = migration();
        var accountsLiteral = Pattern.compile("\\$users\\$(.*?)\\$users\\$", Pattern.DOTALL).matcher(sql);
        assertTrue(accountsLiteral.find(), "The migration must declare its demo users explicitly");
        JsonNode accounts = new ObjectMapper().readTree(accountsLiteral.group(1));
        assertEquals(15, accounts.size());
        Set<String> emails = new HashSet<>();
        Set<String> nicknames = new HashSet<>();
        int trainers = 0;
        int students = 0;
        String readme = Files.readString(Path.of("README.md"));
        for (JsonNode account : accounts) {
            String email = account.get("email").asText();
            assertTrue(emails.add(email));
            assertTrue(email.matches("[a-z]+\\.[a-z]+@demo\\.gym\\.test"));
            assertTrue(readme.contains(email), "Missing documented login: " + email);
            RegistrationRequest request = new RegistrationRequest();
            request.setFirstName(account.get("firstName").asText());
            request.setLastName(account.get("lastName").asText());
            request.setNickName(account.get("nickName").asText());
            assertDoesNotThrow(request::validatedProfile);
            assertTrue(nicknames.add(request.getNickName()));
            switch (account.get("role").asText()) {
                case "ROLE_TRAINER" -> trainers++;
                case "ROLE_STUDENT" -> students++;
                default -> fail("The seed must not create administrators");
            }
        }
        assertEquals(7, trainers);
        assertEquals(8, students);
        assertDoesNotThrow(() -> PasswordPolicyValidator.validate(PASSWORD));
        assertTrue(readme.contains(PASSWORD));
        var hash = Pattern.compile("demo_password_hash CONSTANT TEXT := '([^']+)'").matcher(sql);
        assertTrue(hash.find());
        assertTrue(new BCryptPasswordEncoder().matches(PASSWORD, hash.group(1)));
        assertFalse(sql.contains(PASSWORD), "Only the hash belongs in the SQL migration");
    }

    private static String migration() throws Exception {
        try (var stream = new ClassPathResource(MIGRATION).getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Properties yaml(String name) {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource(name));
        return factory.getObject();
    }
}
