package com.catalog.catalog;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    Optional<Category> findBySlug(String slug);

    List<Category> findAllByOrderByLevelAscNameAsc();
    
    List<Category> findAllByLevelOrderByNameAsc(int level);

    boolean existsByParentId(UUID parentId);

    @Query("select c from Category c where "
            + "(:parentId is null and c.parent is null or c.parent.id = :parentId) "
            + "and lower(c.name) = lower(:name)")
    Optional<Category> findSiblingByName(@Param("parentId") UUID parentId, @Param("name") String name);
}
