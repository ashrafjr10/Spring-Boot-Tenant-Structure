package com.example.tenantdemo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * ═══════════════════════════════════════════════════════════════════
 *  MAIN DATABASE CONFIGURATION
 * ═══════════════════════════════════════════════════════════════════
 *
 *  Configures the PRIMARY JPA DataSource, EntityManagerFactory, and
 *  TransactionManager for the MAIN database.
 *
 *  The main database stores:
 *   - tenants             (Tenant.java)
 *   - tenant_registries   (TenantRegistry.java)
 *   - any other platform-level entities
 *
 *  Spring Data repositories under packages-to-scan.main are
 *  managed by this EMF.
 *
 *  ⚠️  DO NOT place tenant-specific entities in the main packages.
 *      Tenant-specific entities go in packages-to-scan.tenant.
 * ═══════════════════════════════════════════════════════════════════
 */
@Configuration
@EnableTransactionManagement
@EnableJpaRepositories(
        basePackages = "com.example.tenantdemo.repositories.main",
        entityManagerFactoryRef = "mainEntityManagerFactory",
        transactionManagerRef = "mainTransactionManager"
)
public class MainDatabaseConfig {

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String username;

    @Value("${spring.datasource.password}")
    private String password;

    @Value("${spring.datasource.driver-class-name}")
    private String driverClassName;

    @Value("${packages-to-scan.main}")
    private String packagesToScan;

    // ──────────────────────────────────────────────────────────────
    //  DataSource (HikariCP)
    // ──────────────────────────────────────────────────────────────
    @Bean
    @Primary
    public DataSource mainDataSource() {
        com.zaxxer.hikari.HikariConfig cfg = new com.zaxxer.hikari.HikariConfig();
        cfg.setJdbcUrl(url);
        cfg.setUsername(username);
        cfg.setPassword(password);
        cfg.setDriverClassName(driverClassName);
        cfg.setMaximumPoolSize(10);
        cfg.setMinimumIdle(2);
        cfg.setConnectionTimeout(30_000);
        cfg.setPoolName("MainDB-Pool");
        return new com.zaxxer.hikari.HikariDataSource(cfg);
    }

    // ──────────────────────────────────────────────────────────────
    //  EntityManagerFactory
    // ──────────────────────────────────────────────────────────────
    @Bean
    @Primary
    public LocalContainerEntityManagerFactoryBean mainEntityManagerFactory() {
        LocalContainerEntityManagerFactoryBean em = new LocalContainerEntityManagerFactoryBean();
        em.setDataSource(mainDataSource());
        em.setPackagesToScan(packagesToScan);
        em.setPersistenceUnitName("main-persistence-unit");

        HibernateJpaVendorAdapter vendor = new HibernateJpaVendorAdapter();
        vendor.setGenerateDdl(true);
        em.setJpaVendorAdapter(vendor);
        em.setJpaPropertyMap(hibernateProperties());

        return em;
    }

    // ──────────────────────────────────────────────────────────────
    //  Transaction Manager
    // ──────────────────────────────────────────────────────────────
    @Bean
    @Primary
    public PlatformTransactionManager mainTransactionManager() {
        JpaTransactionManager tm = new JpaTransactionManager();
        tm.setEntityManagerFactory(mainEntityManagerFactory().getObject());
        return tm;
    }

    // ──────────────────────────────────────────────────────────────
    //  Hibernate Properties
    // ──────────────────────────────────────────────────────────────
    private static Map<String, Object> hibernateProperties() {
        Map<String, Object> props = new HashMap<>();
        props.put("hibernate.hbm2ddl.auto", "update");
        props.put("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect");
        props.put("hibernate.show_sql", "true");
        props.put("hibernate.format_sql", "true");
        props.put("hibernate.jpa.compliance.query", "false");
        props.put("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
        props.put("hibernate.implicit_naming_strategy",
                "org.hibernate.boot.model.naming.ImplicitNamingStrategyJpaCompliantImpl");
        return props;
    }
}
