package com.catalog.checkout;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {

    private final CheckoutService checkout;

    public CheckoutController(CheckoutService checkout) {
        this.checkout = checkout;
    }

    @PostMapping("/preview")
    public CheckoutDto.PreviewResponse preview(@RequestBody CheckoutDto.CheckoutRequest request) {
        return checkout.preview(request);
    }

    @PostMapping("/preorders")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createPreorder(@RequestBody CheckoutDto.CheckoutRequest request) {
        CheckoutDto.PreorderResponse response = checkout.createPreorder(request);
        java.util.Map<String, Object> body = new java.util.HashMap<>(response.order());
        if (response.unpaidToken() != null) {
            body.put("unpaidToken", response.unpaidToken());
        }
        return body;
    }
}
