package com.catalog.staff;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.api.PageResponse;

@RestController
@RequestMapping("/api/v1/staff/stock")
public class StaffStockController {

    private final StaffStockService stock;

    public StaffStockController(StaffStockService stock) {
        this.stock = stock;
    }

    @GetMapping("/movements")
    public PageResponse<Map<String, Object>> movements(
            @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "1") int page) {
        return stock.list(productId, reason, from, to, page);
    }
}
