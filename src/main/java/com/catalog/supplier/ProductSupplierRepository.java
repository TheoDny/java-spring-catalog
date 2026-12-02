package com.catalog.supplier;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductSupplierRepository extends JpaRepository<ProductSupplier, ProductSupplierId> {

    boolean existsByIdProductIdAndIdSupplierId(UUID productId, UUID supplierId);

    void deleteByIdProductIdAndIdSupplierId(UUID productId, UUID supplierId);

    @Query("select ps from ProductSupplier ps where ps.id.supplierId = :supplierId")
    List<ProductSupplier> findBySupplierId(UUID supplierId);

    @Query("select ps from ProductSupplier ps where ps.id.productId = :productId")
    List<ProductSupplier> findByProductId(UUID productId);

    long countByIdProductId(UUID productId);

    long countByIdSupplierId(UUID supplierId);
}
