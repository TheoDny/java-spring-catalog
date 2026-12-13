package com.catalog.staff;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.AccountRole;

@Service
public class StaffAccountService {

    private final AccountRepository accounts;

    private final ApplicationLogService applicationLogs;

    public StaffAccountService(AccountRepository accounts, ApplicationLogService applicationLogs) {
        this.accounts = accounts;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> list(String q) {
        SecurityHelper.requireAdmin();
        // Hibernate binds a missing `q` as null; PostgreSQL then types `'%'||?||'%'` as bytea
        // and `lower(bytea)` fails. Empty string keeps the LIKE as text (`%%` = match all).
        String term = q == null ? "" : q;
        List<Map<String, Object>> items = accounts.searchStaff(term).stream().map(this::row).toList();
        return Map.of("items", items);
    }

    @Transactional
    public Map<String, Object> patchRole(UUID accountId, StaffAccountDto.PatchRoleRequest request) {
        SecurityHelper.requireAdmin();
        UUID self = SecurityHelper.requirePrincipal().accountId();
        if (accountId.equals(self)) {
            throw Errors.forbidden();
        }
        Account account = accounts.findById(accountId).orElseThrow(Errors::notFound);
        if (!account.getRole().isStaff() || request.role() == AccountRole.ADMIN) {
            throw Errors.forbidden();
        }
        if (request.version() != account.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        account.setRole(request.role());
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ACCOUNT_ROLE_CHANGED,
                ApplicationLogResources.ACCOUNT,
                account.getId(),
                "Changed staff role to " + request.role().name() + ".");
        return row(account);
    }

    private Map<String, Object> row(Account account) {
        return Map.of(
                "id", account.getId(),
                "email", account.getEmail(),
                "firstName", account.getFirstName(),
                "lastName", account.getLastName(),
                "role", account.getRole().name(),
                "version", account.getVersion());
    }
}
