package com.gymbooking.training.controller;

import com.gymbooking.payment.service.BookingPaymentService;

import com.gymbooking.auth.model.*;
import com.gymbooking.auth.repository.UserRepository;
import com.gymbooking.common.GlobalExceptionHandler;
import com.gymbooking.rewards.service.RewardsService;
import com.gymbooking.training.mapper.*;
import com.gymbooking.training.model.*;
import com.gymbooking.training.repository.*;
import com.gymbooking.training.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockMakers;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpMethod;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.*;
import org.springframework.web.bind.support.WebDataBinderFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

// Standalone controllers and mocked repositories: no application context, database or server.
class TrainingLocalizationTest {
    private static final Instant NOW = Instant.parse("2027-03-01T10:00:00Z");
    private static final List<String> ROUTES = List.of("GET /trainings", "GET /trainings/42",
            "GET /trainings/my-published", "POST /trainings", "PATCH /trainings/42/cancel",
            "PATCH /trainings/42/complete", "POST /trainings/42/bookings", "GET /bookings/my",
            "GET /trainers/8");
    private final JsonMapper json = JsonMapper.builder().build();
    private final TrainingRepository trainings = mock(TrainingRepository.class);
    private final BookingRepository bookings = mock(BookingRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final TrainerReviewRepository reviews = mock(TrainerReviewRepository.class);
    private final RewardsService rewards = mock(RewardsService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private MockMvc mvc;
    private TrainingEntity training;

    @BeforeEach
    void setUp() {
        var mapper = new TrainingMapper();
        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var service = new TrainingService(trainings, bookings, users, mapper, new BookingMapper(mapper), rewards, clock, mock(com.gymbooking.payment.service.BookingPaymentService.class, withSettings().mockMaker(org.mockito.MockMakers.SUBCLASS)));
        var trainers = new TrainerCatalogService(users, reviews, trainings, mapper, new FeedbackMapper(), clock);
        mvc = MockMvcBuilders.standaloneSetup(new TrainingController(service), new BookingController(service),
                        new TrainerCatalogController(trainers))
                .setControllerAdvice(new GlobalExceptionHandler(json))
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    public boolean supportsParameter(MethodParameter p) { return p.getParameterType() == User.class; }
                    public Object resolveArgument(MethodParameter p, ModelAndViewContainer c,
                            NativeWebRequest r, WebDataBinderFactory b) {
                        boolean student = p.getContainingClass() == BookingController.class;
                        return new User(student ? 9 : 8, "user@test.test", "Имя", "Фамилия", "nickname",
                                student ? UserRole.STUDENT : UserRole.TRAINER, true, NOW, NOW);
                    }
                }).build();
        training = TrainingEntity.builder().id(42L).trainerId(8).title("ru title").titleKk("kk title").titleEn("en title")
                .location("ru location").locationKk("kk location").locationEn("en location")
                .description("ru description").descriptionKk("kk description").descriptionEn("en description")
                .startTime(NOW.plusSeconds(3600)).endTime(NOW.plusSeconds(7200)).maxCapacity(10)
                .status(TrainingStatus.OPEN).createdAt(NOW).updatedAt(NOW).build();
        var student = UserEntity.builder().id(9L).build();
        var booking = BookingEntity.builder().id(17L).student(student).training(training)
                .status(BookingStatus.CONFIRMED).createdAt(NOW).updatedAt(NOW).build();
        when(trainings.findById(42L)).thenReturn(Optional.of(training));
        when(trainings.findLockedById(42L)).thenReturn(Optional.of(training));
        when(trainings.catalog(any(), any(), any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(training)));
        when(trainings.findByTrainerId(eq(8L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(training)));
        when(bookings.findByStudentId(eq(9L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(booking)));
        when(users.getReferenceById(9L)).thenReturn(student);
        when(bookings.save(any())).thenAnswer(call -> {
            BookingEntity value = call.getArgument(0);
            ReflectionTestUtils.setField(value, "id", 17L);
            return value;
        });
        when(trainings.save(any())).thenAnswer(call -> {
            TrainingEntity value = call.getArgument(0);
            ReflectionTestUtils.setField(value, "id", 42L);
            return value;
        });
        when(users.findById(8L)).thenReturn(Optional.of(UserEntity.builder().id(8L)
                .role(UserRole.TRAINER).verified(true).firstName("Имя").build()));
        when(reviews.summarize(8)).thenReturn(mock(TrainerReviewRepository.RatingSummary.class));
        when(trainings.findByTrainerIdAndStatusAndStartTimeAfterOrderByStartTimeAsc(8, TrainingStatus.OPEN, NOW))
                .thenReturn(List.of(training));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ru", "kk", "en", "default"})
    void everyCardUsesSelectedLanguage(String lang) throws Exception {
        String selected = lang.equals("default") ? "ru" : lang;
        for (String route : ROUTES) {
            // An already completed training exercises the idempotent completion response.
            if (route.endsWith("/complete")) training.complete(NOW);
            else ReflectionTestUtils.setField(training, "status", TrainingStatus.OPEN);
            var response = call(route, lang.equals("default") ? null : lang, body());
            assertTrue(response.status / 100 == 2, route + ": " + response.body);
            JsonNode card = response.body;
            if (route.equals("GET /trainers/8")) card = card.path("upcomingTrainings").get(0);
            else if (route.equals("GET /bookings/my")) card = card.path("items").get(0).path("training");
            else if (route.startsWith("GET ") && !route.equals("GET /trainings/42")) card = card.path("items").get(0);
            else if (route.endsWith("/bookings")) card = card.path("training");
            assertEquals(selected + " title", card.path("title").asText(), route);
            assertEquals(selected + " location", card.path("location").asText(), route);
            assertEquals(selected + " description", card.path("description").asText(), route);
            assertEquals(42, card.path("id").asLong(), route);
            assertFalse(card.has("titleKk"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "de", "RU", " ru", "kk ", " "})
    void invalidLanguageRejectsEveryRouteBeforeAnyDataAccess(String lang) throws Exception {
        for (String route : ROUTES) assertError(call(route, lang, body()), "lang");
        verifyNoInteractions(trainings, bookings, users, reviews, rewards);
        assertEquals(TrainingStatus.OPEN, training.getStatus());
        assertEquals(0, training.getBookedCount());
        assertEquals(NOW, training.getUpdatedAt());
    }

    @Test
    void allMandatoryVersionsAndNonemptyDescriptionsAreRequiredAtomically() throws Exception {
        for (String field : List.of("title", "location", "description")) {
            for (String lang : List.of("ru", "kk", "en")) {
                for (String value : Arrays.asList(null, "", " \t\u2003")) {
                    var input = body();
                    translations(input, field).put(lang, value);
                    assertError(call("POST /trainings", "kk", input), field + "." + lang);
                }
                var input = body();
                translations(input, field).remove(lang);
                assertError(call("POST /trainings", null, input), field + "." + lang);
            }
        }
        for (String field : List.of("title", "location")) {
            var input = body();
            input.remove(field);
            assertError(call("POST /trainings", null, input), field);
            input.put(field, null);
            assertError(call("POST /trainings", null, input), field);
        }
        verifyNoInteractions(trainings, bookings, users, rewards);
    }

    @Test
    void descriptionCanBeOmittedOrNullAndEqualTranslationsAreAllowed() throws Exception {
        for (boolean omitted : List.of(true, false)) {
            var input = body();
            if (omitted) input.remove("description"); else input.put("description", null);
            input.put("location", Map.of("ru", "Hall", "kk", "Hall", "en", "Hall"));
            var response = call("POST /trainings", "en", input);
            assertEquals(201, response.status);
            assertTrue(response.body.path("description").isNull());
            assertEquals("Hall", response.body.path("location").asText());
        }
        verify(trainings, times(2)).save(argThat(t -> t.getDescription() == null
                && t.getDescriptionKk() == null && t.getDescriptionEn() == null));
    }

    @Test
    void publishingPersistsEveryVersionInOneTrainingAndReadUsesTheSameId() throws Exception {
        var input = body();
        translations(input, "title").put("kk", "  kk title  ");
        var created = call("POST /trainings", "kk", input);
        assertEquals(201, created.status);
        var saved = org.mockito.ArgumentCaptor.forClass(TrainingEntity.class);
        verify(trainings, times(1)).save(saved.capture());
        var entity = saved.getValue();
        assertEquals("ru title", entity.getTitle());
        assertEquals("kk title", entity.getTitleKk());
        assertEquals("en title", entity.getTitleEn());
        assertEquals("ru location", entity.getLocation());
        assertEquals("kk location", entity.getLocationKk());
        assertEquals("en location", entity.getLocationEn());
        assertEquals("ru description", entity.getDescription());
        assertEquals("kk description", entity.getDescriptionKk());
        assertEquals("en description", entity.getDescriptionEn());
        assertEquals(10, entity.getMaxCapacity());
        assertEquals(0, entity.getBookedCount());
        when(trainings.findById(42L)).thenReturn(Optional.of(entity));
        var read = call("GET /trainings/42", "en", null);
        assertEquals(created.body.path("id"), read.body.path("id"));
        assertEquals("en title", read.body.path("title").asText());
        assertEquals(created.body.path("startTime"), read.body.path("startTime"));
        verifyNoInteractions(bookings, rewards);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ru", "kk", "en"})
    void firstCompletionAndRepeatedCancellationReturnSelectedLanguage(String lang) throws Exception {
        ReflectionTestUtils.setField(training, "startTime", NOW.minusSeconds(3600));
        ReflectionTestUtils.setField(training, "endTime", NOW);
        var completed = call("PATCH /trainings/42/complete", lang, null);
        assertEquals(200, completed.status);
        assertEquals("COMPLETED", completed.body.path("status").asText());
        assertEquals(lang + " title", completed.body.path("title").asText());
        verify(rewards).awardAttendance(8L, List.of());
        training.cancel(NOW.minusSeconds(1));
        var cancelled = call("PATCH /trainings/42/cancel", lang, null);
        assertEquals(200, cancelled.status);
        assertEquals("CANCELLED", cancelled.body.path("status").asText());
        assertEquals(lang + " location", cancelled.body.path("location").asText());
        assertEquals(NOW.minusSeconds(1), training.getUpdatedAt());
    }

    @Test
    void emptyTranslationObjectsAndOldScalarFormatAreRejected() throws Exception {
        for (String field : List.of("title", "location", "description")) {
            var input = body();
            input.put(field, Map.of());
            assertError(call("POST /trainings", null, input), field + ".ru");
            input.put(field, "old scalar value");
            assertEquals(400, call("POST /trainings", null, input).status);
        }
        verifyNoInteractions(trainings, bookings, users, rewards);
    }

    @Test
    void lengthLimitsApplyIndependentlyIncludingUnselectedVersions() throws Exception {
        var limits = Map.of("title", 150, "location", 255, "description", 10_000);
        for (var limit : limits.entrySet()) {
            for (String lang : List.of("ru", "kk", "en")) {
                var input = body();
                translations(input, limit.getKey()).put(lang, "x".repeat(limit.getValue() + 1));
                assertError(call("POST /trainings", "ru", input), limit.getKey() + "." + lang);
            }
        }
        verify(trainings, never()).save(any());
        var input = body();
        limits.forEach((field, max) -> input.put(field, Map.of("ru", "x".repeat(max),
                "kk", "x".repeat(max), "en", "x".repeat(max))));
        assertEquals(201, call("POST /trainings", "kk", input).status);
    }

    private Response call(String route, String lang, Map<String, Object> input) throws Exception {
        String[] parts = route.split(" ");
        MockHttpServletRequestBuilder req = request(HttpMethod.valueOf(parts[0]), "/api/v1" + parts[1]);
        if (lang != null) req.param("lang", lang);
        if (route.equals("POST /trainings")) req.contentType("application/json").content(json.writeValueAsString(input));
        var result = mvc.perform(req).andReturn().getResponse();
        return new Response(result.getStatus(), json.readTree(result.getContentAsString()));
    }

    private void assertError(Response response, String field) {
        assertEquals(400, response.status, response.body.toString());
        assertEquals("VALIDATION_FAILED", response.body.path("code").asText());
        assertTrue(response.body.path("fields").has(field), response.body.toString());
    }

    private Map<String, Object> body() {
        var input = new LinkedHashMap<String, Object>();
        for (String field : List.of("title", "location", "description")) {
            var versions = new LinkedHashMap<String, String>();
            for (String lang : List.of("ru", "kk", "en")) versions.put(lang, lang + " " + field);
            input.put(field, versions);
        }
        input.put("startTime", "2027-03-01T11:00:00Z");
        input.put("endTime", "2027-03-01T12:00:00Z");
        input.put("maxCapacity", 10);
        return input;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> translations(Map<String, Object> input, String field) {
        return (Map<String, String>) input.get(field);
    }

    private record Response(int status, JsonNode body) {}
}
