package com.catalog.checkout;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.catalog.cart.CartDto;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.MoneyMath;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.storage.ImageStorageService;

@Component
public class CheckoutLineBuilder {

    private final ProductRepository products;
    private final ProductImageRepository images;
    private final ImageStorageService storage;

    public CheckoutLineBuilder(ProductRepository products, ProductImageRepository images, ImageStorageService storage) {
        this.products = products;
        this.images = images;
        this.storage = storage;
    }

    public BuiltLines build(List<CheckoutDto.LineInput> lines, boolean failOnStock) {
        if (lines == null || lines.isEmpty()) {
            throw Errors.validation("Lines required.");
        }
        List<CheckoutDto.PreviewLine> preview = new ArrayList<>();
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        BigDecimal totalHt = BigDecimal.ZERO;
        BigDecimal totalVat = BigDecimal.ZERO;
        BigDecimal totalTtc = BigDecimal.ZERO;
        for (CheckoutDto.LineInput input : lines) {
            if (input.quantity() < 1) {
                throw Errors.validation("Invalid quantity.");
            }
            Product product = products.findById(input.productId()).orElseThrow(Errors::notFound);
            if (!product.isPublished()) {
                if (failOnStock) {
                    throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.PRODUCT_HIDDEN, "Product not available.");
                }
                adjustments.add(new CartDto.CartAdjustment(input.productId(), "REMOVED_HIDDEN", input.quantity(), 0));
                continue;
            }
            int qty = input.quantity();
            if (qty > product.getStockQuantity()) {
                if (product.getStockQuantity() <= 0) {
                    if (failOnStock) {
                        throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.STOCK_INSUFFICIENT, "Insufficient stock.");
                    }
                    adjustments.add(new CartDto.CartAdjustment(input.productId(), "REMOVED_UNAVAILABLE", qty, 0));
                    continue;
                }
                adjustments.add(new CartDto.CartAdjustment(input.productId(), "CAPPED", qty, product.getStockQuantity()));
                qty = product.getStockQuantity();
            }
            BigDecimal vatPct = product.getVatRate().getPercentage();
            BigDecimal unitHt = MoneyMath.lineHtFromTtc(product.getPriceTtc(), vatPct);
            BigDecimal unitVat = MoneyMath.lineVat(unitHt, vatPct);
            BigDecimal lineHt = MoneyMath.money(unitHt.multiply(BigDecimal.valueOf(qty)));
            BigDecimal lineVat = MoneyMath.money(unitVat.multiply(BigDecimal.valueOf(qty)));
            BigDecimal lineTtc = MoneyMath.money(product.getPriceTtc().multiply(BigDecimal.valueOf(qty)));
            String imageUrl = images.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                    .findFirst()
                    .map(pi -> storage.publicUrl(pi.getMedia()))
                    .orElse(null);
            preview.add(new CheckoutDto.PreviewLine(
                    product.getId(),
                    product.getName(),
                    imageUrl,
                    qty,
                    product.getPriceTtc(),
                    vatPct,
                    lineHt,
                    lineVat,
                    lineTtc));
            totalHt = totalHt.add(lineHt);
            totalVat = totalVat.add(lineVat);
            totalTtc = totalTtc.add(lineTtc);
        }
        if (preview.isEmpty() && failOnStock) {
            throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.STOCK_INSUFFICIENT, "No valid lines.");
        }
        return new BuiltLines(preview, adjustments, MoneyMath.money(totalHt), MoneyMath.money(totalVat), MoneyMath.money(totalTtc));
    }

    public record BuiltLines(
            List<CheckoutDto.PreviewLine> lines,
            List<CartDto.CartAdjustment> adjustments,
            BigDecimal totalHt,
            BigDecimal totalVat,
            BigDecimal totalTtc) {
    }
}
