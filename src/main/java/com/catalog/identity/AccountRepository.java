package com.catalog.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    @Query("select a from Account a where lower(a.email) = lower(:email)")
    Optional<Account> findByEmailIgnoreCase(@Param("email") String email);

    boolean existsByEmailIgnoreCase(String email);

    @Query("""
            select a from Account a
            where a.role in (com.catalog.identity.AccountRole.EMPLOYEE, com.catalog.identity.AccountRole.MANAGER, com.catalog.identity.AccountRole.ADMIN)
              and (:q is null or lower(a.email) like lower(concat('%', :q, '%'))
                   or lower(a.firstName) like lower(concat('%', :q, '%'))
                   or lower(a.lastName) like lower(concat('%', :q, '%')))
            order by a.email
            """)
    List<Account> searchStaff(@Param("q") String q);
}
