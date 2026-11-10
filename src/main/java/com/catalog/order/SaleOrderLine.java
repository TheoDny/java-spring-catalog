package com.catalog.order;

import java.math.BigDecimal;
import java.util.UUID;

import com.catalog.catalog.Product;
import com.catalog.common.Ids;
import com.catalog.storage.Media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "sale_order_lines")
public class SaleOrderLine {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "sale_order_id")
    private SaleOrder saleOrder;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    private String sku;
    private String name;
    private String brand;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_media_id")
    private Media image;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_ttc", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitTtc;

    @Column(name = "vat_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal vatPercentage;

    @Column(name = "unit_ht", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitHt;

    @Column(name = "line_ht", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineHt;

    @Column(name = "line_vat", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineVat;

    @Column(name = "line_ttc", nullable = false, precision = 12, scale = 2)
    private BigDecimal lineTtc;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.v7();
        }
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

    public short getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(short sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public Media getImage() {
        return image;
    }

    public void setImage(Media image) {
        this.image = image;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public BigDecimal getUnitTtc() {
        return unitTtc;
    }

    public void setUnitTtc(BigDecimal unitTtc) {
        this.unitTtc = unitTtc;
    }

    public BigDecimal getVatPercentage() {
        return vatPercentage;
    }

    public void setVatPercentage(BigDecimal vatPercentage) {
        this.vatPercentage = vatPercentage;
    }

    public BigDecimal getUnitHt() {
        return unitHt;
    }

    public void setUnitHt(BigDecimal unitHt) {
        this.unitHt = unitHt;
    }

    public BigDecimal getLineHt() {
        return lineHt;
    }

    public void setLineHt(BigDecimal lineHt) {
        this.lineHt = lineHt;
    }

    public BigDecimal getLineVat() {
        return lineVat;
    }

    public void setLineVat(BigDecimal lineVat) {
        this.lineVat = lineVat;
    }

    public BigDecimal getLineTtc() {
        return lineTtc;
    }

    public void setLineTtc(BigDecimal lineTtc) {
        this.lineTtc = lineTtc;
    }
}
