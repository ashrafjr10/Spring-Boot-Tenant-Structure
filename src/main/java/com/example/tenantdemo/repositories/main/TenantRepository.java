package com.example.tenantdemo.repositories.main;

import com.example.tenantdemo.models.main.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository for the MAIN database — Tenant table.
 * Spring Data wires this to the mainEntityManagerFactory bean.
 */
@Repository
public interface TenantRepository extends JpaRepository<Tenant, Long> {

    Optional<Tenant> findByTenantCode(String tenantCode);

    boolean existsByDatabaseName(String databaseName);

    boolean existsByPhoneNumber(String phoneNumber);

    boolean existsByEmail(String email);

    boolean existsByTenantCode(String tenantCode);
}
