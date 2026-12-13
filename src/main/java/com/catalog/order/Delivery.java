package com.catalog.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.catalog.common.Ids;
import com.catalog.identity.Account;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    private UUID id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "sale_order_id", unique = true)
    private SaleOrder saleOrder;

    @Column(nullable = false, unique = true)
    private String reference;

    @Column(nullable = false)
    private String status;

    @Column(name = "service_label", nullable = false)
    private String serviceLabel = "Internal simulated delivery";

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal fee = BigDecimal.ZERO;

    @Column(name = "address_full_name", nullable = false)
    private String addressFullName;

    @Column(name = "address_line1", nullable = false)
    private String addressLine1;

    @Column(name = "address_line2")
    private String addressLine2;

    @Column(name = "address_city", nullable = false)
    private String addressCity;

    @Column(name = "address_postal_code", nullable = false)
    private String addressPostalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "address_country", nullable = false, length = 2)
    private String addressCountry = "FR";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "preparing_by")
    private Account preparingBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatched_by")
    private Account dispatchedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delivered_by")
    private Account deliveredBy;

    @Column(name = "preparing_at")
    private Instant preparingAt;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_motive")
    private String cancellationMotive;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.v7();
        }
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public SaleOrder getSaleOrder() {
        return saleOrder;
    }

    public void setSaleOrder(SaleOrder saleOrder) {
        this.saleOrder = saleOrder;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getServiceLabel() {
        return serviceLabel;
    }

    public void setServiceLabel(String serviceLabel) {
        this.serviceLabel = serviceLabel;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public Account getPreparingBy() {
        return preparingBy;
    }

    public void setPreparingBy(Account preparingBy) {
        this.preparingBy = preparingBy;
    }

    public Account getDispatchedBy() {
        return dispatchedBy;
    }

    public void setDispatchedBy(Account dispatchedBy) {
        this.dispatchedBy = dispatchedBy;
    }

    public Account getDeliveredBy() {
        return deliveredBy;
    }

    public void setDeliveredBy(Account deliveredBy) {
        this.deliveredBy = deliveredBy;
    }

    public Instant getPreparingAt() {
        return preparingAt;
    }

    public void setPreparingAt(Instant preparingAt) {
        this.preparingAt = preparingAt;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }

    public void setDispatchedAt(Instant dispatchedAt) {
        this.dispatchedAt = dispatchedAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void setCancelledAt(Instant cancelledAt) {
        this.cancelledAt = cancelledAt;
    }

    public String getCancellationMotive() {
        return cancellationMotive;
    }

    public void setCancellationMotive(String cancellationMotive) {
        this.cancellationMotive = cancellationMotive;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setAddressFullName(String addressFullName) {
        this.addressFullName = addressFullName;
    }

    public void setAddressLine1(String addressLine1) {
        this.addressLine1 = addressLine1;
    }

    public void setAddressLine2(String addressLine2) {
        this.addressLine2 = addressLine2;
    }

    public void setAddressCity(String addressCity) {
        this.addressCity = addressCity;
    }

    public void setAddressPostalCode(String addressPostalCode) {
        this.addressPostalCode = addressPostalCode;
    }

    public void setAddressCountry(String addressCountry) {
        this.addressCountry = addressCountry;
    }
}
