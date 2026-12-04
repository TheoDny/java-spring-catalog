package com.catalog.storefront;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import com.catalog.common.api.CatalogPageResponse;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.Errors;
import com.catalog.homepage.HomepageCarouselRepository;
import com.catalog.homepage.HomepagePayloads;
import com.catalog.homepage.HomepageSelectionRepository;
import com.catalog.homepage.HomepageSettings;
import com.catalog.homepage.HomepageSettingsRepository;
import com.catalog.storage.ImageStorageService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

@Service
public class StorefrontService {

    private static final int PAGE_SIZE = 27;

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ImageStorageService images;
    private final HomepageSettingsRepository homepageSettings;
    private final HomepageCarouselRepository homepageCarousel;
    private final HomepageSelectionRepository homepageSelections;
    private final EntityManager entityManager;

    public StorefrontService(
            CategoryRepository categories,
            ProductRepository products,
            ProductImageRepository productImages,
            ImageStorageService images,
            HomepageSettingsRepository homepageSettings,
            HomepageCarouselRepository homepageCarousel,
            HomepageSelectionRepository homepageSelections,
            EntityManager entityManager) {
        this.categories = categories;
        this.products = products;
        this.productImages = productImages;
        this.images = images;
        this.homepageSettings = homepageSettings;
        this.homepageCarousel = homepageCarousel;
        this.homepageSelections = homepageSelections;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> home() {
        Map<String, Object> map = new HashMap<>();
        map.put("carousel", homepageCarousel.findAllByOrderBySortOrderAsc().stream()
                .map(item -> HomepagePayloads.publicCarouselItem(item, images.publicUrl(item.getMedia())))
                .toList());
        map.put("topLevelCategories", categories.findAllByLevelOrderByNameAsc(1).stream()
                .map(this::categorySummary)
                .toList());
        HomepageSettings homepage = homepageSettings.findById(true).orElse(null);
        String description = homepage == null ? "" : homepage.getSelectionsDescription();
        map.put("hero", HomepagePayloads.hero(homepage));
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

    /**
     * One page of published products (max {@value #PAGE_SIZE}) plus brand facets for the
     * same filters except {@code brand} itself, so the shopper can still pick other brands.
     */
    @Transactional(readOnly = true)
    public CatalogPageResponse searchProducts(
            String q,
            List<String> categorySlugs,
            List<String> brands,
            String availability,
            BigDecimal priceMin,
            BigDecimal priceMax,
            String sort,
            int page) {
        List<UUID> categoryIds = matchingCategoryIds(categorySlugs);
        Specification<Product> spec =
                publishedSpec(q, categoryIds, brands, availability, priceMin, priceMax, sort);
        Specification<Product> facetSpec =
                publishedSpec(q, categoryIds, List.of(), availability, priceMin, priceMax, sort);
        Page<Product> result = products.findAll(spec, Pagination.page(page, PAGE_SIZE, sortOrder(sort)));
        int effective = Pagination.effectivePage(page, result.getTotalPages());
        if (effective != page) {
            result = products.findAll(spec, Pagination.page(effective, PAGE_SIZE, sortOrder(sort)));
        }
        List<Map<String, Object>> items = result.getContent().stream().map(this::summary).toList();
        PageResponse<Map<String, Object>> pageBody =
                Pagination.of(effective, PAGE_SIZE, result.getTotalElements(), items);
        return new CatalogPageResponse(
                pageBody.page(),
                pageBody.pageCount(),
                pageBody.totalItems(),
                pageBody.items(),
                Map.of("brands", brandFacets(facetSpec)));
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
            List<UUID> categoryIds,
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
        if (priceMin != null && priceMax != null && priceMin.compareTo(priceMax) > 0) {
            throw Errors.validation("Invalid price range.");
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
            if (!categoryIds.isEmpty()) {
                predicates.add(inValues(cb, root.get("category").get("id"), categoryIds));
            }
            if (brands != null && !brands.isEmpty()) {
                predicates.add(inValues(cb, root.get("brand"), brands));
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

    /** Brand names among published products matching every filter except {@code brand}. */
    private List<Map<String, Object>> brandFacets(Specification<Product> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Product> root = query.from(Product.class);
        Path<String> brand = root.get("brand");
        query.select(cb.tuple(brand, cb.count(root.get("id"))));
        Predicate predicate = spec.toPredicate(root, query, cb);
        if (predicate != null) {
            query.where(predicate);
        }
        query.groupBy(brand);
        query.orderBy(cb.asc(brand));
        List<Map<String, Object>> brands = new ArrayList<>();
        for (Tuple row : entityManager.createQuery(query).getResultList()) {
            Object value = row.get(0);
            if (value == null) {
                continue;
            }
            Map<String, Object> facet = new HashMap<>();
            facet.put("value", value);
            facet.put("count", row.get(1));
            brands.add(facet);
        }
        return brands;
    }

    private static Predicate inValues(CriteriaBuilder cb, Path<?> path, List<?> values) {
        CriteriaBuilder.In<Object> in = cb.in(path);
        for (Object value : values) {
            in.value(value);
        }
        return in;
    }

    /** Union of each selected node plus its descendants (products live on level-3 leaves). */
    private List<UUID> matchingCategoryIds(List<String> categorySlugs) {
        if (categorySlugs == null || categorySlugs.isEmpty()) {
            return List.of();
        }
        List<Category> all = categories.findAllByOrderByLevelAscNameAsc();
        Set<UUID> ids = new LinkedHashSet<>();
        for (String slug : categorySlugs) {
            if (slug == null || slug.isBlank()) {
                continue;
            }
            Category category = categories.findBySlug(slug.trim()).orElse(null);
            if (category == null) {
                continue;
            }
            List<UUID> branch = new ArrayList<>();
            collectDescendantIds(category.getId(), all, branch);
            ids.addAll(branch);
        }
        return new ArrayList<>(ids);
    }

    private void collectDescendantIds(UUID id, List<Category> all, List<UUID> ids) {
        ids.add(id);
        for (Category child : all) {
            if (child.getParent() != null && id.equals(child.getParent().getId())) {
                collectDescendantIds(child.getId(), all, ids);
            }
        }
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
    
    private Map<String, Object> categorySummary(Category category) {
        return Map.of("id", category.getId(), "name", category.getName(),"description", category.getDescription(), "slug", category.getSlug());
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
