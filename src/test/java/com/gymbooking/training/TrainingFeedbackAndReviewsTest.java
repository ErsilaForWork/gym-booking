package com.gymbooking.training;

import com.gymbooking.GymBookingApplication;
import com.gymbooking.auth.config.JwtCookie;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "GYM_BOOKING_TEST_DB_URL", matches = "jdbc:postgresql:.+")
class TrainingFeedbackAndReviewsTest {
    private static final Instant END = Instant.parse("2027-03-01T13:00:00Z");
    private static final String FEEDBACK = """
            {"rating":4,"positiveText":"  Good pace  ","improvementText":"   "}
            """;
    private static final String REVIEW = """
            {"rating":5,"text":"  Great trainer  "}
            """;
    private static final String URL = System.getenv("GYM_BOOKING_TEST_DB_URL");
    private static final String USER = System.getenv().getOrDefault("GYM_BOOKING_TEST_DB_USER", "postgres");
    private static final String PASSWORD = System.getenv().getOrDefault("GYM_BOOKING_TEST_DB_PASSWORD", "");
    private static final String SCHEMA = "gym_booking_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final MutableClock CLOCK = new MutableClock();

    private static ConfigurableApplicationContext context;
    private static JdbcTemplate db;
    private static ObjectMapper json;
    private static JwtCookie jwt;
    private static String baseUrl;
    private static long admin;

    private long trainer;
    private long otherTrainer;
    private long student;
    private long otherStudent;
    private long unverified;

    @BeforeAll
    static void startApp() throws SQLException {
        sql("CREATE SCHEMA " + SCHEMA);
        String isolatedUrl = URL + (URL.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA;
        SpringApplication app = new SpringApplication(GymBookingApplication.class);
        app.addInitializers(application -> {
            var beans = (GenericApplicationContext) application;
            beans.registerBean("testClock", Clock.class, () -> CLOCK, definition -> definition.setPrimary(true));
            beans.registerBean("testMailSender", JavaMailSender.class, () -> new JavaMailSenderImpl() {
                @Override
                public void send(MimeMessage message) {
                    // Keep registration tests local to this application.
                }
            });
        });
        context = app.run("--server.address=127.0.0.1", "--server.port=0", "--spring.config.location=classpath:/",
                "--spring.datasource.url=" + isolatedUrl, "--spring.datasource.username=" + USER,
                "--spring.datasource.password=" + PASSWORD, "--spring.flyway.default-schema=" + SCHEMA,
                "--app.jwt-secret=integration-test-cookie-secret-at-least-32-bytes",
                "--SENDING_EMAIL=test@example.test", "--EMAIL_PASSWORD=unused",
                "--spring.main.banner-mode=off");
        db = context.getBean(JdbcTemplate.class);
        json = context.getBean(ObjectMapper.class);
        jwt = context.getBean(JwtCookie.class);
        baseUrl = "http://127.0.0.1:" + context.getEnvironment().getRequiredProperty("local.server.port") + "/api/v1";
        admin = db.queryForObject("SELECT id FROM users WHERE role = 'ROLE_ADMIN'", Long.class);
        assertTrue(db.queryForObject("SELECT success FROM flyway_schema_history WHERE version = '3'", Boolean.class));
    }

    @AfterAll
    static void stopApp() throws SQLException {
        if (context != null) {
            context.close();
        }
        sql("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
        HTTP.close();
    }

    @BeforeEach
    void setUp() {
        CLOCK.instant = END;
        trainer = user("TRAINER", true);
        otherTrainer = user("TRAINER", true);
        student = user("STUDENT", true);
        otherStudent = user("STUDENT", true);
        unverified = user("STUDENT", false);
    }

    @Test
    void completesAtEndTimeAndKeepsBookingsAndTimestampOnRetry() throws Exception {
        long training = training("OPEN", 1);
        String path = "/trainings/" + training;
        booking(training, student, "CONFIRMED");
        CLOCK.instant = END.minusNanos(1_000);

        error("PATCH", path + "/complete", null, null, 401, "AUTHENTICATION_REQUIRED");
        error("PATCH", path + "/complete", unverified, null, 403, "EMAIL_NOT_VERIFIED");
        error("PATCH", path + "/complete", student, null, 403, "ACCESS_DENIED");
        error("PATCH", path + "/complete", otherTrainer, null, 403, "ACCESS_DENIED");
        error("PATCH", path + "/complete", trainer, null, 409, "TRAINING_NOT_COMPLETABLE");
        assertEquals("OPEN", request("GET", path, student, null, 200).get("status").asText());

        CLOCK.instant = END;
        JsonNode completed = request("PATCH", path + "/complete", trainer, null, 200);
        assertEquals("COMPLETED", completed.get("status").asText());
        assertEquals(END, Instant.parse(completed.get("updatedAt").asText()));
        assertEquals(1, completed.get("bookedCount").asInt());
        CLOCK.instant = END.plusSeconds(5);
        assertEquals(completed, request("PATCH", path + "/complete", admin, null, 200));
        assertEquals(completed, request("GET", path, student, null, 200));
        JsonNode booking = request("GET", "/bookings/my", student, null, 200).get("items").get(0);
        assertEquals("CONFIRMED", booking.get("status").asText());
        assertEquals(completed, booking.get("training"));
        error("PATCH", path + "/cancel", trainer, null, 409, "TRAINING_NOT_CANCELLABLE");
        error("PATCH", "/trainings/" + training("CANCELLED", 0) + "/complete", admin, null, 409,
                "TRAINING_NOT_COMPLETABLE");
        error("PATCH", "/trainings/999999/complete", admin, null, 404, "NOT_FOUND");
    }

    @Test
    void keepsPastUnconfirmedTrainingsOpenInDetailsAndPersonalLists() throws Exception {
        long past = training("OPEN", 1);
        booking(past, student, "CONFIRMED");
        String path = "/trainings/" + past;
        assertEquals("OPEN", request("GET", path, student, null, 200).get("status").asText());
        assertEquals("OPEN", request("GET", "/trainings/my-published", trainer, null, 200)
                .get("items").get(0).get("status").asText());
        JsonNode booking = request("GET", "/bookings/my", student, null, 200).get("items").get(0);
        assertEquals("OPEN", booking.get("training").get("status").asText());
        assertFalse(containsTraining(request("GET", "/trainings?status=OPEN", student, null, 200), past));
        assertFalse(containsTraining(request("GET", "/trainings?status=COMPLETED", student, null, 200), past));
        error("POST", path + "/bookings", otherStudent, null, 409, "TRAINING_NOT_BOOKABLE");
        error("DELETE", "/bookings/" + booking.get("id").asLong(), student, null, 409, "BOOKING_NOT_CANCELLABLE");
        error("PATCH", path + "/cancel", admin, null, 409, "TRAINING_NOT_CANCELLABLE");
        request("PATCH", path + "/complete", admin, null, 200);
        assertTrue(containsTraining(request("GET", "/trainings?status=COMPLETED", student, null, 200), past));
    }

    @Test
    void protectsPrivateFeedbackAndSupportsAuthorCrud() throws Exception {
        long training = training("OPEN", 2);
        long anotherConfirmed = user("STUDENT", true);
        booking(training, student, "CONFIRMED");
        booking(training, otherStudent, "CANCELLED");
        booking(training, anotherConfirmed, "CONFIRMED");
        String path = "/trainings/" + training;
        String feedbacks = path + "/feedbacks";
        String mine = feedbacks + "/my";

        error("GET", feedbacks, null, null, 401, "AUTHENTICATION_REQUIRED");
        error("POST", feedbacks, unverified, FEEDBACK, 403, "EMAIL_NOT_VERIFIED");
        error("POST", feedbacks, trainer, FEEDBACK, 403, "ACCESS_DENIED");
        error("POST", feedbacks, student, FEEDBACK, 409, "TRAINING_NOT_COMPLETED");
        request("PATCH", path + "/complete", trainer, null, 200);
        error("POST", feedbacks, otherStudent, FEEDBACK, 403, "CONFIRMED_BOOKING_REQUIRED");
        error("POST", feedbacks, user("STUDENT", true), FEEDBACK, 403, "CONFIRMED_BOOKING_REQUIRED");

        JsonNode created = request("POST", feedbacks, student, FEEDBACK, 201);
        assertEquals("Good pace", created.get("positiveText").asText());
        assertTrue(created.get("improvementText").isNull());
        assertEquals(training, created.get("trainingId").asLong());
        assertAuthor(created, student);
        assertEquals(created, request("GET", mine, student, null, 200));
        error("GET", mine, otherStudent, null, 404, "NOT_FOUND");
        error("GET", feedbacks, student, null, 403, "ACCESS_DENIED");
        error("GET", feedbacks, otherTrainer, null, 403, "ACCESS_DENIED");
        error("PATCH", mine, trainer, FEEDBACK, 403, "ACCESS_DENIED");
        error("DELETE", mine, admin, null, 403, "ACCESS_DENIED");
        assertEquals(created, request("GET", feedbacks, trainer, null, 200).get("items").get(0));
        assertEquals(1, request("GET", feedbacks, admin, null, 200).get("total").asLong());
        JsonNode newest = request("POST", feedbacks, anotherConfirmed, FEEDBACK, 201);
        assertEquals(newest, request("GET", feedbacks + "?size=1", trainer, null, 200).get("items").get(0));
        assertEquals(created, request("GET", feedbacks + "?size=1&page=1", admin, null, 200).get("items").get(0));

        CLOCK.instant = END.plus(Duration.ofDays(100));
        JsonNode updated = request("PATCH", mine, student, """
                {"rating":3,"improvementText":"  More breaks  "}
                """, 200);
        assertEquals(3, updated.get("rating").asInt());
        assertEquals(created.get("createdAt"), updated.get("createdAt"));
        assertEquals(CLOCK.instant, Instant.parse(updated.get("updatedAt").asText()));
        assertTrue(updated.get("positiveText").isNull());
        assertEquals("More breaks", updated.get("improvementText").asText());
        assertAuthor(updated, student);
        request("DELETE", mine, student, null, 204);
        error("PATCH", mine, student, FEEDBACK, 404, "NOT_FOUND");
        error("DELETE", mine, student, null, 404, "NOT_FOUND");
        assertNotEquals(created.get("id"), request("POST", feedbacks, student, FEEDBACK, 201).get("id"));
    }

    @Test
    void reviewsRequireConfirmedRolesAndRatingUpdatesAfterEachWrite() throws Exception {
        String root = "/trainers/" + trainer;
        String reviews = root + "/reviews";
        String mine = reviews + "/my";
        String rating = root + "/rating";
        assertRating(rating, null, 0);
        error("GET", reviews, null, null, 401, "AUTHENTICATION_REQUIRED");
        error("GET", rating, null, null, 401, "AUTHENTICATION_REQUIRED");
        error("GET", reviews, unverified, null, 403, "EMAIL_NOT_VERIFIED");
        error("POST", reviews, otherTrainer, REVIEW, 403, "ACCESS_DENIED");
        error("DELETE", mine, admin, null, 403, "ACCESS_DENIED");

        for (long badTrainer : List.of(999999L, user("TRAINER", false), student, admin)) {
            String badRoot = "/trainers/" + badTrainer;
            error("GET", badRoot + "/rating", student, null, 404, "NOT_FOUND");
            error("GET", badRoot + "/reviews", admin, null, 404, "NOT_FOUND");
            error("POST", badRoot + "/reviews", student, REVIEW, 404, "NOT_FOUND");
            error("GET", badRoot + "/reviews/my", student, null, 404, "NOT_FOUND");
            error("PATCH", badRoot + "/reviews/my", student, REVIEW, 404, "NOT_FOUND");
            error("DELETE", badRoot + "/reviews/my", student, null, 404, "NOT_FOUND");
        }

        JsonNode first = request("POST", reviews, student, REVIEW, 201);
        assertAuthor(first, student);
        assertEquals("Great trainer", first.get("text").asText());
        assertEquals(trainer, first.get("trainerId").asLong());
        assertEquals(first, request("GET", mine, student, null, 200));
        error("GET", mine, otherStudent, null, 404, "NOT_FOUND");
        error("DELETE", mine, otherStudent, null, 404, "NOT_FOUND");
        assertRating(rating, "5.00", 1);

        JsonNode second = request("POST", reviews, otherStudent, review(4), 201);
        assertRating(rating, "4.50", 2);
        JsonNode latest = request("GET", reviews + "?size=1", otherTrainer, null, 200);
        assertEquals(2, latest.get("total").asInt());
        assertEquals(second, latest.get("items").get(0));
        assertEquals(first, request("GET", reviews + "?size=1&page=1", admin, null, 200).get("items").get(0));
        for (int i = 0; i < 6; i++) {
            request("POST", reviews, user("STUDENT", true), review(4), 201);
        }
        assertRating(rating, "4.13", 8);

        CLOCK.instant = END.plusSeconds(60);
        JsonNode updated = request("PATCH", mine, student, review(2), 200);
        assertEquals(first.get("id"), updated.get("id"));
        assertEquals(first.get("createdAt"), updated.get("createdAt"));
        assertNotEquals(first.get("updatedAt"), updated.get("updatedAt"));
        assertRating(rating, "3.75", 8);
        request("DELETE", mine, student, null, 204);
        assertRating(rating, "4.00", 7);
        error("PATCH", mine, student, REVIEW, 404, "NOT_FOUND");
        assertNotEquals(first.get("id"), request("POST", reviews, student, REVIEW, 201).get("id"));
    }

    @Test
    void concurrentPostsReturnOneCreatedAndOneDatabaseConflictPerResource() throws Exception {
        long training = training("COMPLETED", 1);
        booking(training, student, "CONFIRMED");
        String feedbacks = "/trainings/" + training + "/feedbacks";
        duplicate(feedbacks, FEEDBACK, "TRAINING_FEEDBACK_ALREADY_EXISTS");
        assertEquals(1, request("GET", feedbacks, trainer, null, 200).get("total").asInt());

        String reviews = "/trainers/" + trainer + "/reviews";
        duplicate(reviews, REVIEW, "TRAINER_REVIEW_ALREADY_EXISTS");
        assertEquals(1, request("GET", reviews, trainer, null, 200).get("total").asInt());
    }

    @Test
    void trainingDeletionCascadesToFeedbackAndLeavesReviewAndRatingIntact() throws Exception {
        long training = training("COMPLETED", 1);
        booking(training, student, "CONFIRMED");
        String feedbacks = "/trainings/" + training + "/feedbacks";
        String reviews = "/trainers/" + trainer + "/reviews";
        String rating = "/trainers/" + trainer + "/rating";
        request("POST", feedbacks, student, FEEDBACK, 201);
        JsonNode review = request("POST", reviews, student, REVIEW, 201);
        assertRating(rating, "5.00", 1);
        var patch = HTTP.sendAsync(build("PATCH", feedbacks + "/my", student, FEEDBACK),
                HttpResponse.BodyHandlers.ofString());
        request("DELETE", "/admin/trainings/" + training, admin, null, 204);
        int patchStatus = patch.get(20, TimeUnit.SECONDS).statusCode();
        assertTrue(patchStatus == 200 || patchStatus == 404);
        assertEquals(0L, db.queryForObject("SELECT count(*) FROM training_feedbacks WHERE training_id = ?",
                Long.class, training));
        assertEquals(0L, db.queryForObject("SELECT count(*) FROM bookings WHERE training_id = ?", Long.class, training));
        error("GET", feedbacks, admin, null, 404, "NOT_FOUND");
        error("PATCH", feedbacks + "/my", student, FEEDBACK, 404, "NOT_FOUND");
        assertEquals(review, request("GET", reviews + "/my", student, null, 200));
        assertRating(rating, "5.00", 1);
    }

    @Test
    void apiAndPostgresValidateRatingsAndText() throws Exception {
        long training = training("COMPLETED", 1);
        booking(training, student, "CONFIRMED");
        String feedbacks = "/trainings/" + training + "/feedbacks";
        String reviews = "/trainers/" + trainer + "/reviews";
        for (String body : List.of("{}", "{\"rating\":null}", "{\"rating\":0}", "{\"rating\":6}",
                "{\"rating\":1.0}", "{\"rating\":\"4\"}", "{\"rating\":true}",
                "{\"rating\":4,\"positiveText\":42}", "{\"rating\":4,\"positiveText\":\"\\u0000\"}")) {
            error("POST", feedbacks, student, body, 400, "VALIDATION_FAILED");
        }
        for (String body : List.of("{}", "{\"rating\":4}", "{\"rating\":4,\"text\":null}",
                "{\"rating\":4,\"text\":\"\\t\\u2003\"}", "{\"rating\":4,\"text\":42}",
                "{\"rating\":\"4\",\"text\":\"Good\"}", "{\"rating\":4,\"text\":\"\\u0000\"}")) {
            error("POST", reviews, student, body, 400, "VALIDATION_FAILED");
        }
        String longText = "📋".repeat(2001);
        error("POST", feedbacks, student, json.writeValueAsString(Map.of("rating", 4, "improvementText", longText)),
                400, "VALIDATION_FAILED");
        error("POST", reviews, student, json.writeValueAsString(Map.of("rating", 4, "text", longText)),
                400, "VALIDATION_FAILED");
        request("POST", reviews, student,
                json.writeValueAsString(Map.of("rating", 4, "text", "📋".repeat(2000))), 201);

        String feedbackInsert = "INSERT INTO " + SCHEMA + ".training_feedbacks "
                + "(training_id, student_id, rating, positive_text, improvement_text, created_at, updated_at) VALUES ";
        String reviewInsert = "INSERT INTO " + SCHEMA + ".trainer_reviews "
                + "(trainer_id, student_id, rating, text, created_at, updated_at) VALUES ";
        String times = ", now(), now())";
        sqlState("23514", feedbackInsert + "(" + training + "," + student + ",6,NULL,NULL" + times);
        sqlState("23502", feedbackInsert + "(" + training + "," + student + ",NULL,NULL,NULL" + times);
        sqlState("23514", feedbackInsert + "(" + training + "," + student + ",4,repeat('x',2001),NULL" + times);
        sqlState("23514", feedbackInsert + "(" + training + "," + student + ",4,NULL,repeat('x',2001)" + times);
        sqlState("23503", feedbackInsert + "(999999," + student + ",4,NULL,NULL" + times);
        sqlState("23514", reviewInsert + "(" + trainer + "," + otherStudent + ",0,'Valid'" + times);
        sqlState("23502", reviewInsert + "(" + trainer + "," + otherStudent + ",4,NULL" + times);
        sqlState("23514", reviewInsert + "(" + trainer + "," + otherStudent + ",4,chr(9)||chr(8195)" + times);
        sqlState("23514", reviewInsert + "(" + trainer + "," + otherStudent + ",4,repeat('x',2001)" + times);
        sqlState("23514", reviewInsert + "(" + trainer + "," + trainer + ",4,'Self review'" + times);
        sqlState("23503", reviewInsert + "(999999," + otherStudent + ",4,'Valid'" + times);
    }

    @Test
    void profileRenameIsCaseSensitiveAndUpdatesExistingAttendeesAndReviewAuthors() throws Exception {
        String profile = "/auth/me";
        long training = training("COMPLETED", 1);
        booking(training, student, "CONFIRMED");
        String reviews = "/trainers/" + trainer + "/reviews";
        request("POST", reviews, student, REVIEW, 201);

        request("PATCH", profile, student, "{\"nickName\":\"Ersultan\"}", 200);
        request("PATCH", profile, otherStudent, "{\"nickName\":\"ersultan\"}", 200);
        JsonNode before = request("GET", profile, student, null, 200);
        CLOCK.instant = END.plusSeconds(5);
        error("PATCH", profile, student, """
                {"firstName":"Әлихан","nickName":"ersultan"}
                """, 409, "NICKNAME_ALREADY_TAKEN");
        assertEquals(before, request("GET", profile, student, null, 200));

        JsonNode updated = request("PATCH", profile, student, """
                {"firstName":"Ерсұлтан","nickName":"Renamed_"}
                """, 200);
        assertEquals(student, updated.path("id").longValue());
        assertEquals(CLOCK.instant(), Instant.parse(updated.path("updatedAt").stringValue()));
        assertEquals(updated, request("GET", profile, student, null, 200));
        request("PATCH", profile, otherStudent, "{\"nickName\":\"Ersultan\"}", 200);

        var attendee = request("GET", "/trainings/" + training + "/attendees", trainer, null, 200)
                .path("items").get(0);
        assertEquals(student, attendee.path("studentId").longValue());
        assertEquals("Ерсұлтан", attendee.path("firstName").stringValue());
        assertEquals("Renamed_", attendee.path("nickName").stringValue());
        var author = request("GET", reviews, trainer, null, 200).path("items").get(0).path("author");
        assertEquals(student, author.path("id").longValue());
        assertEquals("Ерсұлтан", author.path("firstName").stringValue());
        assertEquals("Renamed_", author.path("nickName").stringValue());
    }

    @Test
    void registrationAndRenameCompeteForOneNickname() throws Exception {
        JsonNode before = request("GET", "/auth/me", student, null, 200);
        var rename = HTTP.sendAsync(build("PATCH", "/auth/me", student, """
                {"lastName":"Серік","nickName":"RaceNickname"}
                """), HttpResponse.BodyHandlers.ofString());
        var register = HTTP.sendAsync(build("POST", "/auth/register", null, """
                {"email":"profile-race@example.test","password":"R8!mK2$vN","firstName":"Alex",
                 "lastName":"Smith","nickName":"RaceNickname","role":"STUDENT"}
                """), HttpResponse.BodyHandlers.ofString());

        var patchResult = rename.get(20, TimeUnit.SECONDS);
        var registerResult = register.get(20, TimeUnit.SECONDS);
        if (patchResult.statusCode() == 200) {
            assertEquals(409, registerResult.statusCode());
            assertEquals("NICKNAME_ALREADY_TAKEN", json.readTree(registerResult.body()).path("code").stringValue());
            assertEquals("RaceNickname", request("GET", "/auth/me", student, null, 200).path("nickName").stringValue());
        } else {
            assertEquals(201, registerResult.statusCode());
            assertEquals(409, patchResult.statusCode());
            assertEquals("NICKNAME_ALREADY_TAKEN", json.readTree(patchResult.body()).path("code").stringValue());
            assertEquals(before, request("GET", "/auth/me", student, null, 200));
        }
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM users WHERE nick_name = 'RaceNickname'", Integer.class));
    }

    @Test
    void concurrentProfilePatchesRetainChangesToDifferentFields() throws Exception {
        var first = HTTP.sendAsync(build("PATCH", "/auth/me", student, """
                {"firstName":"Әлихан"}
                """), HttpResponse.BodyHandlers.discarding());
        var second = HTTP.sendAsync(build("PATCH", "/auth/me", student, """
                {"lastName":"Серік"}
                """), HttpResponse.BodyHandlers.discarding());
        assertEquals(200, first.get(20, TimeUnit.SECONDS).statusCode());
        assertEquals(200, second.get(20, TimeUnit.SECONDS).statusCode());
        var profile = request("GET", "/auth/me", student, null, 200);
        assertEquals("Әлихан", profile.path("firstName").stringValue());
        assertEquals("Серік", profile.path("lastName").stringValue());
    }

    private static long user(String role, boolean verified) {
        String name = UUID.randomUUID().toString();
        return db.queryForObject("""
                INSERT INTO users (role, is_verified, email, password_hash, first_name, last_name, nick_name)
                VALUES (?, ?, ?, 'unused', 'First', 'Last', ?) RETURNING id
                """, Long.class, "ROLE_" + role, verified, name + "@example.test", name);
    }

    private long training(String status, int bookedCount) {
        return db.queryForObject("""
                INSERT INTO trainings (trainer_id, title, location, start_time, end_time, max_capacity, booked_count,
                                       status, created_at, updated_at)
                VALUES (?, 'Strength', 'Gym', ?, ?, 10, ?, ?, ?, ?) RETURNING id
                """, Long.class, trainer, Timestamp.from(END.minusSeconds(3600)), Timestamp.from(END), bookedCount,
                status, Timestamp.from(END.minusSeconds(7200)), Timestamp.from(END.minusSeconds(7200)));
    }

    private static void booking(long training, long student, String status) {
        db.update("INSERT INTO bookings (training_id, student_id, status) VALUES (?, ?, ?)", training, student, status);
    }

    private static boolean containsTraining(JsonNode page, long id) {
        for (JsonNode item : page.get("items")) {
            if (item.get("id").asLong() == id) {
                return true;
            }
        }
        return false;
    }

    private static void assertAuthor(JsonNode model, long authorId) {
        JsonNode author = model.get("author");
        assertEquals(4, author.size());
        assertEquals(authorId, author.get("id").asLong());
        assertEquals("First", author.get("firstName").asText());
        assertEquals("Last", author.get("lastName").asText());
        assertTrue(author.get("nickName").isString());
    }

    private void assertRating(String path, String average, long count) throws Exception {
        JsonNode rating = request("GET", path, admin, null, 200);
        assertEquals(trainer, rating.get("trainerId").asLong());
        assertEquals(count, rating.get("reviewCount").asLong());
        if (average == null) {
            assertTrue(rating.get("averageRating").isNull());
        } else {
            assertEquals(0, new BigDecimal(average).compareTo(rating.get("averageRating").decimalValue()));
        }
    }

    private static String review(int rating) {
        return "{\"rating\":" + rating + ",\"text\":\"Training was useful\"}";
    }

    private void duplicate(String path, String body, String code) throws Exception {
        HttpRequest post = build("POST", path, student, body);
        var first = HTTP.sendAsync(post, HttpResponse.BodyHandlers.ofString());
        var second = HTTP.sendAsync(post, HttpResponse.BodyHandlers.ofString());
        var results = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        assertEquals(List.of(201, 409), results.stream().map(HttpResponse::statusCode).sorted().toList());
        HttpResponse<String> conflict = results.stream().filter(result -> result.statusCode() == 409).findFirst().orElseThrow();
        assertEquals(code, json.readTree(conflict.body()).get("code").asText());
    }

    private static void sqlState(String expected, String statement) {
        assertEquals(expected, assertThrows(SQLException.class, () -> sql(statement)).getSQLState());
    }

    private static void sql(String statement) throws SQLException {
        try (var connection = DriverManager.getConnection(URL, USER, PASSWORD);
             var command = connection.createStatement()) {
            command.execute(statement);
        }
    }

    private static void error(String method, String path, Long actor, String body, int expected, String code) throws Exception {
        assertEquals(code, request(method, path, actor, body, expected).get("code").asText());
    }

    private static JsonNode request(String method, String path, Long actor, String body, int expected) throws Exception {
        HttpResponse<String> response = HTTP.send(build(method, path, actor, body), HttpResponse.BodyHandlers.ofString());
        assertEquals(expected, response.statusCode(), () -> method + " " + path + " returned " + response.body());
        if (expected == 204) {
            assertEquals("", response.body());
            return null;
        }
        return json.readTree(response.body());
    }

    private static HttpRequest build(String method, String path, Long actor, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json");
        if (actor != null) {
            request.header("Cookie", "jwt_token=" + jwt.issue(actor).getValue());
        }
        if (body == null) {
            return request.method(method, HttpRequest.BodyPublishers.noBody()).build();
        }
        return request.header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private static final class MutableClock extends Clock {
        private volatile Instant instant = END;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
