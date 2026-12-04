package com.catalog.cart;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.common.error.ApiException;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.storage.ImageStorageService;

@Service
public class CartService {

    private final CartRepository carts;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final AccountRepository accounts;
    private final ImageStorageService images;

    public CartService(
            CartRepository carts,
            ProductRepository products,
            ProductImageRepository productImages,
            AccountRepository accounts,
            ImageStorageService images) {
        this.carts = carts;
        this.products = products;
        this.productImages = productImages;
        this.accounts = accounts;
        this.images = images;
    }

    @Transactional(readOnly = true)
    public CartDto.ValidateResponse validate(List<CartDto.GuestLineInput> lines) {
        if (lines == null || lines.isEmpty()) {
            throw Errors.validation("Cart lines required.");
        }
        HydrateResult result = hydrate(lines, false);
        return new CartDto.ValidateResponse(result.lines(), result.adjustments());
    }

    @Transactional
    public CartDto.CartResponse getOrCreate(UUID accountId) {
        Cart cart = carts.findFetchedByAccountId(accountId).orElseGet(() -> createCart(accountId));
        HydrateResult hydrated = hydrateFromCart(cart, true);
        return toCartResponse(cart, hydrated);
    }

    @Transactional
    public CartDto.CartResponse addLine(UUID accountId, UUID productId, int quantity) {
        if (quantity < 1) {
            throw Errors.validation("Quantity must be at least 1.");
        }
        Product product = products.findById(productId).orElseThrow(Errors::notFound);
        if (!product.isPublished()) {
            throw Errors.notFound();
        }
        if (product.getStockQuantity() <= 0) {
            throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.OUT_OF_STOCK, "Product is out of stock.");
        }
        Cart cart = carts.findFetchedByAccountId(accountId).orElseGet(() -> createCart(accountId));
        CartLine line = cart.getLines().stream()
                .filter(l -> l.getProductId().equals(productId))
                .findFirst()
                .orElse(null);
        int requested = quantity;
        if (line != null) {
            requested = line.getQuantity() + quantity;
        } else {
            line = new CartLine();
            line.setCart(cart);
            line.setProduct(product);
            line.setQuantity(0);
            cart.getLines().add(line);
        }
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        int capped = Math.min(requested, product.getStockQuantity());
        if (capped < requested) {
            adjustments.add(new CartDto.CartAdjustment(productId, "CAPPED", requested, capped));
        }
        line.setQuantity(Math.max(1, capped));
        CartDto.CartResponse base = getOrCreate(accountId);
        return new CartDto.CartResponse(base.itemCount(), base.version(), base.lines(), adjustments);
    }

    @Transactional
    public CartDto.CartResponse patchLine(UUID accountId, UUID productId, int quantity) {
        if (quantity < 1) {
            throw Errors.validation("Quantity must be at least 1.");
        }
        Cart cart = carts.findFetchedByAccountId(accountId)
                .orElseThrow(() -> Errors.notFound());
        CartLine line = cart.getLines().stream()
                .filter(l -> l.getProductId().equals(productId))
                .findFirst()
                .orElseThrow(Errors::notFound);
        Product product = line.getProduct();
        if (product.getStockQuantity() <= 0) {
            throw Errors.of(HttpStatus.UNPROCESSABLE_ENTITY, ErrorCode.STOCK_INSUFFICIENT, "Insufficient stock.");
        }
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        int capped = Math.min(quantity, product.getStockQuantity());
        if (capped < quantity) {
            adjustments.add(new CartDto.CartAdjustment(productId, "CAPPED", quantity, capped));
        }
        line.setQuantity(capped);
        CartDto.CartResponse base = getOrCreate(accountId);
        return new CartDto.CartResponse(base.itemCount(), base.version(), base.lines(), adjustments);
    }

    @Transactional
    public CartDto.CartResponse removeLine(UUID accountId, UUID productId) {
        Cart cart = carts.findFetchedByAccountId(accountId)
                .orElseThrow(Errors::notFound);
        boolean removed = cart.getLines().removeIf(l -> l.getProductId().equals(productId));
        if (!removed) {
            throw Errors.notFound();
        }
        return getOrCreate(accountId);
    }

    @Transactional
    public CartDto.CartResponse merge(UUID accountId, List<CartDto.GuestLineInput> guestLines) {
        if (guestLines == null || guestLines.isEmpty()) {
            throw Errors.validation("Lines required.");
        }
        carts.findFetchedByAccountId(accountId).orElseGet(() -> createCart(accountId));
        Map<UUID, Integer> incoming = new HashMap<>();
        for (CartDto.GuestLineInput line : guestLines) {
            incoming.merge(line.productId(), line.quantity(), Integer::sum);
        }
        List<CartDto.CartAdjustment> mergeAdjustments = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : incoming.entrySet()) {
            try {
                CartDto.CartResponse added = addLine(accountId, entry.getKey(), entry.getValue());
                mergeAdjustments.addAll(added.adjustments());
            } catch (ApiException ex) {
                String type = switch (ex.getCode()) {
                    case OUT_OF_STOCK, STOCK_INSUFFICIENT -> "REMOVED_UNAVAILABLE";
                    default -> "REMOVED_HIDDEN";
                };
                mergeAdjustments.add(new CartDto.CartAdjustment(entry.getKey(), type, entry.getValue(), 0));
            }
        }
        CartDto.CartResponse hydrated = getOrCreate(accountId);
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>(mergeAdjustments);
        adjustments.addAll(hydrated.adjustments());
        return new CartDto.CartResponse(hydrated.itemCount(), hydrated.version(), hydrated.lines(), adjustments);
    }

    private Cart createCart(UUID accountId) {
        Account account = accounts.findById(accountId).orElseThrow(Errors::notFound);
        Cart cart = new Cart();
        cart.setAccount(account);
        return carts.save(cart);
    }

    private HydrateResult hydrate(List<CartDto.GuestLineInput> lines, boolean persist) {
        List<CartDto.CartLineResponse> out = new ArrayList<>();
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        for (CartDto.GuestLineInput input : lines) {
            if (input.quantity() < 1) {
                throw Errors.validation("Invalid quantity.");
            }
            Product product = products.findById(input.productId()).orElse(null);
            if (product == null || !product.isPublished()) {
                adjustments.add(new CartDto.CartAdjustment(
                        input.productId(), "REMOVED_HIDDEN", input.quantity(), 0));
                continue;
            }
            int stock = product.getStockQuantity();
            int qty = input.quantity();
            if (stock <= 0) {
                adjustments.add(new CartDto.CartAdjustment(
                        input.productId(), "REMOVED_UNAVAILABLE", qty, 0));
                out.add(lineResponse(product, qty, false));
                continue;
            }
            if (qty > stock) {
                adjustments.add(new CartDto.CartAdjustment(input.productId(), "CAPPED", qty, stock));
                qty = stock;
            }
            out.add(lineResponse(product, qty, true));
        }
        return new HydrateResult(out, adjustments);
    }

    private HydrateResult hydrateFromCart(Cart cart, boolean persist) {
        List<CartDto.CartAdjustment> adjustments = new ArrayList<>();
        Iterator<CartLine> iterator = cart.getLines().iterator();
        while (iterator.hasNext()) {
            CartLine line = iterator.next();
            Product product = line.getProduct();
            if (!product.isPublished()) {
                adjustments.add(new CartDto.CartAdjustment(
                        line.getProductId(), "REMOVED_HIDDEN", line.getQuantity(), 0));
                iterator.remove();
                continue;
            }
            int stock = product.getStockQuantity();
            if (stock <= 0) {
                adjustments.add(new CartDto.CartAdjustment(
                        line.getProductId(), "REMOVED_UNAVAILABLE", line.getQuantity(), 0));
                continue;
            }
            if (line.getQuantity() > stock) {
                adjustments.add(new CartDto.CartAdjustment(
                        line.getProductId(), "CAPPED", line.getQuantity(), stock));
                line.setQuantity(stock);
            }
        }
        List<CartDto.CartLineResponse> lines = cart.getLines().stream()
                .map(l -> lineResponse(l.getProduct(), l.getQuantity(), l.getProduct().getStockQuantity() > 0))
                .toList();
        return new HydrateResult(lines, adjustments);
    }

    private CartDto.CartLineResponse lineResponse(Product product, int qty, boolean selectable) {
        String imageUrl = productImages.findByProductIdOrderBySortOrderAsc(product.getId()).stream()
                .findFirst()
                .map(pi -> images.publicUrl(pi.getMedia()))
                .orElse(null);
        Integer stockQuantity = product.getStockQuantity() <= 5 ? product.getStockQuantity() : null;
        return new CartDto.CartLineResponse(
                product.getId(), qty, product.getName(), product.getBrand(),
                product.getPriceTtc(), product.getVatRate().getPercentage(),
                imageUrl, stockQuantity, selectable);
    }

    private CartDto.CartResponse toCartResponse(Cart cart, HydrateResult hydrated) {
        int itemCount = hydrated.lines().stream().mapToInt(CartDto.CartLineResponse::quantity).sum();
        return new CartDto.CartResponse(itemCount, cart.getVersion(), hydrated.lines(), hydrated.adjustments());
    }

    private record HydrateResult(List<CartDto.CartLineResponse> lines, List<CartDto.CartAdjustment> adjustments) {
    }
}
