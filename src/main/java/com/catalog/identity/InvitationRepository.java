package com.catalog.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    @Query("select i from Invitation i where i.tokenHash = :hash")
    Optional<Invitation> findByTokenHash(@Param("hash") byte[] hash);

    @Query("select i from Invitation i where lower(i.email) = lower(:email) and i.status = com.catalog.identity.InvitationStatus.PENDING")
    Optional<Invitation> findPendingByEmail(@Param("email") String email);

    List<Invitation> findAllByOrderByCreatedAtDesc();
}
