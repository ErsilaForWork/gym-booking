package com.gymbooking.training;

import com.gymbooking.training.dto.AttendanceRequest;
import com.gymbooking.training.model.AttendanceStatus;
import com.gymbooking.training.model.BookingEntity;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class AttendanceInputTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void newBookingsStartUnmarked() {
        assertEquals(AttendanceStatus.NOT_MARKED, BookingEntity.builder().build().getAttendance());
    }

    @Test
    void readsExplicitMarksAndRejectsUnknownValues() {
        assertEquals(AttendanceStatus.PRESENT,
                json.readValue("{\"attendance\":\"PRESENT\"}", AttendanceRequest.class).attendance());
        assertEquals(AttendanceStatus.ABSENT,
                json.readValue("{\"attendance\":\"ABSENT\"}", AttendanceRequest.class).attendance());
        for (String value : new String[]{"present", "UNKNOWN", ""}) {
            assertThrows(MismatchedInputException.class,
                    () -> json.readValue("{\"attendance\":\"" + value + "\"}", AttendanceRequest.class));
        }
    }

    @Test
    void attendanceCannotBeMissingOrNull() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (String body : new String[]{"{}", "{\"attendance\":null}"}) {
                assertFalse(validator.validate(json.readValue(body, AttendanceRequest.class)).isEmpty());
            }
            assertTrue(validator.validate(new AttendanceRequest(AttendanceStatus.PRESENT)).isEmpty());
        }
    }
}
