package com.catalog.catalog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VatRateRepository extends JpaRepository<VatRate, UUID> {

    @Query("select v from VatRate v where lower(v.name) = lower(:name)")
    Optional<VatRate> findByNameIgnoreCase(@Param("name") String name);

    List<VatRate> findAllByOrderByNameAsc();
}
