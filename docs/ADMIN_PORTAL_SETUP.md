# WARLI HERITAGE / AASHA Foundation — Standalone Admin Portal Guide

## Architecture Overview
- **Customer Storefront (`frontend/`)** — Runs independently on `http://localhost:5173`. Contains zero admin routes, zero admin portal UI, and zero hardcoded admin credentials.
- **Standalone Admin Portal (`admin-portal/`)** — Dedicated Vite + React + TypeScript application running independently on `http://localhost:5174`.
- **Backend API (`backend/`)** — Spring Boot 3.2.4 REST API running on `http://localhost:8081` (proxies `/api` from both frontends).

## Running Simultaneously on Localhost

### Terminal 1 — Backend API (port 8081)
On Windows (using JDK 17):
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.15.6-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
cd backend
.\mvnw.cmd spring-boot:run
```
*(Or run the packaged JAR directly once built with `.\mvnw.cmd -DskipTests package`: `java -jar target/impact-ecommerce-1.0.0-SNAPSHOT.jar`.)*

### Terminal 2 — Customer Storefront (port 5173)
```powershell
cd frontend
npm install
npm run dev
```
Open: `http://localhost:5173`

### Terminal 3 — Independent Admin Portal (port 5174)
```powershell
cd admin-portal
npm install
npm run dev
```
Open: `http://localhost:5174`

## Administrator Authentication & Security
- Dedicated endpoints under `/api/admin/auth/*` (`login`, `logout`, `me`, `profile`, `password`).
- `CUSTOMER` accounts are explicitly rejected (`403 Forbidden`) by `/api/admin/auth/login` and all `/api/admin/**` routes.
- Issues an `HttpOnly`, `SameSite=Lax` cookie (`ngo_admin_token`) scoped to `/api/admin` (`ADMIN_COOKIE_SECURE=true` in HTTPS production). No admin JWT is stored in `localStorage`.
- Failed admin login attempts are rate-limited (`LoginRateLimiter`: 5 failures / 15-minute window -> HTTP `429`).
- Signing out, changing password, or deactivating a user increments `users.token_version`, immediately invalidating prior tokens server-side.
- All administrative mutations, logins, denials, and report exports are recorded in the append-only `audit_logs` table (viewable only by `SUPER_ADMIN`).

## Role Matrix
- `SUPER_ADMIN`: Complete access, staff creation, role assignment, audit logs, platform settings.
- `ADMIN`: Products, categories, inventory, orders, payments, customer management, campaigns, impact content, announcements, messages, reports.
- `STAFF`: Read-only catalog/orders/payments + manage campaigns, impact, stories, announcements, contact messages.
- `INVENTORY_MANAGER`: Products, categories, inventory adjustments & movement history, product/inventory reports.
- `DISPATCHER`: Order fulfillment, shipping tracking updates, payment verification ledger.
- `CUSTOMER`: Blocked from the Admin Portal and all `/api/admin/**` endpoints.

## Database Additions
See [`backend/docs/migrations/V2__admin_portal_tables.sql`](../backend/docs/migrations/V2__admin_portal_tables.sql) for the schema additions (included in the Flyway baseline migration):
- `users.token_version`
- `announcements.starts_at`, `announcements.ends_at`
- `contact_messages.category`, `contact_messages.archived`
- `audit_logs`
- `inventory_movements`
- `platform_settings`

See [V3__website_operations_maintenance.sql](file:///c:/Users/Rohan/ngo%20project/backend/docs/migrations/V3__website_operations_maintenance.sql) for the Website Operations & Maintenance schema additions:
- `products.seo_title`, `products.seo_description`, `products.seo_keywords`, `products.tags`
- `project_documents`, `website_reviews`, `maintenance_tasks`, `training_resources`, `annual_performance_reports`
- Optional Google integrations env vars: `GA4_MEASUREMENT_ID`, `GOOGLE_SEARCH_CONSOLE_PROPERTY`, `GOOGLE_MERCHANT_ID` (never simulated when unset).
