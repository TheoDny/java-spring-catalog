package com.catalog.staff;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.catalog.Category;
import com.catalog.catalog.CategoryRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.SecurityHelper;
import com.catalog.common.Slugify;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;

@Service
public class StaffCategoryService {

    private final CategoryRepository categories;
    private final ProductRepository products;

    private final ApplicationLogService applicationLogs;

    public StaffCategoryService(
            CategoryRepository categories, ProductRepository products, ApplicationLogService applicationLogs) {
        this.categories = categories;
        this.products = products;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list() {
        SecurityHelper.requireEmployeePlus();
        List<Category> all = categories.findAllByOrderByLevelAscNameAsc();
        Map<UUID, Long> productCounts = products.countGroupedByCategoryId().stream()
                .collect(Collectors.toMap(
                        ProductRepository.CategoryProductCount::getCategoryId,
                        ProductRepository.CategoryProductCount::getProductCount));
        return Map.of("items", buildTree(all, null, productCounts));
    }

    @Transactional
    public Map<String, Object> create(StaffCategoryDto.CreateRequest request) {
        SecurityHelper.requireManagerPlus();
        if (request.name() == null || request.name().isBlank() || request.name().length() > 80) {
            throw Errors.validation("Invalid name.");
        }
        String description = request.description() == null ? "" : request.description();
        if (description.length() > 32) {
            throw Errors.validation("Invalid description.");
        }
        Category parent = null;
        short level = 1;
        if (request.parentId() != null) {
            parent = categories.findById(request.parentId()).orElseThrow(Errors::notFound);
            if (parent.getLevel() >= 3) {
                throw Errors.validation("Cannot nest under level 3.");
            }
            level = (short) (parent.getLevel() + 1);
        }
        if (categories.findSiblingByName(request.parentId(), request.name()).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name in use.");
        }
        Category category = new Category();
        category.setParent(parent);
        category.setLevel(level);
        category.setName(request.name().trim());
        category.setSlug(uniqueSlug(request.name().trim(), null));
        category.setDescription(description);
        Category saved = categories.save(category);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.CATEGORY_CREATED,
                ApplicationLogResources.CATEGORY,
                saved.getId(),
                "Created category " + saved.getName() + ".");
        return categoryJson(saved);
    }

    @Transactional
    public Map<String, Object> patch(UUID categoryId, StaffCategoryDto.PatchRequest request) {
        SecurityHelper.requireManagerPlus();
        Category category = categories.findById(categoryId).orElseThrow(Errors::notFound);
        if (request.version() != category.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        UUID parentId = category.getParent() == null ? null : category.getParent().getId();
        if (categories.findSiblingByName(parentId, request.name()).filter(c -> !c.getId().equals(categoryId)).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name in use.");
        }
        String description = request.description() == null ? "" : request.description();
        if (description.length() > 32) {
            throw Errors.validation("Invalid description.");
        }
        category.setName(request.name().trim());
        category.setDescription(description);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.CATEGORY_UPDATED,
                ApplicationLogResources.CATEGORY,
                category.getId(),
                "Updated category " + category.getName() + ".");
        return categoryJson(category);
    }

    @Transactional
    public void delete(UUID categoryId) {
        SecurityHelper.requireManagerPlus();
        Category category = categories.findById(categoryId).orElseThrow(Errors::notFound);
        if (categories.existsByParentId(categoryId) || products.existsByCategoryId(categoryId)) {
            throw Errors.conflict(ErrorCode.VAT_IN_USE, "Category in use.");
        }
        categories.delete(category);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.CATEGORY_DELETED,
                ApplicationLogResources.CATEGORY,
                categoryId,
                "Deleted category " + category.getName() + ".");
    }

    /** Nested staff tree; `productCount` is assigned products on that node (leaves only in practice). */
    private List<Map<String, Object>> buildTree(List<Category> all, UUID parentId, Map<UUID, Long> productCounts) {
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
                    map.put("version", c.getVersion());
                    map.put("productCount", productCounts.getOrDefault(c.getId(), 0L));
                    map.put("children", buildTree(all, c.getId(), productCounts));
                    return map;
                })
                .toList();
    }

    private Map<String, Object> categoryJson(Category category) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", category.getId());
        map.put("parentId", category.getParent() == null ? null : category.getParent().getId());
        map.put("name", category.getName());
        map.put("slug", category.getSlug());
        map.put("description", category.getDescription());
        map.put("level", category.getLevel());
        map.put("version", category.getVersion());
        return map;
    }

    private String uniqueSlug(String name, UUID ignoreId) {
        String base = Slugify.fromName(name);
        String slug = base;
        int i = 2;
        while (categories.findBySlug(slug).filter(c -> ignoreId == null || !c.getId().equals(ignoreId)).isPresent()) {
            slug = base + "-" + i++;
        }
        return slug;
    }
}
