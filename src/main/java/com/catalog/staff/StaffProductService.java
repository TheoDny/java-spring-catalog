package com.catalog.staff;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.catalog.Category;
import com.catalog.catalog.CategoryRepository;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImage;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.catalog.VatRate;
import com.catalog.catalog.VatRateRepository;
import com.catalog.common.DescriptionHtml;
import com.catalog.common.HtmlPlainText;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.storage.ImageStorageService;
import com.catalog.supplier.ProductSupplier;
import com.catalog.supplier.ProductSupplierId;
import com.catalog.supplier.ProductSupplierRepository;
import com.catalog.supplier.Supplier;
import com.catalog.supplier.SupplierRepository;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;

@Service
public class StaffProductService {

    private static final int PAGE_SIZE = 50;
    private static final int MAX_IMAGES = 3;
    private static final Pattern SKU = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");

    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final VatRateRepository vatRates;
    private final CategoryRepository categories;
    private final ImageStorageService images;
    private final ProductSupplierRepository productSuppliers;
    private final SupplierRepository suppliers;
    private final ApplicationLogService applicationLogs;

    public StaffProductService(
            ProductRepository products,
            ProductImageRepository productImages,
            VatRateRepository vatRates,
            CategoryRepository categories,
            ImageStorageService images,
            ProductSupplierRepository productSuppliers,
            SupplierRepository suppliers,
            ApplicationLogService applicationLogs) {
        this.products = products;
        this.productImages = productImages;
        this.vatRates = vatRates;
        this.categories = categories;
        this.images = images;
        this.productSuppliers = productSuppliers;
        this.suppliers = suppliers;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(
            String q,
            String category,
            Boolean published,
            String stock,
            String supplier,
            int page) {
        SecurityHelper.requireEmployeePlus();
        Specification<Product> spec = listSpec(q, category, published, stock, supplier);
        Page<Product> result = Pagination.load(
                page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "updatedAt"), p -> products.findAll(spec, p));
        return Pagination.of(
                page,
                PAGE_SIZE,
                result.getTotalElements(),
                result.getContent().stream().map(this::listRow).toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(UUID productId) {
        SecurityHelper.requireEmployeePlus();
        Product product = products.findById(productId).orElseThrow(Errors::notFound);
        return detail(product);
    }

    @Transactional
    public Map<String, Object> create(StaffProductDto.CreateRequest request) {
        SecurityHelper.requireEmployeePlus();
        validateCreate(request);
        Product product = new Product();
        product.setSku(request.sku().trim());
        product.setName(request.name().trim());
        product.setBrand(request.brand().trim());
        product.setPriceTtc(request.priceTtc());
        product.setVatRate(activeVat(request.vatRateId()));
        product.setCategory(leafCategory(request.categoryId()));
        String html = DescriptionHtml.sanitize(request.descriptionHtml());
        product.setDescriptionHtml(html);
        product.setDescriptionPlain(plainText(html));
        product.setPublished(false);
        product.setStockQuantity(0);
        Product saved = products.save(product);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_CREATED,
                ApplicationLogResources.PRODUCT,
                saved.getId(),
                "Created product " + saved.getSku() + ".");
        return detail(saved);
    }

    @Transactional
    public Map<String, Object> patch(UUID productId, StaffProductDto.PatchRequest request) {
        SecurityHelper.requireEmployeePlus();
        Product product = products.findById(productId).orElseThrow(Errors::notFound);
        if (request.version() != product.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (request.name() != null) {
            product.setName(request.name().trim());
        }
        if (request.brand() != null) {
            product.setBrand(request.brand().trim());
        }
        if (request.priceTtc() != null) {
            if (request.priceTtc().compareTo(BigDecimal.ZERO) <= 0) {
                throw Errors.validation("Invalid price.");
            }
            product.setPriceTtc(request.priceTtc());
        }
        if (request.vatRateId() != null) {
            product.setVatRate(activeVat(request.vatRateId()));
        }
        if (request.categoryId() != null) {
            product.setCategory(leafCategory(request.categoryId()));
        }
        if (request.descriptionHtml() != null) {
            String html = DescriptionHtml.sanitize(request.descriptionHtml());
            product.setDescriptionHtml(html);
            product.setDescriptionPlain(plainText(html));
        }
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_UPDATED,
                ApplicationLogResources.PRODUCT,
                product.getId(),
                "Updated product " + product.getSku() + ".");
        return detail(product);
    }

    @Transactional
    public Map<String, Object> publish(UUID productId, StaffProductDto.VersionRequest request) {
        SecurityHelper.requireEmployeePlus();
        Product product = products.findById(productId).orElseThrow(Errors::notFound);
        if (request.version() != product.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        if (productImages.countByProductId(productId) < 1 || product.getCategory().getLevel() != 3) {
            throw Errors.conflict(ErrorCode.PUBLISH_REQUIREMENTS, "Missing image or leaf category.");
        }
        if (!product.isPublished()) {
            product.setPublishedAt(Instant.now());
        }
        product.setPublished(true);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_PUBLISHED,
                ApplicationLogResources.PRODUCT,
                product.getId(),
                "Published product " + product.getSku() + ".");
        return detail(product);
    }

    @Transactional
    public Map<String, Object> unpublish(UUID productId, StaffProductDto.VersionRequest request) {
        SecurityHelper.requireEmployeePlus();
        Product product = products.findById(productId).orElseThrow(Errors::notFound);
        if (request.version() != product.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        product.setPublished(false);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_UNPUBLISHED,
                ApplicationLogResources.PRODUCT,
                product.getId(),
                "Unpublished product " + product.getSku() + ".");
        return detail(product);
    }

    @Transactional
    public Map<String, Object> addImage(UUID productId, MultipartFile file) {
        SecurityHelper.requireEmployeePlus();
        products.findById(productId).orElseThrow(Errors::notFound);
        if (productImages.countByProductId(productId) >= MAX_IMAGES) {
            throw Errors.conflict(ErrorCode.PUBLISH_REQUIREMENTS, "Image limit reached.");
        }
        var media = images.uploadProductOrCarousel(file);
        ProductImage image = new ProductImage();
        image.setProduct(products.getReferenceById(productId));
        image.setMedia(media);
        short order = (short) productImages.countByProductId(productId);
        image.setSortOrder(order);
        productImages.save(image);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_IMAGE_ADDED,
                ApplicationLogResources.PRODUCT,
                productId,
                "Added product image.");
        return Map.of(
                "id", image.getId(),
                "url", images.publicUrl(media),
                "sortOrder", image.getSortOrder(),
                "width", media.getWidth(),
                "height", media.getHeight());
    }

    @Transactional
    public Map<String, Object> reorderImages(UUID productId, StaffProductDto.ReorderImagesRequest request) {
        SecurityHelper.requireEmployeePlus();
        products.findById(productId).orElseThrow(Errors::notFound);
        List<ProductImage> current = productImages.findByProductIdOrderBySortOrderAsc(productId);
        List<UUID> imageIds = request == null ? null : request.imageIds();
        if (imageIds == null || imageIds.size() != current.size()) {
            throw Errors.validation("Invalid image order.");
        }
        Set<UUID> expected = new HashSet<>();
        current.forEach(img -> expected.add(img.getId()));
        if (!expected.equals(new HashSet<>(imageIds))) {
            throw Errors.validation("Invalid image order.");
        }
        Map<UUID, ProductImage> byId = new HashMap<>();
        current.forEach(img -> byId.put(img.getId(), img));
        List<Map<String, Object>> out = new ArrayList<>();
        short order = 0;
        for (UUID id : imageIds) {
            ProductImage image = byId.get(id);
            if (image == null) {
                throw Errors.validation("Invalid image order.");
            }
            image.setSortOrder(order++);
            out.add(imageRow(image));
        }
        Map<String, Object> body = new HashMap<>();
        body.put("images", out);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_IMAGES_REORDERED,
                ApplicationLogResources.PRODUCT,
                productId,
                "Reordered product images.");
        return body;
    }

    @Transactional
    public void deleteImage(UUID productId, UUID imageId) {
        SecurityHelper.requireEmployeePlus();
        ProductImage image = productImages.findById(imageId)
                .filter(img -> img.getProduct().getId().equals(productId))
                .orElseThrow(Errors::notFound);
        productImages.delete(image);
        List<ProductImage> remaining = productImages.findByProductIdOrderBySortOrderAsc(productId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setSortOrder((short) i);
        }
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_IMAGE_DELETED,
                ApplicationLogResources.PRODUCT,
                productId,
                "Deleted product image.");
    }

    @Transactional
    public void linkSupplier(UUID productId, UUID supplierId) {
        SecurityHelper.requireManagerPlus();
        products.findById(productId).orElseThrow(Errors::notFound);
        suppliers.findById(supplierId).orElseThrow(Errors::notFound);
        ProductSupplierId id = new ProductSupplierId(productId, supplierId);
        if (productSuppliers.existsById(id)) {
            return;
        }
        ProductSupplier link = new ProductSupplier();
        link.setId(id);
        productSuppliers.save(link);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_SUPPLIER_LINKED,
                ApplicationLogResources.PRODUCT,
                productId,
                "Linked supplier to product.");
    }

    @Transactional
    public void unlinkSupplier(UUID productId, UUID supplierId) {
        SecurityHelper.requireManagerPlus();
        if (!productSuppliers.existsById(new ProductSupplierId(productId, supplierId))) {
            throw Errors.notFound();
        }
        productSuppliers.deleteById(new ProductSupplierId(productId, supplierId));
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.PRODUCT_SUPPLIER_UNLINKED,
                ApplicationLogResources.PRODUCT,
                productId,
                "Unlinked supplier from product.");
    }

    public void rejectSkuInBody(String sku) {
        if (sku != null) {
            throw Errors.conflict(ErrorCode.SKU_IMMUTABLE, "SKU cannot be changed.");
        }
    }

    private Specification<Product> listSpec(String q, String category, Boolean published, String stock, String supplier) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("brand")), pattern)));
            }
            if (published != null) {
                predicates.add(cb.equal(root.get("published"), published));
            }
            if (stock != null && !stock.isBlank()) {
                if ("OUT".equalsIgnoreCase(stock)) {
                    predicates.add(cb.equal(root.get("stockQuantity"), 0));
                } else if ("LOW".equalsIgnoreCase(stock)) {
                    predicates.add(cb.between(root.get("stockQuantity"), 1, 5));
                } else {
                    throw Errors.validation("Invalid stock filter.");
                }
            }
            if (category != null && !category.isBlank()) {
                UUID categoryId = resolveCategoryId(category);
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (supplier != null && !supplier.isBlank()) {
                if ("NONE".equalsIgnoreCase(supplier)) {
                    Subquery<ProductSupplier> sub = query.subquery(ProductSupplier.class);
                    var ps = sub.from(ProductSupplier.class);
                    sub.select(ps).where(cb.equal(ps.get("id").get("productId"), root.get("id")));
                    predicates.add(cb.not(cb.exists(sub)));
                } else if ("ANY".equalsIgnoreCase(supplier)) {
                    Subquery<ProductSupplier> sub = query.subquery(ProductSupplier.class);
                    var ps = sub.from(ProductSupplier.class);
                    sub.select(ps).where(cb.equal(ps.get("id").get("productId"), root.get("id")));
                    predicates.add(cb.exists(sub));
                } else {
                    UUID supplierId;
                    try {
                        supplierId = UUID.fromString(supplier);
                    } catch (IllegalArgumentException ex) {
                        throw Errors.validation("Invalid supplier filter.");
                    }
                    Subquery<ProductSupplier> sub = query.subquery(ProductSupplier.class);
                    var ps = sub.from(ProductSupplier.class);
                    sub.select(ps).where(
                            cb.and(
                                    cb.equal(ps.get("id").get("productId"), root.get("id")),
                                    cb.equal(ps.get("id").get("supplierId"), supplierId)));
                    predicates.add(cb.exists(sub));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private UUID resolveCategoryId(String category) {
        try {
            return UUID.fromString(category);
        } catch (IllegalArgumentException ex) {
            return categories.findBySlug(category).orElseThrow(Errors::notFound).getId();
        }
    }

    private Map<String, Object> listRow(Product product) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", product.getId());
        map.put("sku", product.getSku());
        map.put("name", product.getName());
        map.put("brand", product.getBrand());
        map.put("categoryPath", categoryPathLabel(product.getCategory()));
        map.put("primaryImageUrl", productImages.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                .findFirst()
                .map(pi -> images.publicUrl(pi.getMedia()))
                .orElse(null));
        map.put("stockQuantity", product.getStockQuantity());
        map.put("published", product.isPublished());
        map.put("priceTtc", product.getPriceTtc());
        map.put("vatPercentage", product.getVatRate().getPercentage());
        map.put("supplierCount", productSuppliers.countByIdProductId(product.getId()));
        map.put("updatedAt", product.getUpdatedAt());
        return map;
    }

    private Map<String, Object> detail(Product product) {
        List<Map<String, Object>> imageRows = productImages.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                .map(this::imageRow)
                .toList();
        List<Map<String, Object>> supplierRows = productSuppliers.findByProductId(product.getId()).stream()
                .map(link -> suppliers.findById(link.getId().getSupplierId()).orElseThrow(Errors::notFound))
                .map(s -> Map.<String, Object>of("id", s.getId(), "name", s.getName()))
                .toList();
        Map<String, Object> map = new HashMap<>();
        map.put("id", product.getId());
        map.put("sku", product.getSku());
        map.put("name", product.getName());
        map.put("brand", product.getBrand());
        map.put("priceTtc", product.getPriceTtc());
        map.put("vatRateId", product.getVatRate().getId());
        map.put("categoryId", product.getCategory().getId());
        map.put("descriptionHtml", product.getDescriptionHtml());
        map.put("published", product.isPublished());
        map.put("publishedAt", product.getPublishedAt());
        map.put("stockQuantity", product.getStockQuantity());
        map.put("images", imageRows);
        map.put("suppliers", supplierRows);
        map.put("version", product.getVersion());
        map.put("createdAt", product.getCreatedAt());
        map.put("updatedAt", product.getUpdatedAt());
        return map;
    }

    /** HashMap so a null public URL cannot NPE the way `Map.of` does (500 then 401 via `/error`). */
    private Map<String, Object> imageRow(ProductImage img) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", img.getId());
        row.put("url", images.publicUrl(img.getMedia()));
        row.put("sortOrder", img.getSortOrder());
        return row;
    }

    private static String categoryPathLabel(Category leaf) {
        List<String> names = new ArrayList<>();
        Category current = leaf;
        while (current != null) {
            names.addFirst(current.getName());
            current = current.getParent();
        }
        return String.join(" › ", names);
    }

    private void validateCreate(StaffProductDto.CreateRequest request) {
        if (request.sku() == null || !SKU.matcher(request.sku().trim()).matches()) {
            throw Errors.validation("Invalid SKU.");
        }
        if (products.findBySkuIgnoreCase(request.sku().trim()).isPresent()) {
            throw Errors.conflict(ErrorCode.SKU_TAKEN, "SKU already used.");
        }
        if (request.name() == null || request.name().isBlank() || request.brand() == null || request.brand().isBlank()) {
            throw Errors.validation("Invalid name or brand.");
        }
        if (request.priceTtc() == null || request.priceTtc().compareTo(BigDecimal.ZERO) <= 0) {
            throw Errors.validation("Invalid price.");
        }
        activeVat(request.vatRateId());
        leafCategory(request.categoryId());
        plainText(DescriptionHtml.sanitize(request.descriptionHtml()));
    }

    private VatRate activeVat(UUID vatRateId) {
        VatRate rate = vatRates.findById(vatRateId).orElseThrow(Errors::notFound);
        if (!rate.isActive()) {
            throw Errors.validation("VAT rate inactive.");
        }
        return rate;
    }

    private Category leafCategory(UUID categoryId) {
        Category category = categories.findById(categoryId).orElseThrow(Errors::notFound);
        if (category.getLevel() != 3) {
            throw Errors.validation("Category must be level 3.");
        }
        return category;
    }

    private static String plainText(String html) {
        String plain = HtmlPlainText.toPlain(html);
        if (plain.isBlank() || plain.length() > 1000) {
            throw Errors.validation("Invalid description.");
        }
        return plain;
    }
}
