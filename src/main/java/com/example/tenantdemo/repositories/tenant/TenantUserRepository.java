package com.example.tenantdemo.repositories.tenant;

import com.example.tenantdemo.models.tenant.TenantUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Repository for the TENANT database — TenantUser table.
 *
 * ⚠️  Do NOT annotate with @Repository.
 *     This is NOT managed by the Spring container directly.
 *     It is instantiated dynamically by TenantTransactionalUtil.getRepository()
 *     using JpaRepositoryFactory with the tenant's EntityManager.
 *
 * Usage:
 *   tenantTransactionalUtil.executeInTenantContext(tenantUuid, dbName, em -> {
 *       TenantUserRepository repo = tenantTransactionalUtil.getRepository(em, TenantUserRepository.class);
 *       return repo.findByEmail("user@example.com");
 *   });
 */
public interface TenantUserRepository extends JpaRepository<TenantUser, Long> {

    Optional<TenantUser> findByEmail(String email);

    boolean existsByEmail(String email);
}
