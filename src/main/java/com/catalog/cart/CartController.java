package com.catalog.cart;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.catalog.common.SecurityHelper;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @PostMapping("/validate")
    public CartDto.ValidateResponse validate(@RequestBody CartDto.ValidateRequest request) {
        return cartService.validate(request.lines());
    }

    @GetMapping
    public CartDto.CartResponse getCart() {
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        return cartService.getOrCreate(accountId);
    }

    @PostMapping("/lines")
    public CartDto.CartResponse addLine(@RequestBody CartDto.AddLineRequest request) {
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        return cartService.addLine(accountId, request.productId(), request.quantity());
    }

    @PatchMapping("/lines/{productId}")
    public CartDto.CartResponse patchLine(@PathVariable UUID productId, @RequestBody CartDto.PatchLineRequest request) {
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        return cartService.patchLine(accountId, productId, request.quantity());
    }

    @DeleteMapping("/lines/{productId}")
    public CartDto.CartResponse removeLine(@PathVariable UUID productId) {
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        return cartService.removeLine(accountId, productId);
    }

    @PostMapping("/merge")
    public CartDto.CartResponse merge(@RequestBody CartDto.MergeRequest request) {
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        return cartService.merge(accountId, request.lines());
    }
}
