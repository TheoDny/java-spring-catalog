package com.catalog.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.catalog.common.error.Errors;
import com.catalog.identity.AccountRole;
import com.catalog.identity.CatalogPrincipal;

public final class SecurityHelper {

    private SecurityHelper() {
    }

    public static CatalogPrincipal requirePrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CatalogPrincipal principal)) {
            throw Errors.unauthenticated();
        }
        return principal;
    }

    public static CatalogPrincipal optionalPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CatalogPrincipal principal)) {
            return null;
        }
        return principal;
    }

    public static void requireCustomer() {
        if (!requirePrincipal().isCustomer()) {
            throw Errors.forbidden();
        }
    }

    public static void requireEmployeePlus() {
        if (!requirePrincipal().isEmployeePlus()) {
            throw Errors.forbidden();
        }
    }

    public static void requireManagerPlus() {
        if (!requirePrincipal().isManagerPlus()) {
            throw Errors.forbidden();
        }
    }

    public static void requireAdmin() {
        if (!requirePrincipal().isAdmin()) {
            throw Errors.forbidden();
        }
    }

    public static void requireRole(AccountRole... allowed) {
        AccountRole role = requirePrincipal().role();
        for (AccountRole r : allowed) {
            if (r == role) {
                return;
            }
        }
        throw Errors.forbidden();
    }
}
