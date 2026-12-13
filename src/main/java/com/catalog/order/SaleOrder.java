package com.catalog.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.catalog.common.Ids;
import com.catalog.identity.Account;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "sale_orders")
public class SaleOrder {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "shopper_type", nullable = false)
    private ShopperType shopperType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Account customer;

    @Column(name = "shopper_email", nullable = false)
    private String shopperEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SaleOrderStatus status;

    @Column(name = "unpaid_token_hash", columnDefinition = "bytea")
    private byte[] unpaidTokenHash;

    @Column(name = "order_access_token_hash", columnDefinition = "bytea")
    private byte[] orderAccessTokenHash;

    @Column(name = "expires_at")
    private Instant expiresAt;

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

    @Column(name = "total_ht", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalHt;

    @Column(name = "total_vat", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalVat;

    @Column(name = "total_ttc", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalTtc;

    @Column(name = "cancellation_motive")
    private String cancellationMotive;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private Account cancelledBy;

    @Version
    private int version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "saleOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SaleOrderLine> lines = new ArrayList<>();

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.v7();
        }
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public ShopperType getShopperType() {
        return shopperType;
    }

    public void setShopperType(ShopperType shopperType) {
        this.shopperType = shopperType;
    }

    public Account getCustomer() {
        return customer;
    }

    public void setCustomer(Account customer) {
        this.customer = customer;
    }

    public String getShopperEmail() {
        return shopperEmail;
    }

    public void setShopperEmail(String shopperEmail) {
        this.shopperEmail = shopperEmail;
    }

    public SaleOrderStatus getStatus() {
        return status;
    }

    public void setStatus(SaleOrderStatus status) {
        this.status = status;
    }

    public byte[] getUnpaidTokenHash() {
        return unpaidTokenHash;
    }

    public void setUnpaidTokenHash(byte[] unpaidTokenHash) {
        this.unpaidTokenHash = unpaidTokenHash;
    }

    public byte[] getOrderAccessTokenHash() {
        return orderAccessTokenHash;
    }

    public void setOrderAccessTokenHash(byte[] orderAccessTokenHash) {
        this.orderAccessTokenHash = orderAccessTokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public String getAddressFullName() {
        return addressFullName;
    }

    public void setAddressFullName(String addressFullName) {
        this.addressFullName = addressFullName;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public void setAddressLine1(String addressLine1) {
        this.addressLine1 = addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public void setAddressLine2(String addressLine2) {
        this.addressLine2 = addressLine2;
    }

    public String getAddressCity() {
        return addressCity;
    }

    public void setAddressCity(String addressCity) {
        this.addressCity = addressCity;
    }

    public String getAddressPostalCode() {
        return addressPostalCode;
    }

    public void setAddressPostalCode(String addressPostalCode) {
        this.addressPostalCode = addressPostalCode;
    }

    public String getAddressCountry() {
        return addressCountry;
    }

    public void setAddressCountry(String addressCountry) {
        this.addressCountry = addressCountry;
    }

    public BigDecimal getTotalHt() {
        return totalHt;
    }

    public void setTotalHt(BigDecimal totalHt) {
        this.totalHt = totalHt;
    }

    public BigDecimal getTotalVat() {
        return totalVat;
    }

    public void setTotalVat(BigDecimal totalVat) {
        this.totalVat = totalVat;
    }

    public BigDecimal getTotalTtc() {
        return totalTtc;
    }

    public void setTotalTtc(BigDecimal totalTtc) {
        this.totalTtc = totalTtc;
    }

    public String getCancellationMotive() {
        return cancellationMotive;
    }

    public void setCancellationMotive(String cancellationMotive) {
        this.cancellationMotive = cancellationMotive;
    }

    public Account getCancelledBy() {
        return cancelledBy;
    }

    public void setCancelledBy(Account cancelledBy) {
        this.cancelledBy = cancelledBy;
    }

    public int getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<SaleOrderLine> getLines() {
        return lines;
    }
}
