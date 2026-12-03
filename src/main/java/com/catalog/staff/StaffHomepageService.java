package com.catalog.staff;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import jakarta.persistence.EntityManager;

import com.catalog.catalog.Product;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.homepage.HomepageCarouselItem;
import com.catalog.homepage.HomepageCarouselRepository;
import com.catalog.homepage.HomepagePayloads;
import com.catalog.homepage.HomepageSelectionItem;
import com.catalog.homepage.HomepageSelectionRepository;
import com.catalog.homepage.HomepageSettings;
import com.catalog.homepage.HomepageSettingsRepository;
import com.catalog.storage.ImageStorageService;

@Service
public class StaffHomepageService {

    private static final int MAX_CAROUSEL = 8;
    private static final int MAX_SELECTIONS = 8;
    private static final int KICKER_MAX = 40;
    private static final int TITLE_MAX = 80;
    private static final int CTA_MAX = 32;

    private final HomepageSettingsRepository settings;
    private final HomepageCarouselRepository carousel;
    private final HomepageSelectionRepository selections;
    private final ProductRepository products;
    private final ImageStorageService images;
    private final EntityManager entityManager;

    public StaffHomepageService(
            HomepageSettingsRepository settings,
            HomepageCarouselRepository carousel,
            HomepageSelectionRepository selections,
            ProductRepository products,
            ImageStorageService images,
            EntityManager entityManager) {
        this.settings = settings;
        this.carousel = carousel;
        this.selections = selections;
        this.products = products;
        this.images = images;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get() {
        SecurityHelper.requireManagerPlus();
        return snapshot();
    }

    @Transactional
    public Map<String, Object> patch(StaffHomepageDto.PatchRequest request) {
        SecurityHelper.requireManagerPlus();
        HomepageSettings row = settings();
        if (request.version() != row.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (request.selectionsDescription() != null && request.selectionsDescription().length() > 64) {
            throw Errors.validation("Description too long.");
        }
        row.setSelectionsDescription(request.selectionsDescription() == null ? "" : request.selectionsDescription());
        if (request.hero() != null) {
            applyHero(row, request.hero());
        }
        settings.save(row);
        return snapshot();
    }

    @Transactional
    public Map<String, Object> addCarousel(
            MultipartFile file, String href, String kicker, String title, String ctaLabel) {
        SecurityHelper.requireManagerPlus();
        validateHref(href);
        if (carousel.count() >= MAX_CAROUSEL) {
            throw Errors.conflict(ErrorCode.IMAGE_LIMIT, "Carousel limit reached.");
        }
        var media = images.uploadProductOrCarousel(file);
        HomepageCarouselItem item = new HomepageCarouselItem();
        item.setMedia(media);
        item.setHref(href.trim());
        item.setKicker(clip(kicker, KICKER_MAX, "Kicker"));
        item.setTitle(clip(title, TITLE_MAX, "Title"));
        item.setCtaLabel(clip(ctaLabel, CTA_MAX, "Button label"));
        item.setSortOrder((short) carousel.count());
        carousel.save(item);
        return carouselItem(item);
    }

    @Transactional
    public Map<String, Object> patchCarousel(UUID itemId, StaffHomepageDto.PatchCarouselRequest request) {
        SecurityHelper.requireManagerPlus();
        HomepageCarouselItem item = carousel.findById(itemId).orElseThrow(Errors::notFound);
        if (request.href() != null) {
            validateHref(request.href());
            item.setHref(request.href().trim());
        }
        if (request.kicker() != null) {
            item.setKicker(clip(request.kicker(), KICKER_MAX, "Kicker"));
        }
        if (request.title() != null) {
            item.setTitle(clip(request.title(), TITLE_MAX, "Title"));
        }
        if (request.ctaLabel() != null) {
            item.setCtaLabel(clip(request.ctaLabel(), CTA_MAX, "Button label"));
        }
        return carouselItem(item);
    }

    @Transactional
    public void deleteCarousel(UUID itemId) {
        SecurityHelper.requireManagerPlus();
        HomepageCarouselItem item = carousel.findById(itemId).orElseThrow(Errors::notFound);
        carousel.delete(item);
        List<HomepageCarouselItem> remaining = carousel.findAllByOrderBySortOrderAsc();
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setSortOrder((short) i);
        }
    }

    @Transactional
    public Map<String, Object> reorderCarousel(StaffHomepageDto.CarouselOrderRequest request) {
        SecurityHelper.requireManagerPlus();
        List<HomepageCarouselItem> current = carousel.findAllByOrderBySortOrderAsc();
        if (current.size() != request.itemIds().size()) {
            throw Errors.validation("Invalid carousel order.");
        }
        Set<UUID> expected = new HashSet<>();
        current.forEach(item -> expected.add(item.getId()));
        if (!expected.equals(new HashSet<>(request.itemIds()))) {
            throw Errors.validation("Invalid carousel order.");
        }
        Map<UUID, HomepageCarouselItem> byId = new HashMap<>();
        current.forEach(item -> byId.put(item.getId(), item));
        short order = 0;
        for (UUID id : request.itemIds()) {
            byId.get(id).setSortOrder(order++);
        }
        return snapshot();
    }

    @Transactional
    public Map<String, Object> putSelections(StaffHomepageDto.SelectionsRequest request) {
        SecurityHelper.requireManagerPlus();
        HomepageSettings row = settings();
        if (request.version() != row.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (request.productIds().size() > MAX_SELECTIONS) {
            throw Errors.validation("Too many selections.");
        }
        selections.deleteAllInBatch();
        entityManager.flush();
        entityManager.clear();
        short order = 0;
        for (UUID productId : request.productIds()) {
            Product product = products.findById(productId).orElseThrow(Errors::notFound);
            HomepageSelectionItem item = new HomepageSelectionItem();
            item.setSortOrder(order++);
            item.setProduct(product);
            selections.save(item);
        }
        return snapshot();
    }

    private HomepageSettings settings() {
        return settings.findById(true).orElseGet(() -> {
            HomepageSettings row = new HomepageSettings();
            return settings.save(row);
        });
    }

    private Map<String, Object> snapshot() {
        HomepageSettings row = settings();
        List<String> warnings = new ArrayList<>();
        List<Map<String, Object>> carouselItems = carousel.findAllByOrderBySortOrderAsc().stream()
                .map(this::carouselItem)
                .toList();
        List<Map<String, Object>> selectionItems = selections.findAllByOrderBySortOrderAsc().stream()
                .map(item -> {
                    boolean displayable = item.getProduct().isPublished();
                    if (!displayable) {
                        warnings.add("Selection product " + item.getProduct().getId() + " is hidden");
                    }
                    return Map.<String, Object>of(
                            "productId", item.getProduct().getId(),
                            "sortOrder", item.getSortOrder(),
                            "displayable", displayable);
                })
                .toList();
        Map<String, Object> map = new HashMap<>();
        map.put("version", row.getVersion());
        map.put("selectionsDescription", row.getSelectionsDescription());
        map.put("hero", HomepagePayloads.hero(row));
        map.put("carousel", carouselItems);
        map.put("selections", selectionItems);
        map.put("warnings", warnings);
        return map;
    }

    private Map<String, Object> carouselItem(HomepageCarouselItem item) {
        return HomepagePayloads.staffCarouselItem(item, images.publicUrl(item.getMedia()));
    }

    private void applyHero(HomepageSettings row, StaffHomepageDto.HeroCopy hero) {
        if (hero.kicker() != null) {
            row.setHeroKicker(clip(hero.kicker(), KICKER_MAX, "Kicker"));
        }
        if (hero.title() != null) {
            row.setHeroTitle(clip(hero.title(), TITLE_MAX, "Title"));
        }
        if (hero.ctaLabel() != null) {
            row.setHeroCtaLabel(clip(hero.ctaLabel(), CTA_MAX, "Button label"));
        }
        if (hero.ctaHref() != null) {
            String href = hero.ctaHref().isBlank() ? "/catalog" : hero.ctaHref().trim();
            validateHref(href);
            row.setHeroCtaHref(href);
        }
    }

    private static String clip(String value, int max, String field) {
        String text = value == null ? "" : value.trim();
        if (text.length() > max) {
            throw Errors.validation(field + " too long.");
        }
        return text;
    }

    private static void validateHref(String href) {
        if (href == null || href.isBlank() || !href.startsWith("/") || href.startsWith("//") || href.contains("://")) {
            throw Errors.validation("Invalid href.");
        }
    }
}
