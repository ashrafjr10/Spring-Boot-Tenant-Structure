package com.example.tenantdemo.utils;

import com.example.tenantdemo.config.TenantDatabaseConfig;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.stereotype.Component;

import java.util.function.Function;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  TENANT TRANSACTIONAL UTILITY
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Thin wrapper around TenantDatabaseConfig.executeInTenantContext().
 *  Inject this into your services instead of TenantDatabaseConfig directly.
 *
 *  TWO MAIN METHODS:
 *
 *  1. executeInTenantContext(tenantUuid, dbName, em -> { ... })
 *     Runs any operation in a managed transaction for the tenant DB.
 *
 *  2. getRepository(em, MyTenantRepository.class)
 *     Dynamically creates a JpaRepository backed by the tenant EntityManager.
 *
 *  EXAMPLE USAGE IN A SERVICE:
 *  ┌──────────────────────────────────────────────────────────────┐
 *  │  // Fetch tenant registry first (from main DB)              │
 *  │  TenantRegistry reg = tenantRegistryRepo.findByCode(code);  │
 *  │                                                              │
 *  │  // Run query in tenant DB                                  │
 *  │  List<TenantUser> users =                                   │
 *  │    util.executeInTenantContext(reg.getTenantUuid(),          │
 *  │                                reg.getDatabaseName(), em -> {│
 *  │      TenantUserRepository repo =                            │
 *  │          util.getRepository(em, TenantUserRepository.class); │
 *  │      return repo.findAll();                                  │
 *  │  });                                                         │
 *  └──────────────────────────────────────────────────────────────┘
 * ═══════════════════════════════════════════════════════════════════
 */
@Component
@RequiredArgsConstructor
public class TenantTransactionalUtil {

    private final TenantDatabaseConfig tenantDatabaseConfig;

    /**
     * Execute any operation inside a managed transaction for the given tenant.
     *
     * @param tenantUuid  UUID of the tenant (EMF cache key)
     * @param dbName      PostgreSQL DB name (for error messages)
     * @param operation   Lambda receiving an EntityManager; should return a result
     */
    public <T> T executeInTenantContext(
            String tenantUuid, String dbName, Function<EntityManager, T> operation) {
        return tenantDatabaseConfig.executeInTenantContext(tenantUuid, dbName, operation);
    }

    /**
     * Dynamically creates a Spring Data JpaRepository instance backed by
     * the provided tenant EntityManager.
     *
     * ⚠️  The repository interface must NOT be a Spring-managed bean (@Repository).
     *     It is instantiated fresh per call via JpaRepositoryFactory.
     *
     * @param em                  EntityManager from the tenant context
     * @param repositoryInterface the JpaRepository sub-interface to instantiate
     */
    public <T, R extends JpaRepository<T, ?>> R getRepository(
            EntityManager em, Class<R> repositoryInterface) {
        return new JpaRepositoryFactory(em).getRepository(repositoryInterface);
    }
}
