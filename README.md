# PrintFlow — Multi-Tenant Smart Automated Printing SaaS Platform

PrintFlow is a multi-tenant automated printing SaaS platform where independent printing shops register, receive a unique customer QR code, configure printers, pricing, and optional payments, and automate print job execution via a local Java Print Agent.

## Modules

| Module | Path | Description |
|---|---|---|
| **Backend** | `printflow-backend/` | Java 21 / Spring Boot 3.4.x modular monolith (REST, WebSocket, JPA, Flyway, MySQL 8) |
| **Print Agent** | `printflow-agent/` | Independently deployable Java agent for Windows USB, network, and IPP printers |
| **Frontend** | `printflow-frontend/` | HTML5, CSS3, JavaScript, Bootstrap 5 portals (public, super admin, shop admin, staff, customer) |
| **Docs** | `docs/` | Architecture and design documentation (`docs/ARCHITECTURE.md`) |

## Prerequisites

- **Java**: JDK 21+ (compiled with `--release 21`)
- **Maven**: 3.9+
- **Database**: MySQL 8.0+

## Database Setup (MySQL 8)

Create the database and configure credentials via environment variables (or `application-dev.yml`):

```sql
CREATE DATABASE IF NOT EXISTS printflow CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

Environment variables:

- `DB_HOST` (default: `localhost`)
- `DB_PORT` (default: `3306`)
- `DB_NAME` (default: `printflow`)
- `DB_USERNAME` (default: `root`)
- `DB_PASSWORD` (required for live MySQL)

## Build & Run

```powershell
# Build all modules and run tests
mvn clean test

# Run the backend (dev profile)
mvn -pl printflow-backend spring-boot:run -Dspring-boot.run.profiles=dev
```

Health check endpoint:

```
GET http://localhost:8080/api/v1/health
```

## Documentation

- Architecture: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md)
- Development Progress: [`PROGRESS.md`](PROGRESS.md)
