package com.catalog.audit;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ApplicationLogRepository
        extends JpaRepository<ApplicationLog, UUID>, JpaSpecificationExecutor<ApplicationLog> {
}
