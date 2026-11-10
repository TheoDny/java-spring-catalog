package com.catalog.restock;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RestockOrderRepository extends JpaRepository<RestockOrder, UUID>, JpaSpecificationExecutor<RestockOrder> {

    Page<RestockOrder> findByStatusOrderByCreatedAtDesc(RestockStatus status, Pageable pageable);

    Page<RestockOrder> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("select r from RestockOrder r left join fetch r.lines where r.id = :id")
    java.util.Optional<RestockOrder> findFetchedById(@Param("id") UUID id);
}
