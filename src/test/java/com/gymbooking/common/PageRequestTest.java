package com.gymbooking.common;

import com.gymbooking.common.exception.RequestValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageRequestTest {
    private final PageRequest request = new PageRequest();
    private final Sort sort = Sort.by(Sort.Direction.DESC, "id");

    @Test
    void nullParametersRestoreDefaults() {
        request.setPage(2);
        request.setSize(5);
        request.setPage(null);
        request.setSize(null);

        assertEquals(0, request.getPage());
        assertEquals(20, request.getSize());
    }

    @Test
    void standardPagePreservesSortingAndTotalCount() {
        request.setPage(2);
        request.setSize(3);

        var result = request.read(sort, pageable -> {
            assertEquals(6L, pageable.getOffset());
            assertEquals(sort, pageable.getSort());
            return new PageImpl<>(List.of(12L, 11L, 10L), pageable, 12L);
        });

        assertEquals(new PageResponse<>(List.of(12L, 11L, 10L), 2, 3, 12L), result);
    }

    @Test
    void oversizedOffsetAtTheEndReturnsAnEmptyPage() {
        request.setPage(Integer.MAX_VALUE);
        request.setSize(2);
        long offset = 2L * Integer.MAX_VALUE;

        var result = request.read(sort, pageable -> {
            assertEquals(0, pageable.getPageNumber());
            assertEquals(1, pageable.getPageSize());
            return new PageImpl<>(List.of(12L), pageable, offset);
        });

        assertEquals(new PageResponse<>(List.of(), Integer.MAX_VALUE, 2, offset), result);
    }

    @Test
    void oversizedOffsetWithinResultsIsRejected() {
        request.setPage(Integer.MAX_VALUE);
        request.setSize(2);
        long total = 2L * Integer.MAX_VALUE + 1;

        var error = assertThrows(RequestValidationException.class, () -> request.read(sort,
                pageable -> new PageImpl<>(List.of(12L), pageable, total)));

        assertEquals("VALIDATION_FAILED", error.getCode());
    }
}
