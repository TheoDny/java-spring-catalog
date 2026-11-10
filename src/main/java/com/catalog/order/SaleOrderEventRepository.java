package com.catalog.order;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleOrderEventRepository extends JpaRepository<SaleOrderEvent, UUID> {

    List<SaleOrderEvent> findBySaleOrderIdOrderByCreatedAtAsc(UUID saleOrderId);
}
