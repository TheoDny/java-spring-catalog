package com.catalog.common.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class Pagination {

    private Pagination() {
    }

    public static Pageable page(int page, int size, Sort sort) {
        int p = page < 1 ? 1 : page;
        return PageRequest.of(p - 1, size, sort);
    }

    public static int effectivePage(int requestedPage, int pageCount) {
        if (pageCount < 1) {
            return 1;
        }
        if (requestedPage < 1) {
            return 1;
        }
        return Math.min(requestedPage, pageCount);
    }

    public static <T> PageResponse<T> of(int requestedPage, int size, long total, java.util.List<T> items) {
        int pageCount = total == 0 ? 1 : (int) Math.ceil((double) total / size);
        int page = effectivePage(requestedPage, pageCount);
        return new PageResponse<>(page, pageCount, total, items);
    }
}
