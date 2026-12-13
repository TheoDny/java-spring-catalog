package com.catalog.staff;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLog;
import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogKind;
import com.catalog.audit.ApplicationLogRepository;
import com.catalog.common.SecurityHelper;
import com.catalog.common.api.PageResponse;
import com.catalog.common.api.Pagination;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

@Service
public class StaffLogService {

    private static final int PAGE_SIZE = 50;

    private final ApplicationLogRepository logs;

    public StaffLogService(ApplicationLogRepository logs) {
        this.logs = logs;
    }

    @Transactional(readOnly = true)
    public PageResponse<Map<String, Object>> list(
            String kind,
            String action,
            String resourceType,
            LocalDate from,
            LocalDate to,
            String q,
            int page) {
        SecurityHelper.requireManagerPlus();
        ApplicationLogKind kindEnum = parseEnum(kind, ApplicationLogKind.class, "Invalid kind.");
        ApplicationLogAction actionEnum = parseEnum(action, ApplicationLogAction.class, "Invalid action.");
        Instant fromInstant = from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toInstant = to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        String query = q == null || q.isBlank() ? null : q.trim();
        String resource = resourceType == null || resourceType.isBlank() ? null : resourceType.trim();
        Specification<ApplicationLog> spec = listSpec(kindEnum, actionEnum, resource, fromInstant, toInstant, query);
        Page<ApplicationLog> result = Pagination.load(
                page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "createdAt"), p -> logs.findAll(spec, p));
        return Pagination.of(
                page, PAGE_SIZE, result.getTotalElements(), result.getContent().stream().map(this::row).toList());
    }

    private Specification<ApplicationLog> listSpec(
            ApplicationLogKind kind,
            ApplicationLogAction action,
            String resourceType,
            Instant from,
            Instant to,
            String q) {
        return (root, query, cb) -> {
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("actor", JoinType.LEFT);
            }
            List<Predicate> predicates = new ArrayList<>();
            if (kind != null) {
                predicates.add(cb.equal(root.get("kind"), kind));
            }
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (resourceType != null) {
                predicates.add(cb.equal(root.get("resourceType"), resourceType));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), to));
            }
            if (q != null) {
                predicates.add(cb.like(cb.lower(root.get("actor").get("email")), "%" + q.toLowerCase() + "%"));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Map<String, Object> row(ApplicationLog log) {
        Map<String, Object> map = new HashMap<>();
        Account actor = log.getActor();
        map.put("id", log.getId());
        map.put("createdAt", log.getCreatedAt());
        map.put("kind", log.getKind().name());
        map.put("actorKind", log.getActorKind().name());
        map.put("actorAccountId", actor == null ? null : actor.getId());
        map.put("actorEmail", actor == null ? null : actor.getEmail());
        map.put("action", log.getAction().name());
        map.put("resourceType", log.getResourceType());
        map.put("resourceId", log.getResourceId());
        map.put("summary", log.getSummary());
        map.put("httpMethod", log.getHttpMethod());
        map.put("httpPath", log.getHttpPath());
        map.put("httpStatus", log.getHttpStatus());
        map.put("errorCode", log.getErrorCode());
        if (log.getKind() == ApplicationLogKind.ERROR) {
            map.put("stackTrace", log.getStackTrace());
        }
        return map;
    }

    private static <E extends Enum<E>> E parseEnum(String raw, Class<E> type, String message) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (IllegalArgumentException ex) {
            throw Errors.validation(message);
        }
    }
}
