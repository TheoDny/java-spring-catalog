package com.catalog.audit;

import java.time.Instant;
import java.util.UUID;

import com.catalog.common.Ids;
import com.catalog.identity.Account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_logs")
public class ApplicationLog {

    public static final int STACK_TRACE_MAX = 8000;
    public static final int SUMMARY_MAX = 500;
    public static final int HTTP_PATH_MAX = 500;

    @Id
    private UUID id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationLogKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_kind", nullable = false)
    private ApplicationLogActorKind actorKind;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_account_id")
    private Account actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ApplicationLogAction action;

    @Column(name = "resource_type")
    private String resourceType;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(nullable = false)
    private String summary;

    @Column(name = "http_method")
    private String httpMethod;

    @Column(name = "http_path")
    private String httpPath;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "error_code")
    private String errorCode;

    @Column(name = "stack_trace", columnDefinition = "text")
    private String stackTrace;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.v7();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public ApplicationLogKind getKind() {
        return kind;
    }

    public void setKind(ApplicationLogKind kind) {
        this.kind = kind;
    }

    public ApplicationLogActorKind getActorKind() {
        return actorKind;
    }

    public void setActorKind(ApplicationLogActorKind actorKind) {
        this.actorKind = actorKind;
    }

    public Account getActor() {
        return actor;
    }

    public void setActor(Account actor) {
        this.actor = actor;
    }

    public ApplicationLogAction getAction() {
        return action;
    }

    public void setAction(ApplicationLogAction action) {
        this.action = action;
    }

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public void setResourceId(UUID resourceId) {
        this.resourceId = resourceId;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public String getHttpPath() {
        return httpPath;
    }

    public void setHttpPath(String httpPath) {
        this.httpPath = httpPath;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public void setHttpStatus(Integer httpStatus) {
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    public String getStackTrace() {
        return stackTrace;
    }

    public void setStackTrace(String stackTrace) {
        this.stackTrace = stackTrace;
    }
}
