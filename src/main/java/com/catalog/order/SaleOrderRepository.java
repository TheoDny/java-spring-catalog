package com.catalog.order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SaleOrderRepository extends JpaRepository<SaleOrder, UUID>, JpaSpecificationExecutor<SaleOrder> {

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
            order by o.expiresAt asc
            """)
    List<SaleOrder> findCustomerPreorders(@Param("customerId") UUID customerId);

    @Query("select o from SaleOrder o where o.unpaidTokenHash = :hash")
    Optional<SaleOrder> findByUnpaidTokenHash(@Param("hash") byte[] hash);

    @Query("select o from SaleOrder o where o.orderAccessTokenHash = :hash")
    Optional<SaleOrder> findByAccessTokenHash(@Param("hash") byte[] hash);

    List<SaleOrder> findByStatusAndExpiresAtBefore(SaleOrderStatus status, java.time.Instant expiresAt);

    @Query("select o from SaleOrder o join fetch o.lines l join fetch l.product where o.id = :id")
    java.util.Optional<SaleOrder> findFetchedById(@Param("id") UUID id);

    @Query("select o from SaleOrder o join fetch o.lines where o.id = :id and o.customer.id = :customerId")
    java.util.Optional<SaleOrder> findCustomerOrder(@Param("id") UUID id, @Param("customerId") UUID customerId);

    Optional<SaleOrder> findFirstByCustomer_IdAndStatusInOrderByCreatedAtDesc(
            UUID customerId, java.util.Collection<SaleOrderStatus> statuses);
}
