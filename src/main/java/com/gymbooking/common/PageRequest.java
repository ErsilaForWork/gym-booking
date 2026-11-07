package com.gymbooking.common;

import com.gymbooking.common.exception.RequestValidationException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.function.Function;

@Getter
@NoArgsConstructor
public class PageRequest {
    @Min(0)
    private Integer page = 0;

    @Min(1)
    @Max(100)
    private Integer size = 20;

    public void setPage(Integer page) {
        this.page = page == null ? 0 : page;
    }

    public void setSize(Integer size) {
        this.size = size == null ? 20 : size;
    }

    public <T> PageResponse<T> read(Sort sort, Function<Pageable, Page<T>> fetch) {
        long offset = (long) page * size;
        if (offset > Integer.MAX_VALUE) {
            long total = fetch.apply(org.springframework.data.domain.PageRequest.of(0, 1, sort)).getTotalElements();
            if (offset < total) {
                throw new RequestValidationException("page", "offset exceeds the supported range");
            }
            return new PageResponse<>(List.of(), page, size, total);
        }
        Page<T> result = fetch.apply(org.springframework.data.domain.PageRequest.of(page, size, sort));
        return new PageResponse<>(result.getContent(), page, size, result.getTotalElements());
    }
}
