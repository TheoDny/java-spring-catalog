package com.catalog.mail;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboundEmailRepository extends JpaRepository<OutboundEmail, UUID> {
}
