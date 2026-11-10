package com.catalog.homepage;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HomepageSelectionRepository extends JpaRepository<HomepageSelectionItem, Short> {

    List<HomepageSelectionItem> findAllByOrderBySortOrderAsc();
}
