package com.example.tenantdemo.models.main;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * MAIN DB TABLE: tenants
 *
 * Represents a single registered tenant (e.g., a company / school group).
 * Each tenant gets its own isolated PostgreSQL database.
 *
 * ─────────────────────────────────────────────────
 * HOW TO ADD A NEW TENANT:
 *   1. POST /api/tenants/register   with name, phone, email, databaseName
 *   2. TenantService calls TenantSetupUtil.setupTenantDatabase()
 *      -> creates the new PostgreSQL database
 *      -> creates EntityManagerFactory pointing to it
 *      -> creates tenant-specific tables via Hibernate DDL
 *   3. A TenantRegistry row is saved so the system can reconnect on restart.
 * ─────────────────────────────────────────────────
 */
@Entity
@Table(name = "tenants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Tenant extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long tenantId;

    /** Human-readable name of the tenant organization */
    @NotBlank(message = "Tenant name is required")
    private String tenantName;

    /**
     * Unique, auto-generated code (e.g. "ABC_TN_123").
     * Used as a key in API paths.
     */
    @Column(nullable = false, unique = true)
    private String tenantCode;

    @NotBlank(message = "Phone number is required")
    @Column(unique = true)
    private String phoneNumber;

    @NotBlank(message = "Email is required")
    @Column(unique = true)
    private String email;

    /**
     * UUID assigned at registration — stored in the JWT so every
     * request knows which tenant database to hit.
     */
    @NotBlank(message = "Tenant UUID is required")
    @Column(nullable = false, unique = true)
    private String tenantUuid;

    /**
     * Actual PostgreSQL database name created for this tenant.
     * Max 50 chars, must be a valid identifier.
     */
    @NotBlank(message = "Database name is required")
    @Size(max = 50)
    @Column(nullable = false, unique = true)
    private String databaseName;
}
