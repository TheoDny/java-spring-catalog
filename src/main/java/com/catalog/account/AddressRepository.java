package com.catalog.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, UUID> {

    List<Address> findByAccountIdOrderByDefaultAddressDescCreatedAtAsc(UUID accountId);

    long countByAccountId(UUID accountId);

    Optional<Address> findByAccountIdAndDefaultAddressTrue(UUID accountId);
}
