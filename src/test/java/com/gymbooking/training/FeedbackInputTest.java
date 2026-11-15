package com.gymbooking.training;

import com.gymbooking.training.dto.TrainerReviewRequest;
import com.gymbooking.training.dto.TrainingFeedbackRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedbackInputTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void rejectsCoercedRatingsAndNonTextValues() {
        assertThrows(MismatchedInputException.class, () -> json.readValue("""
                {"rating":"4","positiveText":"Good"}
                """, TrainingFeedbackRequest.class));
        assertThrows(MismatchedInputException.class, () -> json.readValue("""
                {"rating":4.0,"text":"Good"}
                """, TrainerReviewRequest.class));
        assertThrows(MismatchedInputException.class, () -> json.readValue("""
                {"rating":4,"text":123}
                """, TrainerReviewRequest.class));
    }

    @Test
    void stripsWhitespaceAndClearsOmittedOrBlankFeedback() {
        var feedback = json.readValue("""
                {"rating":3,"positiveText":"  Good pace  ","improvementText":"\\t\\u2003"}
                """, TrainingFeedbackRequest.class);
        assertEquals(3, feedback.rating());
        assertEquals("Good pace", feedback.positiveText());
        assertNull(feedback.improvementText());
        assertNull(json.readValue("{\"rating\":3}", TrainingFeedbackRequest.class).positiveText());
        assertNull(json.readValue("{\"rating\":3,\"positiveText\":null}", TrainingFeedbackRequest.class).positiveText());
    }

    @Test
    void validatesUnicodeLengthRatingAndRequiredReviewText() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            String limit = "📋".repeat(2000);
            assertTrue(validator.validate(new TrainerReviewRequest(5, limit)).isEmpty());
            assertEquals(1, validator.validate(new TrainerReviewRequest(5, limit + "x")).size());
            assertEquals(1, validator.validate(new TrainerReviewRequest(0, "Good")).size());
            assertEquals(1, validator.validate(json.readValue("""
                    {"rating":3,"text":"\\t\\u2003"}
                    """, TrainerReviewRequest.class)).size());
            assertEquals(1, validator.validate(json.readValue("""
                    {"rating":3,"positiveText":"\\u0000"}
                    """, TrainingFeedbackRequest.class)).size());
            assertEquals(1, validator.validate(json.readValue("""
                    {"rating":3,"positiveText":"\\uD800"}
                    """, TrainingFeedbackRequest.class)).size());
        }
    }
}
