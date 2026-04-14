package com.example.tenantdemo.controllers;

import com.example.tenantdemo.dto.CommonResponse;
import com.example.tenantdemo.models.main.TenantRegistry;
import com.example.tenantdemo.models.tenant.TenantUser;
import com.example.tenantdemo.repositories.main.TenantRegistryRepository;
import com.example.tenantdemo.repositories.tenant.TenantUserRepository;
import com.example.tenantdemo.utils.JwtUtils;
import com.example.tenantdemo.utils.TenantTransactionalUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  AUTH CONTROLLER
 * ═══════════════════════════════════════════════════════════════════
 *
 *  POST /api/auth/login
 *    - Takes tenantCode + email + password
 *    - Looks up TenantRegistry → opens tenant DB
 *    - Validates user credentials
 *    - Returns JWT with tenantCode embedded
 *
 *  The JWT tenantCode is then used by downstream services to route
 *  queries to the correct tenant database.
 * ═══════════════════════════════════════════════════════════════════
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Login and JWT management")
public class AuthController {

    private final TenantRegistryRepository tenantRegistryRepository;
    private final TenantTransactionalUtil tenantTransactionalUtil;
    private final JwtUtils jwtUtils;
    private final PasswordEncoder passwordEncoder;

    // ──────────────────────────────────────────────────────────────
    //  Login
    // ──────────────────────────────────────────────────────────────

    @Operation(summary = "Login — returns JWT with tenantCode embedded")
    @PostMapping("/login")
    public ResponseEntity<CommonResponse> login(@RequestBody @Valid LoginRequest request) {

        // 1. Resolve the tenant's database from the registry
        Optional<TenantRegistry> registryOpt =
                tenantRegistryRepository.findByCode(request.getTenantCode());

        if (registryOpt.isEmpty()) {
            return ResponseEntity.status(404).body(
                    new CommonResponse(404, "Tenant not found", null));
        }

        TenantRegistry registry = registryOpt.get();

        // 2. Authenticate user from the tenant's own database
        CommonResponse authResult = tenantTransactionalUtil.executeInTenantContext(
                registry.getTenantUuid(),
                registry.getDatabaseName(),
                em -> {
                    TenantUserRepository userRepo =
                            tenantTransactionalUtil.getRepository(em, TenantUserRepository.class);

                    Optional<TenantUser> userOpt = userRepo.findByEmail(request.getEmail());
                    if (userOpt.isEmpty()) {
                        return new CommonResponse(401, "Invalid email or password", null);
                    }

                    TenantUser user = userOpt.get();

                    if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
                        return new CommonResponse(401, "Invalid email or password", null);
                    }

                    if (!Boolean.TRUE.equals(user.getIsActive())) {
                        return new CommonResponse(403, "User account is disabled", null);
                    }

                    // 3. Generate JWT with tenantCode so future requests know which DB to use
                    String accessToken = jwtUtils.generateAccessToken(
                            user.getEmail(),
                            String.valueOf(user.getUserId()),
                            user.getRole(),
                            request.getTenantCode()
                    );

                    String refreshToken = jwtUtils.generateRefreshToken(user.getEmail());

                    Map<String, Object> tokenData = new HashMap<>();
                    tokenData.put("accessToken", accessToken);
                    tokenData.put("refreshToken", refreshToken);
                    tokenData.put("tenantCode", request.getTenantCode());
                    tokenData.put("userId", user.getUserId());
                    tokenData.put("email", user.getEmail());
                    tokenData.put("role", user.getRole());

                    return new CommonResponse(200, "Login successful", tokenData);
                });

        return ResponseEntity.status(authResult.getStatus()).body(authResult);
    }

    // ──────────────────────────────────────────────────────────────
    //  Inner DTO
    // ──────────────────────────────────────────────────────────────

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LoginRequest {

        @NotBlank(message = "Tenant code is required")
        private String tenantCode;

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        private String email;

        @NotBlank(message = "Password is required")
        private String password;
    }
}
