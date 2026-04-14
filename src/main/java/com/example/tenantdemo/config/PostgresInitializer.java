package com.example.tenantdemo.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;

import java.sql.*;
import java.util.regex.Pattern;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  POSTGRES BOOTSTRAPPER  (runs after Spring context + .env loaded)
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Implemented as a CommandLineRunner so it runs AFTER Spring has
 *  fully loaded application.properties and the .env file.
 *  (ApplicationContextInitializer ran too early — before .env import.)
 *
 *  @Order(1) ensures this runs before TenantSchemaValidator (Order 2).
 *
 *  What it does:
 *   1. Connects to the admin DB (usually "postgres") with admin creds
 *   2. Creates the app DB role (DB_USERNAME) if it doesn't exist
 *   3. Creates the main app DB (DB_NAME) if it doesn't exist
 *   4. Grants all privileges on that DB to the app role
 * ═══════════════════════════════════════════════════════════════════
 */
@Slf4j
@Component
@Order(1)
public class PostgresInitializer implements CommandLineRunner {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^\\w+$");

    @Value("${database.host:localhost}")
    private String host;

    @Value("${database.port:5432}")
    private String port;

    @Value("${spring.datasource.username}")
    private String dbUser;

    @Value("${spring.datasource.password}")
    private String dbPass;

    // DB_NAME extracted from the datasource URL via a dedicated property
    @Value("${db.name:tenant_main_db}")
    private String dbName;

    @Value("${admin.datasource.db:postgres}")
    private String adminDb;

    @Value("${admin.datasource.username:postgres}")
    private String adminUser;

    @Value("${admin.datasource.password}")
    private String adminPass;

    @Override
    public void run(String... args) {
        validateIdentifier(dbName, "db.name");
        validateIdentifier(dbUser, "spring.datasource.username");

        String adminUrl = "jdbc:postgresql://" + host + ":" + port + "/" + adminDb;

        try (Connection conn = DriverManager.getConnection(adminUrl, adminUser, adminPass)) {
            conn.setAutoCommit(true);
            log.info("✅ Connected to PostgreSQL admin DB");

            createOrUpdateRole(conn, dbUser, dbPass);
            createDatabaseIfNotExists(conn, dbName, dbUser);
            grantPrivileges(conn, dbName, dbUser);

            log.info("✅ PostgreSQL bootstrap completed");
        } catch (SQLException ex) {
            throw new DataAccessResourceFailureException(
                    "PostgreSQL bootstrap failed — unable to initialize role/database", ex);
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Role management
    // ──────────────────────────────────────────────────────────────
    private void createOrUpdateRole(Connection conn, String user, String pass) throws SQLException {
        validateIdentifier(user, "DB_USERNAME");
        String safePass = escapeLiteral(pass);

        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM pg_roles WHERE rolname = ?")) {
            ps.setString(1, user);
            boolean exists = ps.executeQuery().next();

            try (Statement st = conn.createStatement()) {
                if (!exists) {
                    st.execute(String.format("CREATE ROLE \"%s\" LOGIN PASSWORD '%s'", user, safePass));
                    log.info("Created role: {}", user);
                } else {
                    st.execute(String.format("ALTER ROLE \"%s\" WITH PASSWORD '%s'", user, safePass));
                    log.info("Updated role password: {}", user);
                }
            }
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Database creation
    // ──────────────────────────────────────────────────────────────
    private void createDatabaseIfNotExists(Connection conn, String db, String owner) throws SQLException {
        validateIdentifier(db, "DB_NAME");
        validateIdentifier(owner, "DB_OWNER");

        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            ps.setString(1, db);
            if (!ps.executeQuery().next()) {
                try (Statement st = conn.createStatement()) {
                    st.execute(String.format("CREATE DATABASE \"%s\" OWNER \"%s\"", db, owner));
                    log.info("Created database: {}", db);
                }
            } else {
                log.info("Database already exists: {}", db);
            }
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Privilege grant
    // ──────────────────────────────────────────────────────────────
    private void grantPrivileges(Connection conn, String db, String user) throws SQLException {
        validateIdentifier(db, "DB_NAME");
        validateIdentifier(user, "DB_USERNAME");
        try (Statement st = conn.createStatement()) {
            st.execute(String.format("GRANT ALL PRIVILEGES ON DATABASE \"%s\" TO \"%s\"", db, user));
            log.info("Granted privileges on {} to {}", db, user);
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Helpers
    // ──────────────────────────────────────────────────────────────
    private static void validateIdentifier(String value, String field) {
        if (value == null || !SAFE_IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid identifier for " + field + ": " + value);
        }
    }

    private static String escapeLiteral(String value) {
        return value == null ? "" : value.replace("'", "''");
    }
}
