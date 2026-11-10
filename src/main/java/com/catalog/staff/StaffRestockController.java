package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/staff/restocks")
public class StaffRestockController {

    private final StaffRestockService restocks;

    public StaffRestockController(StaffRestockService restocks) {
        this.restocks = restocks;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page) {
        return restocks.list(status, q, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody StaffRestockDto.CreateRequest request) {
        return restocks.create(request);
    }

    @GetMapping("/{restockId}")
    public Map<String, Object> get(@PathVariable UUID restockId) {
        return restocks.get(restockId);
    }

    @PatchMapping("/{restockId}")
    public Map<String, Object> patch(@PathVariable UUID restockId, @RequestBody StaffRestockDto.PatchRequest request) {
        return restocks.patch(restockId, request);
    }

    @DeleteMapping("/{restockId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID restockId) {
        restocks.delete(restockId);
    }

    @PostMapping("/{restockId}/send")
    public Map<String, Object> send(@PathVariable UUID restockId) {
        return restocks.send(restockId);
    }

    @PostMapping("/{restockId}/decision")
    public Map<String, Object> decision(@PathVariable UUID restockId, @RequestBody StaffRestockDto.DecisionRequest request) {
        return restocks.decision(restockId, request);
    }
}
