package com.catalog.homepage;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HomepageCarouselRepository extends JpaRepository<HomepageCarouselItem, UUID> {

    List<HomepageCarouselItem> findAllByOrderBySortOrderAsc();
}
