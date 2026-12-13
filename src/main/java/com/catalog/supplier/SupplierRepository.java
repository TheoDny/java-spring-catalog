package com.catalog.supplier;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, UUID> {

    @Query("select s from Supplier s where lower(s.name) = lower(:name)")
    Optional<Supplier> findByNameIgnoreCase(@Param("name") String name);

    @Query("select s from Supplier s where lower(s.name) like lower(concat('%', :q, '%'))")
    Page<Supplier> search(@Param("q") String q, Pageable pageable);

    Page<Supplier> findAllByOrderByNameAsc(Pageable pageable);
}
