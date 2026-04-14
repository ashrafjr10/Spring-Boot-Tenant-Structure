package com.example.tenantdemo.utils;

import com.example.tenantdemo.config.TenantDatabaseConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  TENANT SETUP UTILITY
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Called once per new tenant registration to:
 *   1. Create a new PostgreSQL database for the tenant
 *   2. Call TenantDatabaseConfig to build EMF (which also creates tables)
 *
 *  Also provides removeDatabase() for tenant deletion.
 *
 *  HOW TO CALL (from TenantService):
 *   ┌────────────────────────────────────────────────────────────┐
 *   │  tenantSetupUtil.setupTenantDatabase(tenantUuid, dbName); │
 *   └────────────────────────────────────────────────────────────┘
 *
 *  ENV/PROPERTIES NEEDED:
 *   spring.datasource.username  → used as owner of new DBs
 *   admin.datasource.*          → admin credentials to CREATE DATABASE
 *   database.host / .port       → for building the admin JDBC URL
 *   packages-to-scan.tenant     → entity package(s) for the tenant DB
 * ═══════════════════════════════════════════════════════════════════
 */
@Component
@RequiredArgsConstructor
public class TenantSetupUtil {

    private final TenantDatabaseConfig tenantDatabaseConfig;
    private final DataSource mainDataSource;   // used when dropping a DB

    @Value("${spring.datasource.username}")
    private String dbUsername;

    @Value("${admin.datasource.db}")
    private String adminDb;

    @Value("${admin.datasource.username}")
    private String adminUser;

    @Value("${admin.datasource.password}")
    private String adminPass;

    @Value("${database.host}")
    private String host;

    @Value("${database.port}")
    private String port;

    @Value("${packages-to-scan.tenant}")
    private String tenantPackages;

    // ──────────────────────────────────────────────────────────────
    //  Setup (call on new tenant registration)
    // ──────────────────────────────────────────────────────────────

    /**
     * Creates a PostgreSQL database for the tenant and initialises the EMF.
     *
     * @param tenantUuid UUID of the tenant (used as EMF cache key)
     * @param dbName     name of the PostgreSQL database to create
     */
    public void setupTenantDatabase(String tenantUuid, String dbName) {
        System.out.println("🚀 Setting up tenant database: " + tenantUuid + " → " + dbName);

        // Step 1: Create the PostgreSQL database
        String adminUrl = "jdbc:postgresql://" + host + ":" + port + "/" + adminDb;
        try (Connection conn = DriverManager.getConnection(adminUrl, adminUser, adminPass)) {
            conn.setAutoCommit(true);
            createDatabaseIfNotExists(conn, dbName, dbUsername);
        } catch (SQLException ex) {
            throw new DataAccessResourceFailureException(
                    "Failed to create tenant database: " + dbName, ex);
        }

        // Step 2: Build EMF → Hibernate runs DDL (creates tables inside tenant DB)
        tenantDatabaseConfig.getOrCreateTenantEntityManagerFactory(tenantUuid, dbName, tenantPackages);

        System.out.println("🎉 Tenant database ready: " + dbName);
    }

    // ──────────────────────────────────────────────────────────────
    //  Teardown (call on tenant deletion)
    // ──────────────────────────────────────────────────────────────

    /**
     * Closes the EMF and drops the tenant's PostgreSQL database.
     *
     * ⚠️  This is IRREVERSIBLE. All data in that database is lost.
     */
    public void removeTenantDatabase(String tenantUuid, String dbName) {
        System.out.println("🗑️ Removing tenant database: " + tenantUuid + " → " + dbName);

        // Close and evict the EMF first
        tenantDatabaseConfig.closeTenantEntityManagerFactory(tenantUuid);

        // Drop the PostgreSQL database
        try (Connection conn = mainDataSource.getConnection();
             Statement st = conn.createStatement()) {

            conn.setAutoCommit(true);

            // Terminate any remaining connections to that DB
            st.execute("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '" + dbName + "'");

            st.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
            System.out.println("✅ Database dropped: " + dbName);

        } catch (Exception ex) {
            throw new RuntimeException("Failed to drop tenant database: " + dbName, ex);
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Internal helpers
    // ──────────────────────────────────────────────────────────────

    private void createDatabaseIfNotExists(Connection conn, String db, String owner) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            ps.setString(1, db);
            if (!ps.executeQuery().next()) {
                try (Statement st = conn.createStatement()) {
                    st.execute(String.format("CREATE DATABASE \"%s\" OWNER \"%s\"", db, owner));
                    System.out.println("✅ Database created: " + db);
                }
            } else {
                System.out.println("ℹ️ Database already exists: " + db);
            }
        }
    }
}
