# 🏢 Multi-Tenant Demo — Spring Boot + PostgreSQL

Extracted from **SmartAcad API v2**. This project contains the **complete, working multi-tenant skeleton** — copy it and add your own domain entities on top.

---

## 🏗️ Architecture

```
┌──────────────────────────────────────────────────────────┐
│                   SPRING BOOT APP                        │
│                                                          │
│  ┌─────────────────────┐  ┌─────────────────────────┐   │
│  │   MAIN DATABASE     │  │  TenantDatabaseConfig   │   │
│  │   (1 per app)       │  │  (EMF cache per tenant) │   │
│  │                     │  └────────────┬────────────┘   │
│  │  tenants            │               │                 │
│  │  tenant_registries  │               │ createEMF()     │
│  └─────────────────────┘               │                 │
│                                        ▼                 │
│              ┌─────────────────────────────────────┐     │
│              │         TENANT DATABASES            │     │
│              │                                     │     │
│              │  tenant_a_db   tenant_b_db  ...     │     │
│              │  ┌──────────┐ ┌──────────┐          │     │
│              │  │tenant_   │ │tenant_   │          │     │
│              │  │users     │ │users     │  ...     │     │
│              │  └──────────┘ └──────────┘          │     │
│              └─────────────────────────────────────┘     │
└──────────────────────────────────────────────────────────┘
```

Each **tenant gets its own PostgreSQL database**. Tables are created automatically by Hibernate when a tenant is registered.

---

## 📁 Project Structure

```
src/main/java/com/example/tenantdemo/
├── TenantDemoApplication.java           ← Main class (registers PostgresInitializer)
│
├── config/
│   ├── PostgresInitializer.java         ← Creates main DB/role before Spring starts
│   ├── MainDatabaseConfig.java          ← JPA config for the MAIN database
│   ├── TenantDatabaseConfig.java        ★ CORE: EMF cache + executeInTenantContext()
│   ├── AppConfig.java                   ← BCrypt + RestTemplate beans
│   ├── SecurityConfig.java              ← CORS + security filter chain
│   ├── JwtFilter.java                   ← Validates JWT, sets userDO on request
│   └── WebConfig.java                   ← Registers JwtFilter
│
├── models/
│   ├── main/
│   │   ├── BaseEntity.java              ← Audit fields (isActive, createdDate, ...)
│   │   ├── Tenant.java                  ← Main DB: tenant entity
│   │   └── TenantRegistry.java          ← Main DB: code→uuid+db lookup table
│   └── tenant/
│       └── TenantUser.java              ★ EXAMPLE tenant-scoped entity (replace/extend)
│
├── repositories/
│   ├── main/
│   │   ├── TenantRepository.java        ← Spring Data for main DB
│   │   └── TenantRegistryRepository.java
│   └── tenant/
│       └── TenantUserRepository.java    ★ Tenant DB repo (NO @Repository, used via JpaRepositoryFactory)
│
├── utils/
│   ├── TenantSetupUtil.java             ★ Creates PostgreSQL DB + initialises EMF
│   ├── TenantTransactionalUtil.java     ★ executeInTenantContext() + getRepository()
│   ├── TenantSchemaValidator.java       ★ Rebuilds EMF cache on app restart
│   ├── TenantCodeGenerator.java         ← Generates codes like "ACM_TN_347"
│   └── JwtUtils.java                    ← JWT generation/parsing (embeds tenantCode)
│
├── services/
│   └── TenantService.java               ← registerTenant(), getTenantUsers(), etc.
│
├── controllers/
│   ├── TenantController.java            ← /api/tenants/** CRUD
│   └── AuthController.java              ← /api/auth/login → returns JWT
│
├── dto/
│   ├── CommonResponse.java
│   ├── UserDO.java                      ← Decoded JWT data, injected via @RequestAttribute
│   └── RegisterTenantRequest.java
│
└── exceptions/
    ├── TenantDatabaseException.java
    └── GlobalExceptionHandler.java
```

---

## 🚀 Quick Start

### 1. Prerequisites
- Java 17+
- PostgreSQL 13+
- Maven 3.8+

### 2. Configure environment

Copy `.env.example` to `.env` and fill in your values:

```bash
cp .env.example .env
```

```properties
DB_HOST=localhost
DB_PORT=5432
DB_NAME=tenant_main_db        # will be created automatically
DB_USERNAME=myappuser         # will be created automatically
DB_PASSWORD=yourpassword

ADMIN_DB_NAME=postgres        # existing admin DB
ADMIN_DB_USERNAME=postgres    # admin user (can CREATE DATABASE)
ADMIN_DB_PASSWORD=yourpassword
```

### 3. Run

```bash
mvn spring-boot:run
```

On first boot, `PostgresInitializer` auto-creates the role and database.

### 4. Open Swagger

```
http://localhost:8080/swagger-ui.html
```

---

## 🔄 API Flow

### Register a Tenant

```http
POST /api/tenants/register
Content-Type: application/json

{
  "tenantName": "Acme Corp",
  "phoneNumber": "9876543210",
  "email": "admin@acme.com",
  "databaseName": "acme_corp_db"
}
```

**What happens internally:**
1. Validates uniqueness
2. Generates `tenantCode` (e.g. `AC_TN_347`)
3. Creates PostgreSQL database `acme_corp_db`
4. Builds `EntityManagerFactory` for that database
5. Hibernate runs DDL → creates `tenant_users` table (and any other tenant entities)
6. Seeds a default admin user (`email` + password = `tenantCode`)
7. Saves `Tenant` + `TenantRegistry` to main DB

**Response:**
```json
{
  "status": 200,
  "message": "Tenant registered successfully",
  "data": {
    "tenantCode": "AC_TN_347",
    "tenantName": "Acme Corp",
    "databaseName": "acme_corp_db",
    "defaultPassword": "AC_TN_347"
  }
}
```

---

### Login

```http
POST /api/auth/login
Content-Type: application/json

{
  "tenantCode": "AC_TN_347",
  "email": "admin@acme.com",
  "password": "AC_TN_347"
}
```

**Response:**
```json
{
  "status": 200,
  "data": {
    "accessToken": "eyJhbGci...",
    "refreshToken": "eyJhbGci...",
    "tenantCode": "AC_TN_347"
  }
}
```

---

### Use authenticated endpoint

```http
GET /api/tenants/AC_TN_347/users
Authorization: Bearer eyJhbGci...
```

---

## ➕ How to Add Your Own Tenant Entity

### Step 1: Create entity in `models/tenant/`

```java
@Entity
@Table(name = "products")
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long productId;
    private String name;
    private Double price;
    // ... your fields
}
```

### Step 2: Create repository in `repositories/tenant/`

```java
// ⚠️ NO @Repository annotation
public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByName(String name);
}
```

### Step 3: Use in a Service

```java
@Service
@RequiredArgsConstructor
public class ProductService {
    private final TenantRegistryRepository registryRepo;
    private final TenantTransactionalUtil util;

    public CommonResponse getProducts(String tenantCode) {
        TenantRegistry registry = registryRepo.findByCode(tenantCode)
            .orElseThrow(() -> new RuntimeException("Tenant not found"));

        List<Product> products = util.executeInTenantContext(
            registry.getTenantUuid(),
            registry.getDatabaseName(),
            em -> {
                ProductRepository repo = util.getRepository(em, ProductRepository.class);
                return repo.findAll();
            }
        );
        return new CommonResponse(200, "Success", products);
    }
}
```

### Step 4: Hibernate auto-creates the table

When the EMF is created for the tenant (or on next startup via `TenantSchemaValidator`), Hibernate runs `ddl-auto=update` and creates the `products` table in **that tenant's database only**.

---

## ⚙️ Key Configuration Properties

| Property | Purpose |
|---|---|
| `packages-to-scan.main` | Entity packages scanned for the MAIN database |
| `packages-to-scan.tenant` | Entity packages scanned for each TENANT database |
| `tenant.datasource.url` | Base JDBC URL — tenant DB name is appended dynamically |
| `admin.datasource.*` | Admin credentials used to CREATE new databases |
| `jwt.secret` | Secret for HMAC-SHA JWT signing (min 32 chars) |

---

## 🔑 Key Classes Quick Reference

| Class | What it does |
|---|---|
| `TenantDatabaseConfig` | Creates & caches `EntityManagerFactory` per tenant |
| `TenantSetupUtil` | Creates PostgreSQL DB + calls `TenantDatabaseConfig` |
| `TenantTransactionalUtil` | `executeInTenantContext()` + `getRepository()` helpers |
| `TenantSchemaValidator` | Reloads all tenant EMFs from DB on app restart |
| `PostgresInitializer` | Creates main DB/role before Spring context starts |
| `JwtFilter` | Validates JWT, injects `UserDO` as request attribute |
| `TenantRegistry` | Lookup table: `tenantCode → tenantUuid + databaseName` |

---

## 🛠️ Tips

- **Tenant DB tables not created?** Check `packages-to-scan.tenant` points to your entity package.
- **EMF not found error?** Tenant wasn't registered, or app restarted without `TenantSchemaValidator` running properly.
- **Adding a 2nd tenant type?** Add a new `tenantType` field to `TenantRegistry` and a separate `packages-to-scan.typeX` property, then call `getOrCreateTenantEntityManagerFactory(uuid, db, typeXPackages)`.
- **Production?** Change `hibernate.hbm2ddl.auto` from `update` to `validate` after initial setup.
