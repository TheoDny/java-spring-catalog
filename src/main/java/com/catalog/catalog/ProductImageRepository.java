package com.catalog.catalog;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductImageRepository extends JpaRepository<ProductImage, UUID> {

    @Query("""
            select pi from ProductImage pi
            join fetch pi.media
            where pi.product.id = :productId
            order by pi.sortOrder asc
            """)
    List<ProductImage> findByProductIdOrderBySortOrderAsc(@Param("productId") UUID productId);

    int countByProductId(UUID productId);
}
