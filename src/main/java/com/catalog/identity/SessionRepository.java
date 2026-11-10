package com.catalog.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessionRepository extends JpaRepository<Session, UUID> {

    @Query("select s from Session s join fetch s.account where s.secretHash = :hash")
    Optional<Session> findBySecretHash(@Param("hash") byte[] hash);

    List<Session> findByAccountIdAndRevokedAtIsNullOrderByStartedAtDesc(UUID accountId);
}
