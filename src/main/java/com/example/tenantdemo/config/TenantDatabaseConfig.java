package com.example.tenantdemo.config;

import com.example.tenantdemo.exceptions.TenantDatabaseException;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.sql.DataSource;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  CORE MULTI-TENANT ENGINE
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Manages one EntityManagerFactory per tenant database.
 *  Each EMF is connected to a separate PostgreSQL database and
 *  cached in a ConcurrentHashMap keyed by tenantUuid.
 *
 *  FLOW:
 *   1. On first tenant operation  → getOrCreateTenantEntityManagerFactory()
 *      creates HikariCP pool + EMF + triggers Hibernate DDL (table creation)
 *   2. On app restart             → TenantSchemaValidator calls this for each
 *      TenantRegistry row to rebuild all EMF caches
 *   3. On tenant delete           → closeTenantEntityManagerFactory() removes pool
 *
 *  HOW TO USE IN SERVICES:
 *   ┌─────────────────────────────────────────────────────────────┐
 *   │  tenantTransactionalUtil.executeInTenantContext(            │
 *   │      tenantUuid, dbName, em -> {                           │
 *   │          MyRepo repo = util.getRepository(em, MyRepo.class);│
 *   │          return repo.findAll();                             │
 *   │      });                                                    │
 *   └─────────────────────────────────────────────────────────────┘
 * ═══════════════════════════════════════════════════════════════════
 */
@Configuration
public class TenantDatabaseConfig {

    @Value("${spring.datasource.username}")
    private String username;

    @Value("${spring.datasource.password}")
    private String password;

    @Value("${spring.datasource.driver-class-name}")
    private String driverClassName;

    @Value("${tenant.datasource.url}")
    private String tenantDatasourceUrl;

    // ──────────────────────────────────────────────────────────────
    //  EMF Cache: tenantUuid -> EntityManagerFactory
    // ──────────────────────────────────────────────────────────────
    private final Map<String, EntityManagerFactory> tenantEmfMap = new ConcurrentHashMap<>();

    // ──────────────────────────────────────────────────────────────
    //  Public API
    // ──────────────────────────────────────────────────────────────

    /**
     * Returns an existing EMF or creates a new one for the given tenant.
     * Creating an EMF also runs Hibernate DDL (create/update tables in tenant DB).
     *
     * @param tenantUuid     unique ID for the tenant (used as cache key)
     * @param dbName         PostgreSQL database name for this tenant
     * @param packagesToScan comma-separated package(s) containing tenant entity classes
     */
    public EntityManagerFactory getOrCreateTenantEntityManagerFactory(
            String tenantUuid, String dbName, String packagesToScan) {

        return tenantEmfMap.computeIfAbsent(tenantUuid, key -> {
            System.out.println("🔄 Creating EMF for tenant: " + tenantUuid + " → DB: " + dbName);
            EntityManagerFactory emf = createTenantEntityManagerFactory(dbName, packagesToScan);
            System.out.println("✅ Tenant DB setup complete: " + dbName);
            return emf;
        });
    }

    /** Returns null if EMF not yet initialized for this tenant */
    public EntityManagerFactory getTenantEntityManagerFactory(String tenantUuid) {
        return tenantEmfMap.get(tenantUuid);
    }

    public boolean hasTenantEntityManagerFactory(String tenantUuid) {
        return tenantEmfMap.containsKey(tenantUuid);
    }

    /** Close and evict a tenant's EMF (use when deleting a tenant) */
    public void closeTenantEntityManagerFactory(String tenantUuid) {
        EntityManagerFactory emf = tenantEmfMap.remove(tenantUuid);
        if (emf != null && emf.isOpen()) {
            emf.close();
            System.out.println("🗑️ Closed EMF for tenant: " + tenantUuid);
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Execute in Tenant Context
    // ──────────────────────────────────────────────────────────────

    /**
     * Executes an operation inside a tenant's EntityManager transaction.
     * Handles begin, commit, and rollback automatically.
     *
     * Example:
     *   Integer result = config.executeInTenantContext(uuid, dbName, em -> {
     *       em.persist(new TenantUser(...));
     *       return 200;
     *   });
     */
    public <T> T executeInTenantContext(
            String tenantUuid, String dbName, Function<EntityManager, T> operation) {

        EntityManager em = null;
        EntityTransaction tx = null;

        try {
            EntityManagerFactory emf = hasTenantEntityManagerFactory(tenantUuid)
                    ? getTenantEntityManagerFactory(tenantUuid)
                    : null;

            if (emf == null) {
                throw new TenantDatabaseException("Tenant EMF not found. Is the tenant registered?",
                        tenantUuid, dbName);
            }

            em = emf.createEntityManager();
            tx = em.getTransaction();
            tx.begin();

            T result = operation.apply(em);
            tx.commit();
            return result;

        } catch (TenantDatabaseException e) {
            throw e;
        } catch (Exception e) {
            if (tx != null && tx.isActive()) {
                try { tx.rollback(); } catch (Exception rb) {
                    System.err.println("Rollback failed for tenant: " + tenantUuid + " | " + rb.getMessage());
                }
            }
            throw new TenantDatabaseException(
                    "Operation failed in tenant database: " + e.getMessage(), tenantUuid, dbName, e);
        } finally {
            if (em != null && em.isOpen()) em.close();
        }
    }

    /**
     * Convenience: run multiple operations in the same transaction.
     */
    public <T> List<T> executeBatchInTenantContext(
            String tenantUuid, String dbName, List<Function<EntityManager, T>> operations) {
        return executeInTenantContext(tenantUuid, dbName, em -> {
            List<T> results = new ArrayList<>();
            for (Function<EntityManager, T> op : operations) {
                results.add(op.apply(em));
            }
            return results;
        });
    }

    // ──────────────────────────────────────────────────────────────
    //  Internal factory / datasource creation
    // ──────────────────────────────────────────────────────────────

    private EntityManagerFactory createTenantEntityManagerFactory(String dbName, String packagesToScan) {
        LocalContainerEntityManagerFactoryBean emfBean = new LocalContainerEntityManagerFactoryBean();
        emfBean.setDataSource(createTenantDataSource(dbName));
        emfBean.setPackagesToScan(packagesToScan);
        emfBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        emfBean.setJpaPropertyMap(hibernateProperties());

        try {
            emfBean.afterPropertiesSet();
            EntityManagerFactory emf = emfBean.getObject();
            triggerSchemaCreation(emf, dbName);   // force Hibernate DDL
            return emf;
        } catch (Exception e) {
            throw new RuntimeException("Failed to create EMF for DB: " + dbName, e);
        }
    }

    /**
     * Creates a dedicated HikariCP connection pool for one tenant DB.
     * Tune pool sizes here based on your load requirements.
     */
    private DataSource createTenantDataSource(String dbName) {
        com.zaxxer.hikari.HikariConfig cfg = new com.zaxxer.hikari.HikariConfig();
        cfg.setJdbcUrl(tenantDatasourceUrl + dbName);
        cfg.setUsername(username);
        cfg.setPassword(password);
        cfg.setDriverClassName(driverClassName);

        // ── Pool Settings ────────────────────────────────────────
        cfg.setMaximumPoolSize(10);        // max connections per tenant
        cfg.setMinimumIdle(2);             // idle connections kept alive
        cfg.setConnectionTimeout(30_000);  // ms before timeout on borrow
        cfg.setIdleTimeout(300_000);       // ms before idle conn is removed
        cfg.setMaxLifetime(1_800_000);     // ms max conn lifetime
        cfg.setPoolName("TenantPool-" + dbName);

        // ── PostgreSQL optimisations ─────────────────────────────
        cfg.addDataSourceProperty("cachePrepStmts", "true");
        cfg.addDataSourceProperty("prepStmtCacheSize", "250");
        cfg.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");

        return new com.zaxxer.hikari.HikariDataSource(cfg);
    }

    /** Forces Hibernate to run DDL by opening an EntityManager */
    private void triggerSchemaCreation(EntityManagerFactory emf, String dbName) {
        EntityManager em = null;
        try {
            em = emf.createEntityManager();
            // Running any JPQL forces schema validation / creation
            em.createQuery("SELECT 1 FROM Object").setMaxResults(1).getResultList();
            System.out.println("📋 DDL triggered for: " + dbName);
        } catch (Exception ignored) {
            // Expected — "Object" is not a real entity; DDL ran anyway
            System.out.println("📋 DDL execution completed for: " + dbName);
        } finally {
            if (em != null && em.isOpen()) em.close();
        }
    }

    private static Map<String, Object> hibernateProperties() {
        Map<String, Object> props = new HashMap<>();
        props.put("hibernate.hbm2ddl.auto", "update");   // ← use "create" on first run
        props.put("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.put("hibernate.show_sql", "true");
        props.put("hibernate.format_sql", "true");
        props.put("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
        props.put("hibernate.implicit_naming_strategy",
                "org.hibernate.boot.model.naming.ImplicitNamingStrategyJpaCompliantImpl");
        return props;
    }

    // ──────────────────────────────────────────────────────────────
    //  Shutdown hook: close all pools cleanly
    // ──────────────────────────────────────────────────────────────
    @PreDestroy
    public void cleanup() {
        System.out.println("🔒 Closing all tenant EMFs...");
        tenantEmfMap.forEach((uuid, emf) -> {
            if (emf != null && emf.isOpen()) {
                emf.close();
                System.out.println("   Closed EMF for: " + uuid);
            }
        });
        tenantEmfMap.clear();
    }
}
