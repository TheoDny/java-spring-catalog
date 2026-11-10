package com.catalog.storefront;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.Category;
import com.catalog.catalog.CategoryRepository;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.Errors;
import com.catalog.homepage.HomepageCarouselRepository;
import com.catalog.homepage.HomepageSelectionRepository;
import com.catalog.homepage.HomepageSettingsRepository;
import com.catalog.storage.ImageStorageService;

import jakarta.persistence.criteria.Predicate;

@Service
public class StorefrontService {

    private static final int PAGE_SIZE = 24;

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ImageStorageService images;
    private final HomepageSettingsRepository homepageSettings;
    private final HomepageCarouselRepository homepageCarousel;
    private final HomepageSelectionRepository homepageSelections;

    public StorefrontService(
            CategoryRepository categories,
            ProductRepository products,
            ProductImageRepository productImages,
            ImageStorageService images,
            HomepageSettingsRepository homepageSettings,
            HomepageCarouselRepository homepageCarousel,
            HomepageSelectionRepository homepageSelections) {
        this.categories = categories;
        this.products = products;
        this.productImages = productImages;
        this.images = images;
        this.homepageSettings = homepageSettings;
        this.homepageCarousel = homepageCarousel;
        this.homepageSelections = homepageSelections;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> home() {
        Map<String, Object> map = new HashMap<>();
        map.put("carousel", homepageCarousel.findAllByOrderBySortOrderAsc().stream()
                .map(item -> Map.of(
                        "id", item.getId(),
                        "imageUrl", images.publicUrl(item.getMedia()),
                        "href", item.getHref()))
                .toList());
        map.put("topLevelCategories", categories.findAllByOrderByLevelAscNameAsc().stream()
                .filter(c -> c.getLevel() == 1)
                .map(this::categoryBrief)
                .toList());
        String description = homepageSettings.findById(true).map(s -> s.getSelectionsDescription()).orElse("");
        List<Map<String, Object>> selectionProducts = homepageSelections.findAllByOrderBySortOrderAsc().stream()
                .map(item -> item.getProduct())
                .filter(Product::isPublished)
                .map(this::summary)
                .toList();
        map.put("selections", Map.of("description", description, "products", selectionProducts));
        return map;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> categories() {
        List<Category> all = categories.findAllByOrderByLevelAscNameAsc();
        return Map.of("items", buildTree(all, null));
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> searchProducts(
            String q,
            String categorySlug,
            List<String> brands,
            String availability,
            BigDecimal priceMin,
            BigDecimal priceMax,
            String sort,
            int page) {
        Specification<Product> spec = publishedSpec(q, categorySlug, brands, availability, priceMin, priceMax, sort);
        Page<Product> result = products.findAll(spec, Pagination.page(page, PAGE_SIZE, sortOrder(sort)));
        int effective = Pagination.effectivePage(page, result.getTotalPages());
        if (effective != page) {
            result = products.findAll(spec, Pagination.page(effective, PAGE_SIZE, sortOrder(sort)));
        }
        List<Map<String, Object>> items = result.getContent().stream().map(this::summary).toList();
        return Pagination.of(effective, PAGE_SIZE, result.getTotalElements(), items);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> productDetail(UUID productId) {
        Product product = products.findById(productId).filter(Product::isPublished).orElseThrow(Errors::notFound);
        Map<String, Object> map = new HashMap<>(summary(product));
        map.put("descriptionHtml", product.getDescriptionHtml());
        map.put("images", productImages.findByProductIdOrderBySortOrderAsc(productId).stream()
                .map(pi -> Map.of(
                        "url", images.publicUrl(pi.getMedia()),
                        "sortOrder", pi.getSortOrder()))
                .toList());
        map.put("categoryPath", categoryPath(product.getCategory()));
        if (product.getStockQuantity() <= 5) {
            map.put("stockQuantity", product.getStockQuantity());
        }
        return map;
    }

    private Specification<Product> publishedSpec(
            String q,
            String categorySlug,
            List<String> brands,
            String availability,
            BigDecimal priceMin,
            BigDecimal priceMax,
            String sort) {
        if (sort != null && !List.of("NAME_ASC", "NAME_DESC", "PRICE_ASC", "PRICE_DESC").contains(sort)) {
            throw Errors.validation("Invalid sort.");
        }
        if (availability != null && !availability.equals("IN_STOCK")) {
            throw Errors.validation("Invalid availability.");
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("published")));
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("brand")), pattern),
                        cb.like(cb.lower(root.get("descriptionPlain")), pattern)));
            }
            if (categorySlug != null && !categorySlug.isBlank()) {
                Category category = categories.findBySlug(categorySlug).orElse(null);
                if (category != null) {
                    predicates.add(cb.equal(root.get("category").get("id"), category.getId()));
                }
            }
            if (brands != null && !brands.isEmpty()) {
                predicates.add(root.get("brand").in(brands));
            }
            if ("IN_STOCK".equals(availability)) {
                predicates.add(cb.greaterThan(root.get("stockQuantity"), 0));
            }
            if (priceMin != null) {
                predicates.add(cb.ge(root.get("priceTtc"), priceMin));
            }
            if (priceMax != null) {
                predicates.add(cb.le(root.get("priceTtc"), priceMax));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Sort sortOrder(String sort) {
        return switch (sort == null ? "NAME_ASC" : sort) {
            case "NAME_DESC" -> Sort.by("name").descending();
            case "PRICE_ASC" -> Sort.by("priceTtc").ascending();
            case "PRICE_DESC" -> Sort.by("priceTtc").descending();
            default -> Sort.by("name").ascending();
        };
    }

    private Map<String, Object> summary(Product product) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", product.getId());
        map.put("name", product.getName());
        map.put("brand", product.getBrand());
        map.put("priceTtc", product.getPriceTtc());
        map.put("primaryImageUrl", productImages.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                .findFirst()
                .map(pi -> images.publicUrl(pi.getMedia()))
                .orElse(null));
        if (product.getStockQuantity() <= 5) {
            map.put("stockQuantity", product.getStockQuantity());
        }
        return map;
    }

    private Map<String, Object> categoryBrief(Category category) {
        return Map.of("id", category.getId(), "name", category.getName(), "slug", category.getSlug());
    }

    private List<Map<String, Object>> buildTree(List<Category> all, UUID parentId) {
        return all.stream()
                .filter(c -> parentId == null
                        ? c.getParent() == null
                        : c.getParent() != null && parentId.equals(c.getParent().getId()))
                .map(c -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", c.getId());
                    map.put("name", c.getName());
                    map.put("slug", c.getSlug());
                    map.put("description", c.getDescription());
                    map.put("level", c.getLevel());
                    map.put("parentId", c.getParent() == null ? null : c.getParent().getId());
                    map.put("children", buildTree(all, c.getId()));
                    return map;
                })
                .toList();
    }

    private List<Map<String, Object>> categoryPath(Category leaf) {
        List<Map<String, Object>> path = new ArrayList<>();
        Category current = leaf;
        while (current != null) {
            path.addFirst(Map.of(
                    "id", current.getId(),
                    "name", current.getName(),
                    "slug", current.getSlug(),
                    "level", current.getLevel()));
            current = current.getParent();
        }
        return path;
    }
}
