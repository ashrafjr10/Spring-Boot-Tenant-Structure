package com.example.tenantdemo.models.main;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * MAIN DB TABLE: tenant_registries
 *
 * Lightweight lookup table used by:
 *   - TenantSchemaValidator (on app startup) to reload all tenant EMFs
 *   - Services to resolve tenantUuid + databaseName from a tenantCode
 *
 * Having this separate from the Tenant table lets you quickly
 * add/remove tenants without touching the main tenant entity.
 */
@Entity
@Table(name = "tenant_registries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantRegistry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long tenantRegistryId;

    /** Same as Tenant.tenantCode — used as the lookup key */
    @NotBlank
    @Column(unique = true, nullable = false)
    private String code;

    /** Maps to Tenant.tenantUuid — used to key the EMF cache */
    @NotBlank
    @Column(nullable = false, unique = true)
    private String tenantUuid;

    /** Actual PostgreSQL DB name for this tenant */
    @NotBlank
    @Column(nullable = false, unique = true)
    private String databaseName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id")
    private Tenant tenant;
}
