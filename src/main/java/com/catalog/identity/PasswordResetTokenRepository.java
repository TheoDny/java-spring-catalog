package com.catalog.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    @Query("select t from PasswordResetToken t join fetch t.account where t.tokenHash = :hash")
    Optional<PasswordResetToken> findByTokenHash(@Param("hash") byte[] hash);

    List<PasswordResetToken> findByAccountIdAndUsedAtIsNull(UUID accountId);
}
