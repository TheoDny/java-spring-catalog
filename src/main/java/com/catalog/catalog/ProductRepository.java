package com.catalog.catalog;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    @Query("select p from Product p where lower(p.sku) = lower(:sku)")
    Optional<Product> findBySkuIgnoreCase(@Param("sku") String sku);

    boolean existsByCategoryId(UUID categoryId);

    long countByVatRateId(UUID vatRateId);
}
