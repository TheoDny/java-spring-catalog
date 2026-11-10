package com.catalog.order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleOrderRepository extends JpaRepository<SaleOrder, UUID> {

    @Query("""
            select o from SaleOrder o
            where o.shopperType = com.catalog.order.ShopperType.GUEST
              and o.status = com.catalog.order.SaleOrderStatus.PREORDER
              and lower(o.shopperEmail) = lower(:email)
            """)
    Optional<SaleOrder> findGuestPreorderByEmail(@Param("email") String email);

    @Query("""
            select o from SaleOrder o
            where o.customer.id = :customerId
              and o.status = com.catalog.order.SaleOrderStatus.PREORDER
            """)
    Optional<SaleOrder> findCustomerPreorder(@Param("customerId") UUID customerId);

    @Query("select o from SaleOrder o where o.unpaidTokenHash = :hash")
    Optional<SaleOrder> findByUnpaidTokenHash(@Param("hash") byte[] hash);

    @Query("select o from SaleOrder o where o.orderAccessTokenHash = :hash")
    Optional<SaleOrder> findByAccessTokenHash(@Param("hash") byte[] hash);

  List<SaleOrder> findByStatusAndExpiresAtBefore(SaleOrderStatus status, java.time.Instant expiresAt);
}
