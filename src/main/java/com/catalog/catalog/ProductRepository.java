package com.catalog.catalog;

import java.util.List;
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

    /** Assigned-product totals keyed by leaf `categoryId` (one query for the staff tree). */
    @Query("select p.category.id as categoryId, count(p.id) as productCount from Product p group by p.category.id")
    List<CategoryProductCount> countGroupedByCategoryId();

    interface CategoryProductCount {
        UUID getCategoryId();

        long getProductCount();
    }
}
