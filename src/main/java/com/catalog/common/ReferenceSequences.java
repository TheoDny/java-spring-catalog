package com.catalog.common;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

@Component
public class ReferenceSequences {

    private final EntityManager entityManager;

    public ReferenceSequences(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public String nextSaleOrderReference() {
        return format("SO", "sale_order_ref_seq");
    }

    public String nextDeliveryReference() {
        return format("DL", "delivery_ref_seq");
    }

    public String nextRestockReference() {
        return format("RS", "restock_ref_seq");
    }

    private String format(String prefix, String sequence) {
        Query query = entityManager.createNativeQuery("SELECT nextval('" + sequence + "')");
        Number value = (Number) query.getSingleResult();
        return prefix + "-" + String.format("%06d", value.longValue());
    }
}
