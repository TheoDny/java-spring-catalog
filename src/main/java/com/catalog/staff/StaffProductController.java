package com.catalog.staff;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.catalog.common.api.PageResponse;
import com.catalog.common.error.Errors;

@RestController
@RequestMapping("/api/v1/staff/products")
public class StaffProductController {

    private final StaffProductService products;

    public StaffProductController(StaffProductService products) {
        this.products = products;
    }

    @GetMapping
    public PageResponse<Map<String, Object>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean published,
            @RequestParam(required = false) String stock,
            @RequestParam(required = false) String supplier,
            @RequestParam(defaultValue = "1") int page) {
        return products.list(q, category, published, stock, supplier, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody StaffProductDto.CreateRequest request) {
        return products.create(request);
    }

    @GetMapping("/{productId}")
    public Map<String, Object> get(@PathVariable UUID productId) {
        return products.get(productId);
    }

    @PatchMapping("/{productId}")
    public Map<String, Object> patch(@PathVariable UUID productId, @RequestBody Map<String, Object> body) {
        if (body.get("sku") != null) {
            products.rejectSkuInBody(String.valueOf(body.get("sku")));
        }
        StaffProductDto.PatchRequest request = new StaffProductDto.PatchRequest(
                text(body, "name"),
                text(body, "brand"),
                decimal(body.get("priceTtc")),
                uuid(body, "vatRateId"),
                uuid(body, "categoryId"),
                text(body, "descriptionHtml"),
                requiredVersion(body));
        return products.patch(productId, request);
    }

    @PostMapping("/{productId}/publish")
    public Map<String, Object> publish(@PathVariable UUID productId, @RequestBody StaffProductDto.VersionRequest request) {
        return products.publish(productId, request);
    }

    @PostMapping("/{productId}/unpublish")
    public Map<String, Object> unpublish(@PathVariable UUID productId, @RequestBody StaffProductDto.VersionRequest request) {
        return products.unpublish(productId, request);
    }

    @PostMapping(path = "/{productId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addImage(@PathVariable UUID productId, @RequestParam("file") MultipartFile file) {
        return products.addImage(productId, file);
    }

    @PutMapping("/{productId}/images/order")
    public Map<String, Object> reorderImages(@PathVariable UUID productId, @RequestBody StaffProductDto.ReorderImagesRequest request) {
        return products.reorderImages(productId, request);
    }

    @DeleteMapping("/{productId}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteImage(@PathVariable UUID productId, @PathVariable UUID imageId) {
        products.deleteImage(productId, imageId);
    }

    @PutMapping("/{productId}/suppliers/{supplierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void linkSupplier(@PathVariable UUID productId, @PathVariable UUID supplierId) {
        products.linkSupplier(productId, supplierId);
    }

    @DeleteMapping("/{productId}/suppliers/{supplierId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkSupplier(@PathVariable UUID productId, @PathVariable UUID supplierId) {
        products.unlinkSupplier(productId, supplierId);
    }

    private static int requiredVersion(Map<String, Object> body) {
        Object version = body.get("version");
        if (version == null) {
            throw Errors.validation("version is required.");
        }
        if (version instanceof Number number) {
            return number.intValue();
        }
        if (version instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ex) {
                throw Errors.validation("version must be an integer.");
            }
        }
        throw Errors.validation("version must be an integer.");
    }

    private static String text(Map<String, Object> body, String field) {
        Object value = body.get(field);
        return value == null ? null : value.toString();
    }

    private static UUID uuid(Map<String, Object> body, String field) {
        Object value = body.get(field);
        return value == null ? null : UUID.fromString(value.toString());
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }
}
