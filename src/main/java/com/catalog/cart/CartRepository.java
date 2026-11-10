package com.catalog.cart;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CartRepository extends JpaRepository<Cart, UUID> {

    @Query("select c from Cart c left join fetch c.lines l left join fetch l.product where c.account.id = :accountId")
    Optional<Cart> findFetchedByAccountId(UUID accountId);

    Optional<Cart> findByAccountId(UUID accountId);
}
