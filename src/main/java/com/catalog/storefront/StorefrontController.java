package com.catalog.storefront;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.api.PageResponse;

@RestController
@RequestMapping("/api/v1")
public class StorefrontController {

    private final StorefrontService storefrontService;

    public StorefrontController(StorefrontService storefrontService) {
        this.storefrontService = storefrontService;
    }

    @GetMapping("/home")
    public Map<String, Object> home() {
        return storefrontService.home();
    }

    @GetMapping("/categories")
    public Map<String, Object> categories() {
        return storefrontService.categories();
    }

    @GetMapping("/catalog/products")
    public PageResponse<Map<String, Object>> catalogProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> category,
            @RequestParam(required = false) List<String> brand,
            @RequestParam(required = false) String availability,
            @RequestParam(required = false) java.math.BigDecimal priceMin,
            @RequestParam(required = false) java.math.BigDecimal priceMax,
            @RequestParam(required = false, defaultValue = "NAME_ASC") String sort,
            @RequestParam(defaultValue = "1") int page) {
        return storefrontService.searchProducts(q, category, brand, availability, priceMin, priceMax, sort, page);
    }

    @GetMapping("/catalog/products/{productId}")
    public Map<String, Object> product(@PathVariable java.util.UUID productId) {
        return storefrontService.productDetail(productId);
    }
}
