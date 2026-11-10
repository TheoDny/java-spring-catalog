package com.catalog.common.api;

import java.util.List;

public record PageResponse<T>(int page, int pageCount, long totalItems, List<T> items) {
}
