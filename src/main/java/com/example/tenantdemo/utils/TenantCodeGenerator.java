package com.example.tenantdemo.utils;

import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Generates unique, human-readable codes for tenants.
 *
 * Format: {ACRONYM}_TN_{3-digit-random}
 * Example: "Acme Corp" → "AC_TN_347"
 *
 * ─────────────────────────────────────────────────────
 * Used in TenantService:
 *   String code = codeGenerator.generateTenantCode(tenantName);
 *   while (tenantRepository.existsByTenantCode(code)) {
 *       code = codeGenerator.generateTenantCode(tenantName);
 *   }
 * ─────────────────────────────────────────────────────
 */
@Component
public class TenantCodeGenerator {

    /**
     * Generates a code for a tenant from the org name.
     * Loops until unique in the caller.
     */
    public String generateTenantCode(String tenantName) {
        String acronym = Arrays.stream(tenantName.trim().split("\\s+"))
                .filter(word -> word.length() > 2)       // skip "of", "the", etc.
                .limit(3)
                .map(word -> word.substring(0, 1).toUpperCase())
                .collect(Collectors.joining());

        if (acronym.isBlank()) {
            acronym = tenantName.substring(0, Math.min(3, tenantName.length())).toUpperCase();
        }

        int random = ThreadLocalRandom.current().nextInt(100, 999);
        return acronym + "_TN_" + random;
    }
}
