package com.gymbooking.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
public class CreateTrainingRequest {
    @NotBlank
    @Size(max = 150)
    private String title;

    @Size(max = 10_000)
    private String description;

    @NotBlank
    @Size(max = 255)
    private String location;

    @NotNull
    private OffsetDateTime startTime;

    @NotNull
    private OffsetDateTime endTime;

    @NotNull
    @Positive
    private Integer maxCapacity;

    public void setTitle(String title) {
        this.title = title == null ? null : title.strip();
    }

    public void setLocation(String location) {
        this.location = location == null ? null : location.strip();
    }
}
