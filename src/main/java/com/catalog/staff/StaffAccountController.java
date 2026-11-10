package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/accounts")
public class StaffAccountController {

    private final StaffAccountService accounts;

    public StaffAccountController(StaffAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String q) {
        return accounts.list(q);
    }

    @PatchMapping("/{accountId}/role")
    public Map<String, Object> patchRole(@PathVariable UUID accountId, @RequestBody StaffAccountDto.PatchRoleRequest request) {
        return accounts.patchRole(accountId, request);
    }
}
