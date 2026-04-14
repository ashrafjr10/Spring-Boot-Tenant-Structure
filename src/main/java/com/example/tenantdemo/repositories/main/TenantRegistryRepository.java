package com.example.tenantdemo.repositories.main;

import com.example.tenantdemo.models.main.TenantRegistry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for the MAIN database — TenantRegistry lookup table.
 * Used by:
 *   - TenantSchemaValidator on startup (load all tenants)
 *   - Services to resolve tenantUuid + databaseName from a code
 */
@Repository
public interface TenantRegistryRepository extends JpaRepository<TenantRegistry, Long> {

    Optional<TenantRegistry> findByCode(String code);
}
