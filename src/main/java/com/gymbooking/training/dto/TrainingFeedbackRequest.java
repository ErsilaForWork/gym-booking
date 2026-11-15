package com.gymbooking.training.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

public record TrainingFeedbackRequest(
        @NotNull @Min(1) @Max(5) @JsonDeserialize(using = FeedbackJson.Rating.class) Integer rating,
        @CodePointLength(max = 2000)
        @Pattern(regexp = "[^\\x00\\p{Cs}]*", message = "must contain valid Unicode text without null characters")
        @JsonDeserialize(using = FeedbackJson.Text.class) String positiveText,
        @CodePointLength(max = 2000)
        @Pattern(regexp = "[^\\x00\\p{Cs}]*", message = "must contain valid Unicode text without null characters")
        @JsonDeserialize(using = FeedbackJson.Text.class) String improvementText
) {
}
