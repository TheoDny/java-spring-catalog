package com.catalog.account;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return accountService.overview();
    }

    @GetMapping("/addresses")
    public Map<String, Object> addresses() {
        return accountService.listAddresses();
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody AddressDto.AddressRequest request) {
        return accountService.createAddress(request);
    }

    @PatchMapping("/addresses/{addressId}")
    public Map<String, Object> patch(@PathVariable UUID addressId, @RequestBody AddressDto.PatchAddressRequest request) {
        return accountService.patchAddress(addressId, request);
    }

    @DeleteMapping("/addresses/{addressId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID addressId) {
        accountService.deleteAddress(addressId);
    }

    @PostMapping("/addresses/{addressId}/default")
    public Map<String, Object> setDefault(@PathVariable UUID addressId) {
        return accountService.setDefault(addressId);
    }
}
