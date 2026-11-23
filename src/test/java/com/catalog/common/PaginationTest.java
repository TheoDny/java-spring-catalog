package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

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
}
