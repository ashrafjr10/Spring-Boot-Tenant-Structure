package com.example.tenantdemo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request body for POST /api/tenants/register
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegisterTenantRequest {

    @NotBlank(message = "Tenant name is required")
    private String tenantName;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^[0-9]{10}$", message = "Phone number must be 10 digits")
    private String phoneNumber;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be valid")
    private String email;

    /**
     * Desired PostgreSQL database name for this tenant.
     * Must be lowercase, alphanumeric + underscores only, max 50 chars.
     * Example: "acme_corp_db"
     */
    @NotBlank(message = "Database name is required")
    @Size(max = 50, message = "Database name must not exceed 50 characters")
    @Pattern(regexp = "^[a-z][a-z0-9_]*$",
             message = "Database name must start with a letter and contain only lowercase letters, digits, or underscores")
    private String databaseName;
}
