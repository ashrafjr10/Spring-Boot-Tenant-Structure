package com.example.tenantdemo.controllers;

import com.example.tenantdemo.dto.CommonResponse;
import com.example.tenantdemo.dto.RegisterTenantRequest;
import com.example.tenantdemo.services.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  TENANT CONTROLLER
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Base URL: /api/tenants
 *
 *  Endpoints:
 *   POST   /api/tenants/register         → register a new tenant
 *   GET    /api/tenants/{code}           → get tenant details
 *   GET    /api/tenants                  → list all tenants
 *   DELETE /api/tenants/{code}/delete    → delete tenant (DESTRUCTIVE)
 *   GET    /api/tenants/{code}/users     → list users in tenant DB (demo)
 *
 *  HOW TO ADD NEW TENANT-SCOPED ENDPOINTS:
 *   1. Add method in TenantService using tenantTransactionalUtil
 *   2. Add endpoint here, extract tenantCode from @PathVariable or @RequestAttribute("userDO")
 * ═══════════════════════════════════════════════════════════════════
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/tenants")
@Tag(name = "Tenant Management", description = "APIs to register and manage tenants")
public class TenantController {

    private final TenantService tenantService;

    @Operation(summary = "Register a new tenant (creates isolated PostgreSQL database)")
    @PostMapping("/register")
    public ResponseEntity<CommonResponse> registerTenant(
            @RequestBody @Valid RegisterTenantRequest request) {
        CommonResponse response = tenantService.registerTenant(request);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @Operation(summary = "Get tenant details by code")
    @GetMapping("/{tenantCode}")
    public ResponseEntity<CommonResponse> getTenant(
            @PathVariable String tenantCode) {
        CommonResponse response = tenantService.getTenant(tenantCode);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @Operation(summary = "List all registered tenants")
    @GetMapping
    public ResponseEntity<CommonResponse> getAllTenants() {
        CommonResponse response = tenantService.getAllTenants();
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @Operation(summary = "Delete a tenant and DROP its database (IRREVERSIBLE)")
    @DeleteMapping("/{tenantCode}/delete")
    public ResponseEntity<CommonResponse> deleteTenant(
            @PathVariable String tenantCode) {
        CommonResponse response = tenantService.deleteTenant(tenantCode);
        return ResponseEntity.status(response.getStatus()).body(response);
    }

    @Operation(summary = "Demo: List users stored in the tenant's isolated database")
    @GetMapping("/{tenantCode}/users")
    public ResponseEntity<CommonResponse> getTenantUsers(
            @PathVariable String tenantCode) {
        CommonResponse response = tenantService.getTenantUsers(tenantCode);
        return ResponseEntity.status(response.getStatus()).body(response);
    }
}
