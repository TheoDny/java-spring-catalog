package com.catalog.audit;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.identity.CatalogPrincipal;

@Service
public class ApplicationLogService {

    private static final Logger log = LoggerFactory.getLogger(ApplicationLogService.class);

    private final ApplicationLogRepository logs;
    private final AccountRepository accounts;

    public ApplicationLogService(ApplicationLogRepository logs, AccountRepository accounts) {
        this.logs = logs;
        this.accounts = accounts;
    }

    @Transactional
    public void recordCurrentActorAudit(
            ApplicationLogAction action, String resourceType, UUID resourceId, String summary) {
        CatalogPrincipal principal = SecurityHelper.optionalPrincipal();
        if (principal == null) {
            persistAudit(ApplicationLogActorKind.GUEST, null, action, resourceType, resourceId, summary);
            return;
        }
        persistAudit(ApplicationLogActorKind.ACCOUNT, principal.accountId(), action, resourceType, resourceId, summary);
    }

    @Transactional
    public void recordAudit(
            ApplicationLogActorKind actorKind,
            UUID actorAccountId,
            ApplicationLogAction action,
            String resourceType,
            UUID resourceId,
            String summary) {
        persistAudit(actorKind, actorAccountId, action, resourceType, resourceId, summary);
    }

    /**
     * Survives a rolled-back caller transaction (failed login).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAuditIsolated(
            ApplicationLogActorKind actorKind,
            UUID actorAccountId,
            ApplicationLogAction action,
            String resourceType,
            UUID resourceId,
            String summary) {
        persistAudit(actorKind, actorAccountId, action, resourceType, resourceId, summary);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordError(
            ApplicationLogAction action,
            ApplicationLogActorKind actorKind,
            UUID actorAccountId,
            String resourceType,
            UUID resourceId,
            String summary,
            String httpMethod,
            String httpPath,
            Integer httpStatus,
            ErrorCode errorCode,
            Throwable exception) {
        try {
            ApplicationLog row = new ApplicationLog();
            row.setKind(ApplicationLogKind.ERROR);
            row.setActorKind(actorKind);
            if (actorKind == ApplicationLogActorKind.ACCOUNT && actorAccountId != null) {
                Account actor = accounts.getReferenceById(actorAccountId);
                row.setActor(actor);
            }
            row.setAction(action);
            row.setResourceType(blankToNull(resourceType));
            row.setResourceId(resourceId);
            row.setSummary(truncate(summary, ApplicationLog.SUMMARY_MAX));
            row.setHttpMethod(blankToNull(httpMethod));
            row.setHttpPath(truncateNullable(stripQuery(httpPath), ApplicationLog.HTTP_PATH_MAX));
            row.setHttpStatus(httpStatus);
            row.setErrorCode(errorCode == null ? null : errorCode.name());
            if (exception != null) {
                row.setStackTrace(stackTrace(exception));
            }
            logs.save(row);
        } catch (RuntimeException ex) {
            log.warn("Failed to persist application error log", ex);
        }
    }

    private void persistAudit(
            ApplicationLogActorKind actorKind,
            UUID actorAccountId,
            ApplicationLogAction action,
            String resourceType,
            UUID resourceId,
            String summary) {
        ApplicationLog row = new ApplicationLog();
        row.setKind(ApplicationLogKind.AUDIT);
        row.setActorKind(actorKind);
        if (actorKind == ApplicationLogActorKind.ACCOUNT && actorAccountId != null) {
            row.setActor(accounts.getReferenceById(actorAccountId));
        }
        row.setAction(action);
        row.setResourceType(blankToNull(resourceType));
        row.setResourceId(resourceId);
        row.setSummary(truncate(summary, ApplicationLog.SUMMARY_MAX));
        logs.save(row);
    }

    static String stripQuery(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        int q = path.indexOf('?');
        return q < 0 ? path : path.substring(0, q);
    }

    static String stackTrace(Throwable exception) {
        StringWriter writer = new StringWriter();
        exception.printStackTrace(new PrintWriter(writer));
        return truncate(writer.toString(), ApplicationLog.STACK_TRACE_MAX);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private static String truncateNullable(String value, int max) {
        if (value == null) {
            return null;
        }
        return truncate(value, max);
    }

    private static String truncate(String value, int max) {
        if (value == null || value.isBlank()) {
            return "n/a";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
