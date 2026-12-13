package com.catalog.staff;

import com.catalog.identity.AccountRole;

public final class StaffInvitationDto {

    private StaffInvitationDto() {
    }

    public record CreateRequest(String email, AccountRole role) {
    }
}
