package com.catalog.staff;

import com.catalog.identity.AccountRole;

public final class StaffAccountDto {

    private StaffAccountDto() {
    }

    public record PatchRoleRequest(AccountRole role, int version) {
    }
}
