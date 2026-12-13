package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.api.PageResponse;

@RestController
@RequestMapping("/api/v1/staff/suppliers")
public class StaffSupplierController {

    private final StaffSupplierService suppliers;

    public StaffSupplierController(StaffSupplierService suppliers) {
        this.suppliers = suppliers;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(@RequestParam(required = false) String q, @RequestParam(defaultValue = "1") int page) {
        return suppliers.list(q, page);
    }

    @GetMapping("/{supplierId}")
    public Map<String, Object> get(@PathVariable UUID supplierId) {
        return suppliers.get(supplierId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody StaffSupplierDto.CreateRequest request) {
        return suppliers.create(request);
    }

    @PatchMapping("/{supplierId}")
    public Map<String, Object> patch(@PathVariable UUID supplierId, @RequestBody StaffSupplierDto.PatchRequest request) {
        return suppliers.patch(supplierId, request);
    }
}
