package com.example.tenantdemo.exceptions;

import lombok.Getter;

/**
 * Thrown when an operation against a tenant database fails.
 * Carries tenantUuid and databaseName for debugging.
 */
@Getter
public class TenantDatabaseException extends RuntimeException {

    private final String tenantUuid;
    private final String databaseName;

    public TenantDatabaseException(String message, String tenantUuid, String databaseName) {
        super(message);
        this.tenantUuid = tenantUuid;
        this.databaseName = databaseName;
    }

    public TenantDatabaseException(String message, String tenantUuid, String databaseName, Throwable cause) {
        super(message, cause);
        this.tenantUuid = tenantUuid;
        this.databaseName = databaseName;
    }
}
