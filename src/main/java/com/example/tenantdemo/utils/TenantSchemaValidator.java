package com.example.tenantdemo.utils;

import com.example.tenantdemo.config.TenantDatabaseConfig;
import com.example.tenantdemo.repositories.main.TenantRegistryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  TENANT SCHEMA VALIDATOR  (@Order(2) — runs after PostgresInitializer)
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Implements CommandLineRunner so it runs in a predictable order:
 *   Order(1) = PostgresInitializer  → ensures main DB exists
 *   Order(2) = TenantSchemaValidator → rebuilds EMF cache for all tenants
 *
 *  WHY THIS IS NEEDED:
 *   TenantDatabaseConfig caches EMFs in memory. When the application
 *   restarts, the cache is empty. This class re-populates it from the
 *   tenant_registries table so the first request to any tenant doesn't fail.
 * ═══════════════════════════════════════════════════════════════════
 */
@Component
@Order(2)
@RequiredArgsConstructor
public class TenantSchemaValidator implements CommandLineRunner {

    private final TenantRegistryRepository tenantRegistryRepository;
    private final TenantDatabaseConfig tenantDatabaseConfig;

    @Value("${packages-to-scan.tenant}")
    private String tenantPackages;

    @Override
    public void run(String... args) {
        System.out.println("🔍 Validating tenant schemas on startup...");

        tenantRegistryRepository.findAll().forEach(registry -> {
            String tenantUuid = registry.getTenantUuid();
            String dbName     = registry.getDatabaseName();

            try {
                tenantDatabaseConfig.getOrCreateTenantEntityManagerFactory(
                        tenantUuid, dbName, tenantPackages);
                System.out.println("✅ Schema validated for: " + dbName);
            } catch (Exception e) {
                System.err.println("❌ Schema validation failed for: " + dbName + " | " + e.getMessage());
            }
        });

        System.out.println("✅ Tenant schema validation complete.");
    }
}
