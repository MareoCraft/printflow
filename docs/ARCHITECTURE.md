# PrintFlow — System Architecture

## 1. Overview

PrintFlow is a **multi-tenant smart automated printing SaaS platform** designed for independent printing shops. It combines a **modular monolith Spring Boot backend**, an **independently deployable Java Print Agent** running on each shop's Windows computer, a **Bootstrap 5 web frontend**, and **MySQL 8** managed by **Flyway**.

This architecture directly implements the system design captured in [`mermaid-diagram.png`](../mermaid-diagram.png).

---

## 2. High-Level Architecture

```mermaid
flowchart TB
    subgraph ROLES["User Roles"]
        SA["Platform Super Admin"]
        SO["Shop Owner / Admin"]
        SS["Shop Staff"]
        CU["Customer"]
    end

    subgraph FE["Frontend — HTML5, CSS3, JavaScript, Bootstrap 5"]
        FE_PUB["Landing & Shop Registration"]
        FE_SA["Super Admin Dashboard"]
        FE_SO["Shop Admin Dashboard"]
        FE_SS["Staff Dashboard"]
        FE_CU["Customer QR Upload Portal"]
    end

    subgraph BE["Backend — Spring Boot 3.x Modular Monolith (Java 21)"]
        AUTH["Authentication / Spring Security / RBAC"]
        REG["Automatic Shop Registration"]
        TEN["Tenant Isolation & Authorization"]
        PM["Platform & Shop Management"]
        SET["Print Settings & Capability Validation"]
        QR["Shop QR Code & Customer Sessions"]
        FILE["File Upload / Validation / Preview"]
        JOB["Print Job Management"]
        QUEUE["Print Queue & Job Scheduler"]
        PRICE["Pricing Engine"]
        PAY["Payment Management"]
        WS["WebSocket / Notifications"]
        REP["Reports / Audit Logs"]
    end

    subgraph AGENT["Java Print Agent (Windows Shop PC)"]
        AG_AUTH["Secure Agent Authentication"]
        AG_DISC["Printer Discovery (USB / Wi-Fi / IPP)"]
        AG_CAP["Capability Detection"]
        AG_MON["Printer Status Monitoring"]
        AG_EXEC["Print Job Execution (Spooler / IPP)"]
        AG_REC["Spooler Tracking & Failure Recovery"]
    end

    subgraph PRINTERS["Physical Printers"]
        P_USB["USB Printers"]
        P_WIFI["Wi-Fi Printers"]
        P_IPP["Network / IPP Printers"]
    end

    subgraph DATA["Persistence & Storage"]
        DB[("MySQL 8 (Flyway Migrations)")]
        FS["Private Document Storage\n(PDF / Images / Documents)"]
    end

    ROLES --> FE
    FE --> AUTH
    AUTH --> TEN
    TEN --> PM & REG & SET & QR & FILE & JOB & QUEUE & PRICE & PAY & WS & REP
    JOB --> PRICE --> PAY
    PAY -->|"Auto Print ON: eligible jobs"| QUEUE
    JOB -->|"Auto Print OFF: admin approval"| QUEUE
    QUEUE <--> AG_AUTH
    AG_AUTH --> AG_EXEC --> AG_REC
    AG_DISC --> AG_CAP --> AG_MON
    AGENT <--> PRINTERS
    BE --> DB
    FILE --> FS
```

---

## 3. Core Architectural Decisions

| Decision | Choice | Rationale |
|---|---|---|
| **Backend Style** | Modular Monolith (`printflow-backend`) | Clean domain boundaries without distributed-systems overhead; easy to evolve later. |
| **Print Execution** | Separate Java Print Agent (`printflow-agent`) | Runs locally on shop Windows PCs to reach USB/LAN/IPP printers securely over outbound HTTPS/WS. |
| **Multi-Tenancy** | Shared Database, Shared Schema, Discriminator `shop_id` | Strict isolation enforced by `TenantContext`, `TenantContextResolver`, authorization filters, and tenant-scoped repositories. Never trust frontend `shopId`. |
| **Locations** | One location per shop (v1) | `shop_locations` table exists with a `UNIQUE (shop_id)` constraint in v1, allowing seamless future multi-branch expansion without changing child table patterns. |
| **Database Migrations** | Flyway (`V1`–`V4`) | Versioned, repeatable schema management. Hibernate uses `ddl-auto: validate` in production. |
| **Payment Modes** | Per-shop configurable via `PaymentProvider` interface | Supports disabled, cash, shop UPI QR, online gateway, or cash + online. Screenshots are never accepted as proof of payment. |
| **Subscriptions** | Deferred (no billing in v1) | `shops.subscription_status` is stored separately from `shops.status` so ordinary shop usage is never blocked. |
| **File Storage** | Private local/object storage root outside webroot | Files are validated (size, MIME, magic signature) and served only via authorized endpoints. |
| **Real-Time Updates** | WebSocket (STOMP) + polling fallback | Shop-scoped topics for printer status, queue, jobs, payments, and notifications. |

---

## 4. Module Structure

```
PrintFlow/
├── pom.xml                  # Parent Maven POM (Java 21 target, Spring Boot 3.4.5)
├── printflow-backend/       # Spring Boot 3.x REST + WebSocket backend
├── printflow-agent/         # Standalone Java Print Agent for Windows PCs
├── printflow-frontend/      # HTML5 / CSS3 / JS / Bootstrap 5 portals
├── docs/                    # Architecture and API documentation
├── README.md
└── PROGRESS.md              # Phase-by-phase development tracker
```

### Backend Package Layout (`com.printflow`)

- `config` — Security, WebSocket, JPA auditing, Flyway, storage configuration
- `common` — API response envelope, exception handling, base entity, health endpoints
- `tenant` — `TenantContext`, `TenantContextResolver`, tenant filters
- `auth` — Authentication, JWT/session handling, password recovery, RBAC
- `platform` — Super Admin APIs, platform admins, shop suspension/reactivation
- `shop` — Shop registration, profile, settings, print settings, locations
- `customer` — Customers, shop QR codes, temporary QR sessions
- `file` — Upload validation, PDFBox/ImageIO inspection, preview, retention cleanup
- `printer` — Printer catalog, capabilities, status history, compatibility matching
- `agent` — Agent registration, auth, heartbeat, job delivery API
- `pricing` — `PricingService`, shop-specific `price_rules`, price breakdown
- `payment` — `PaymentProvider` abstraction, cash/UPI/online verification, webhooks
- `queue` — Auto/manual print engine, printer reservation, concurrency, safe retries
- `notification` — WebSocket broadcasting & notification persistence
- `audit` — Immutable audit logging (including exceptional Super Admin access)
- `report` — Revenue, job volume, and printer utilization analytics

---

## 5. Database Schema (23 Tables across 4 Flyway Migrations)

1. **`V1__core_platform_and_tenant_schema.sql`**
   - `platform_admins`, `shops`, `shop_locations` (1:1 per shop in v1), `shop_roles`, `shop_permissions`, `shop_role_permissions`, `shop_users`, `shop_settings`
2. **`V2__printers_agents_and_settings_schema.sql`**
   - `shop_print_settings`, `shop_payment_configs`, `price_rules`, `print_agents`, `printers`
3. **`V3__customers_jobs_queue_and_payments_schema.sql`**
   - `customers`, `qr_sessions`, `print_jobs`, `print_job_files`, `print_job_settings`, `print_queue`, `print_attempts`, `payments`
4. **`V4__audit_notifications_and_seed_roles.sql`**
   - `audit_logs`, `notifications`, plus baseline system permissions (`VIEW_JOBS`, `APPROVE_JOBS`, `REJECT_JOBS`, `COLLECT_PAYMENTS`, `MANAGE_QUEUE`, `MONITOR_PRINTERS`, `VIEW_REPORTS`)
