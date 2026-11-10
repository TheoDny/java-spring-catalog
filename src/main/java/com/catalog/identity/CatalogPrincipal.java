package com.catalog.identity;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.AuthenticatedPrincipal;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

public record CatalogPrincipal(UUID accountId, UUID sessionId, AccountRole role, String email)
        implements AuthenticatedPrincipal {

    public Collection<? extends GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    public boolean isCustomer() {
        return role == AccountRole.CUSTOMER;
    }

    public boolean isEmployeePlus() {
        return role.isEmployeePlus();
    }

    public boolean isManagerPlus() {
        return role.isManagerPlus();
    }

    public boolean isAdmin() {
        return role == AccountRole.ADMIN;
    }

    @Override
    public String getName() {
        return accountId.toString();
    }
}
