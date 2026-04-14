package com.example.tenantdemo.services;

import com.example.tenantdemo.dto.CommonResponse;
import com.example.tenantdemo.dto.RegisterTenantRequest;
import com.example.tenantdemo.exceptions.TenantDatabaseException;
import com.example.tenantdemo.models.main.Tenant;
import com.example.tenantdemo.models.main.TenantRegistry;
import com.example.tenantdemo.models.tenant.TenantUser;
import com.example.tenantdemo.repositories.main.TenantRegistryRepository;
import com.example.tenantdemo.repositories.main.TenantRepository;
import com.example.tenantdemo.repositories.tenant.TenantUserRepository;
import com.example.tenantdemo.utils.TenantCodeGenerator;
import com.example.tenantdemo.utils.TenantSetupUtil;
import com.example.tenantdemo.utils.TenantTransactionalUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  TENANT SERVICE
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Handles the full lifecycle of a tenant:
 *   - registerTenant()   → create DB + EMF + seed first admin user
 *   - getTenant()        → fetch tenant details
 *   - getAllTenants()    → list all tenants (paginated via repo)
 *   - deleteTenant()    → drop DB + remove from registry
 *
 *  The PATTERN for any tenant-scoped operation is:
 *
 *   1. Look up TenantRegistry by tenantCode (from URL or JWT)
 *   2. Call tenantTransactionalUtil.executeInTenantContext(uuid, db, em -> {
 *          MyRepo repo = util.getRepository(em, MyRepo.class);
 *          // do your work
 *      });
 *
 *  Add your own tenant-scoped business logic by following this pattern.
 * ═══════════════════════════════════════════════════════════════════
 */
@Service
@RequiredArgsConstructor
public class TenantService {

    private final TenantRepository tenantRepository;
    private final TenantRegistryRepository tenantRegistryRepository;
    private final TenantSetupUtil tenantSetupUtil;
    private final TenantTransactionalUtil tenantTransactionalUtil;
    private final TenantCodeGenerator codeGenerator;
    private final PasswordEncoder passwordEncoder;

    // ──────────────────────────────────────────────────────────────
    //  Register a new tenant
    // ──────────────────────────────────────────────────────────────

    /**
     * Full tenant registration flow:
     *  1. Validate uniqueness
     *  2. Generate unique tenant code
     *  3. Create PostgreSQL database (via TenantSetupUtil)
     *  4. Seed first admin user into tenant DB
     *  5. Save Tenant + TenantRegistry to main DB
     */
    public CommonResponse registerTenant(RegisterTenantRequest request) {

        // ── Validation ───────────────────────────────────────────
        if (tenantRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            return new CommonResponse(400, "Phone number already registered", null);
        }
        if (tenantRepository.existsByEmail(request.getEmail())) {
            return new CommonResponse(400, "Email already registered", null);
        }
        if (tenantRepository.existsByDatabaseName(request.getDatabaseName())) {
            return new CommonResponse(400, "Database name already taken", null);
        }

        // ── Generate unique tenant code ──────────────────────────
        String tenantCode = codeGenerator.generateTenantCode(request.getTenantName());
        while (tenantRepository.existsByTenantCode(tenantCode)) {
            tenantCode = codeGenerator.generateTenantCode(request.getTenantName());
        }

        String tenantUuid = UUID.randomUUID().toString();
        String dbName = request.getDatabaseName().toLowerCase();

        // ── Step 1: Create PostgreSQL DB + Hibernate tables ──────
        try {
            tenantSetupUtil.setupTenantDatabase(tenantUuid, dbName);
        } catch (Exception e) {
            return new CommonResponse(500, "Failed to create tenant database: " + e.getMessage(), null);
        }

        // ── Step 2: Seed first admin user into tenant DB ─────────
        try {
            String finalTenantCode = tenantCode;
            tenantTransactionalUtil.executeInTenantContext(tenantUuid, dbName, em -> {
                TenantUserRepository userRepo = tenantTransactionalUtil.getRepository(em, TenantUserRepository.class);

                TenantUser adminUser = TenantUser.builder()
                        .name(request.getTenantName() + " Admin")
                        .email(request.getEmail())
                        .password(passwordEncoder.encode(finalTenantCode))  // default password = tenantCode
                        .role("ADMIN")
                        .isActive(true)
                        .build();

                userRepo.save(adminUser);
                return adminUser;
            });
        } catch (TenantDatabaseException e) {
            return new CommonResponse(500, "Failed to create admin user in tenant DB", null);
        }

        // ── Step 3: Save Tenant + TenantRegistry to main DB ─────
        Tenant tenant = Tenant.builder()
                .tenantName(request.getTenantName())
                .tenantCode(tenantCode)
                .phoneNumber(request.getPhoneNumber())
                .email(request.getEmail())
                .tenantUuid(tenantUuid)
                .databaseName(dbName)
                .build();

        tenantRepository.save(tenant);

        TenantRegistry registry = TenantRegistry.builder()
                .code(tenantCode)
                .tenantUuid(tenantUuid)
                .databaseName(dbName)
                .tenant(tenant)
                .build();

        tenantRegistryRepository.save(registry);

        // ── Response ─────────────────────────────────────────────
        Map<String, Object> responseData = new HashMap<>();
        responseData.put("tenantCode", tenantCode);
        responseData.put("tenantName", request.getTenantName());
        responseData.put("databaseName", dbName);
        responseData.put("defaultPassword", tenantCode);  // remind caller to change this!

        return new CommonResponse(200,
                "Tenant registered successfully. Default password = tenantCode (change immediately!)",
                responseData);
    }

    // ──────────────────────────────────────────────────────────────
    //  Get a single tenant
    // ──────────────────────────────────────────────────────────────

    public CommonResponse getTenant(String tenantCode) {
        Optional<Tenant> opt = tenantRepository.findByTenantCode(tenantCode);
        if (opt.isEmpty()) {
            return new CommonResponse(404, "Tenant not found", null);
        }

        Tenant t = opt.get();
        Map<String, Object> data = new HashMap<>();
        data.put("tenantId", t.getTenantId());
        data.put("tenantName", t.getTenantName());
        data.put("tenantCode", t.getTenantCode());
        data.put("email", t.getEmail());
        data.put("phoneNumber", t.getPhoneNumber());
        data.put("databaseName", t.getDatabaseName());
        data.put("isActive", t.getIsActive());
        data.put("createdDate", t.getCreatedDate());

        return new CommonResponse(200, "Success", data);
    }

    // ──────────────────────────────────────────────────────────────
    //  List all tenants (from main DB)
    // ──────────────────────────────────────────────────────────────

    public CommonResponse getAllTenants() {
        return new CommonResponse(200, "Success", tenantRepository.findAll());
    }

    // ──────────────────────────────────────────────────────────────
    //  Delete a tenant
    // ──────────────────────────────────────────────────────────────

    /**
     * ⚠️  DESTRUCTIVE — drops the tenant PostgreSQL database.
     * Use with extreme caution in production.
     */
    public CommonResponse deleteTenant(String tenantCode) {
        Optional<Tenant> opt = tenantRepository.findByTenantCode(tenantCode);
        if (opt.isEmpty()) {
            return new CommonResponse(404, "Tenant not found", null);
        }

        Tenant tenant = opt.get();

        // Drop the tenant DB
        tenantSetupUtil.removeTenantDatabase(tenant.getTenantUuid(), tenant.getDatabaseName());

        // Remove from main DB
        tenantRegistryRepository.findByCode(tenantCode)
                .ifPresent(tenantRegistryRepository::delete);
        tenantRepository.delete(tenant);

        return new CommonResponse(200, "Tenant deleted successfully", null);
    }

    // ──────────────────────────────────────────────────────────────
    //  Example: List users IN a tenant's database
    // ──────────────────────────────────────────────────────────────

    /**
     * Demonstrates how to query data from a tenant's isolated database.
     * Replace TenantUser with your own domain entities.
     */
    public CommonResponse getTenantUsers(String tenantCode) {
        Optional<TenantRegistry> regOpt = tenantRegistryRepository.findByCode(tenantCode);
        if (regOpt.isEmpty()) {
            return new CommonResponse(404, "Tenant not found", null);
        }

        TenantRegistry registry = regOpt.get();

        // ── Execute in tenant context ────────────────────────────
        Object users = tenantTransactionalUtil.executeInTenantContext(
                registry.getTenantUuid(),
                registry.getDatabaseName(),
                em -> {
                    TenantUserRepository repo =
                            tenantTransactionalUtil.getRepository(em, TenantUserRepository.class);
                    return repo.findAll();
                }
        );

        return new CommonResponse(200, "Success", users);
    }
}
