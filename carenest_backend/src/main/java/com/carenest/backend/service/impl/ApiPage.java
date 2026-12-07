package com.carenest.backend.service.impl;

import com.carenest.backend.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

final class ApiPage {
    private ApiPage() {}

    static PageRequest of(int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new BadRequestException();
        }
        return PageRequest.of(page, size, Sort.by("id").descending());
    }
}
