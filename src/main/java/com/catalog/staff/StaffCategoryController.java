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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/categories")
public class StaffCategoryController {

    private final StaffCategoryService categories;

    public StaffCategoryController(StaffCategoryService categories) {
        this.categories = categories;
    }

    @GetMapping
    public Map<String, Object> list() {
        return categories.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody StaffCategoryDto.CreateRequest request) {
        return categories.create(request);
    }

    @PatchMapping("/{categoryId}")
    public Map<String, Object> patch(@PathVariable UUID categoryId, @RequestBody StaffCategoryDto.PatchRequest request) {
        return categories.patch(categoryId, request);
    }

    @DeleteMapping("/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID categoryId) {
        categories.delete(categoryId);
    }
}
