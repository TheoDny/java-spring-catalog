package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;

import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;

class PaginationTest {

    @Test
    void clampsPastLastPage() {
        assertThat(Pagination.effectivePage(9, 3)).isEqualTo(3);
        assertThat(Pagination.effectivePage(0, 3)).isEqualTo(1);
        assertThat(Pagination.effectivePage(2, 0)).isEqualTo(1);
    }

    @Test
    void emptyCollectionIsPageOneOfOne() {
        PageResponse<String> page = Pagination.of(4, 50, 0, List.of());
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.pageCount()).isEqualTo(1);
        assertThat(page.totalItems()).isZero();
    }

    @Test
    void loadRequeriesWhenRequestedPageIsPastTheEnd() {
        AtomicInteger calls = new AtomicInteger();
        Page<String> result = Pagination.load(9, 2, Sort.unsorted(), pageable -> {
            calls.incrementAndGet();
            List<String> content = pageable.getPageNumber() == 2 ? List.of("last") : List.of();
            return new PageImpl<>(content, pageable, 5);
        });
        assertThat(calls.get()).isEqualTo(2);
        assertThat(result.getContent()).containsExactly("last");
        assertThat(result.getNumber()).isEqualTo(2);
    }
}
