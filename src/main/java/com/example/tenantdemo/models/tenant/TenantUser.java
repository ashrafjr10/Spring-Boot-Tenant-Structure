package com.example.tenantdemo.models.tenant;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.util.Date;

/**
 * TENANT DB TABLE: tenant_users
 *
 * This entity lives inside each TENANT's own database (not the main DB).
 * It is scanned via packages-to-scan.tenant property.
 *
 * ─────────────────────────────────────────────────
 * HOW IT WORKS:
 *   When you call TenantTransactionalUtil.executeInTenantContext(tenantUuid, dbName, em -> {
 *       TenantUserRepository repo = util.getRepository(em, TenantUserRepository.class);
 *       repo.save(new TenantUser(...));
 *   });
 *   The operation runs against THIS tenant's isolated database only.
 * ─────────────────────────────────────────────────
 *
 * Replace this with YOUR domain entities (e.g. Student, Staff, Product, etc.)
 */
@Entity
@Table(name = "tenant_users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TenantUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long userId;

    @NotBlank(message = "Name is required")
    private String name;

    @NotBlank(message = "Email is required")
    @Column(unique = true, nullable = false)
    private String email;

    @NotBlank(message = "Password is required")
    private String password;

    private String role;

    private Boolean isActive = true;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(updatable = false)
    private Date createdDate;

    @Temporal(TemporalType.TIMESTAMP)
    private Date updatedDate;

    @PrePersist
    public void prePersist() {
        this.createdDate = new Date();
        this.updatedDate = new Date();
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedDate = new Date();
    }
}
