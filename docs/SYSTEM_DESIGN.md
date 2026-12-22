# Hospital Management System — System Design & Architecture

> **Scope:** Grounded directly in this repository (Spring Boot `4.1.2` / Java `21`, Node.js SPA proxy, PostgreSQL `16`, Nginx TLS, Jenkins + SonarQube + Trivy, Terraform, and OCI OKE Kubernetes manifests).

---

## 1. Requirements & Design Goals

### Functional Requirements
- **Multi-Persona Clinical Portal (6 roles):** `admin`, `doctor`, `staff` (nurse/reception), `lab_staff`, `accountant`, and `patient`.
- **Identity & Onboarding:** Dual login (**Patient** via Mobile/Email/Unique Patient ID + OTP or password; **Department** via Admin-issued account + mandatory first-login password reset). Admin exclusively provisions department accounts.
- **Patient Lifecycle & Unique ID:** Doctor/Nurse walk-in registration & bed admission issuing a cross-department Unique Patient ID (`PAT-*`), medical records/vitals, and discharge releasing the bed.
- **Scheduling & Care Delivery:** Doctor directory, appointment booking/lifecycle, doctor work queue (`Mark Attended`), admitted ward cards with live lab reports.
- **Diagnostic Laboratory & Pathology:** Blood vs. Other report catalog, slot booking (`walk_in` / `home_collection`), doctor referrals, multipart report upload (`PDF/PNG/JPG/TXT`, 5 MB max, magic-byte validation), and patient-scoped downloads.
- **Pharmacy, Billing & Governance:** Medicine inventory with low-stock alerts, prescription dispensing, itemized invoices/payments/saved payment methods, bed matrix, audit logs, and hospital settings.

### Non-Functional Requirements & Design Targets
| Dimension | Current Implementation | Production Target |
| :--- | :--- | :--- |
| **Security & Privacy** | TLS 1.2/1.3 (Let's Encrypt + HSTS), HS256 JWT (24h), salted `scrypt` (`N=16384, r=8, p=1`), `@RequireRole` RBAC, patient ownership checks, CSRF cookie repo, Nginx + API auth/OTP rate limiting, `X-Request-ID` tracing, `application-prod.properties` fail-closed profile | Externalized secrets via Vault/KMS, short-lived JWT + refresh/revocation, live OTP-only mode, encryption at rest, HIPAA/DISHA-aligned audit retention |
| **Availability & Reliability** | Single OCI VM co-hosting app, DB, and CI/CD; nightly verified `pg_dump` (14-day retention) | Multi-replica stateless pods via OKE HPA (`2–6` replicas), dedicated managed PostgreSQL with HA standby, automated PITR backups |
| **Performance** | Nginx gzip + keepalive (`32`), direct `JdbcTemplate` SQL, 11 targeted DB indexes, SPA static serving | Read replicas, object storage + CDN for lab report blobs, connection pool tuning |
| **Maintainability** | Modular monolith (11 controllers, 14 service/helper classes, 11 vanilla JS views), zero frontend DB deps | Flyway/Liquibase schema versioning, relational FK constraints, OpenAPI spec, structured JSON logging & tracing |
| **Portability** | Docker Compose, VM systemd + Nginx, Terraform (`app`, `oci`, `oke`), hardened non-root K8s manifests | Single GitOps promotion path from staging → OKE production |

---

## 2. Current Production Architecture (Single OCI VM)

Today, the system runs as a **3-tier modular monolith** behind Nginx TLS on `https://129.225.67.7.sslip.io` (`129.225.67.7`), with Jenkins and SonarQube co-located on the same host.

```mermaid
flowchart TD
    Client["Browser / Mobile / Tablet"] -->|"HTTPS 443 (TLS 1.2/1.3, HTTP/2)"| Nginx["Nginx Reverse Proxy + Rate Limit"]
    Nginx -->|"Static Assets & SPA /*"| Node["Node.js Proxy Server (:3000)"]
    Nginx -->|"REST API /api/*"| Boot["Spring Boot 4.1.2 API (:8080)"]
    Nginx -.->|"CI/CD UI /jenkins"| Jenkins["Jenkins Server"]
    Nginx -.->|"Quality UI /sonar"| Sonar["SonarQube Server"]
    Node -->|"Fallback Proxy /api/*"| Boot
    Boot -->|"RequestIdFilter + AuthRateLimit + AuthInterceptor"| Services["14 Services & Helpers (JdbcTemplate)"]
    Services -->|"JDBC Pool"| PG["PostgreSQL 16 (23 tables + 11 indexes + BYTEA)"]
    Services -.->|"SMTP / SMS"| OTP["OtpNotificationService"]
    Cron["Nightly Cron (02:00 UTC)"] -->|"pg_dump | gzip -9"| Backup["/var/backups/hospital-db (14d)"]
    PG --- Cron
```

### Architectural Style: Why a Modular Monolith?
- **Strong consistency across hospital domains:** Admitting a patient updates `patients`, `beds`, and `patient_admissions` inside one ACID PostgreSQL database; billing and lab reporting join cleanly with zero distributed transactions.
- **Simple operations:** One deployable JAR + one zero-dependency Node.js static server ([server.js](../server.js)).
- **Clear extraction boundaries:** Controllers and services are cleanly sliced by domain, allowing future extraction of high-churn services (e.g., Notifications/OTP, Lab File Processing, Billing) if load warrants it.

---

## 3. Component Breakdown

| Layer | Key Files / Modules | Responsibility |
| :--- | :--- | :--- |
| **Edge / TLS** | [nginx.conf](../deploy/nginx.conf) | TLS termination, HTTP→HTTPS redirect, ACME challenges, gzip, `25M` max body, HSTS, `limit_req` auth/OTP throttling (`429`), security headers, `Secure; SameSite=Lax` cookie attributes |
| **Frontend Server** | [server.js](../server.js), `public/index.html`, `public/css/styles.css` | Pure static SPA server (zero DB dependencies), `/frontend-health`, directory traversal guard, fallback `/api/*` HTTP/HTTPS proxy |
| **Frontend SPA** | `public/js/api.js`, `public/js/app.js`, 11 views in `public/js/views/` | Role-aware dashboard & navigation, responsive phone/tablet/desktop UI, universal mobile card tables, modal workflows (`login`, `dashboard`, `patients`, `doctors`, `appointments`, `departments`, `lab`, `pharmacy`, `staff`, `billing`, `admin`) |
| **Security & Observability** | `SecurityConfig.java`, `RequestIdFilter.java`, `AuthRateLimitInterceptor.java`, `AuthInterceptor.java`, `JwtUtil.java`, `ScryptUtil.java` | Stateless sessions, CSRF cookie repository, `X-Request-ID` MDC correlation, per-IP fixed-window rate limiting on auth/OTP, Bearer JWT verification (constant-time `MessageDigest.isEqual`), `@RequireRole` RBAC, patient ownership checks |
| **API Layer** | 11 controllers under `backend/src/main/java/com/hospital/management/controller/` | REST JSON endpoints + multipart lab report upload/download + `/api/health` |
| **Business Logic** | 12 domain services + `EntityLookupService` & `HelperUtil` | Auth/OTP, patient/bed lifecycle, scheduling, lab orders & blob validation, pharmacy stock/dispensing, billing/invoices/payments, audit logging |
| **Persistence** | `DatabaseInitializer.java` | Explicit `CREATE TABLE IF NOT EXISTS` DDL for 23 tables, 11 query indexes, idempotent column migrations, seed data, PostgreSQL `16` runtime / H2 in-memory tests (`hibernate.ddl-auto=none`) |
| **Backup & Ops** | [backup-postgres.sh](../deploy/backup-postgres.sh), [hospital.service](../deploy/hospital.service) | Atomic temp-file `pg_dump` + `gzip -t` integrity check, `0600` perms, 14-day rotation |

---

## 4. Core Security & Request Flows

### 4.1 Patient OTP Login & Unique ID Resolution

```mermaid
sequenceDiagram
    actor Patient
    participant UI as "SPA (login.view.js)"
    participant API as "AuthController / AuthService"
    participant DB as "PostgreSQL (otp_codes / users / patients)"
    participant Notify as "OtpNotificationService"

    Patient->>UI: Enter Mobile, Email, or PAT-xxxx
    UI->>API: POST /api/auth/otp/send
    API->>DB: Lookup user or walk-in patient record
    API->>DB: Insert 6-digit OTP (consumed=0, expires_at)
    API->>Notify: Dispatch email/SMS (or sandbox if configured)
    API-->>UI: 200 Dispatched status
    Patient->>UI: Submit OTP code
    UI->>API: POST /api/auth/otp/verify
    API->>DB: Validate code, expiry, mark consumed=1
    API->>DB: Auto-link walk-in patient to user account if needed
    API-->>UI: HS256 JWT (24h) + user profile
    UI->>API: GET /api/patients/me (Bearer JWT)
    API-->>UI: Scoped patient profile, appointments & lab reports
```

### 4.2 Department Account First-Login Password Rotation

```mermaid
sequenceDiagram
    actor Admin
    actor Staff as "Doctor / Nurse / Lab / Accountant"
    participant API as "AdminController / AuthController"
    participant DB as "PostgreSQL (users / audit_logs)"

    Admin->>API: POST /api/admin/users (create dept account)
    API->>DB: Store scrypt hash + must_change_password=1
    Note over API: Public /api/auth/register blocks dept roles (403)
    Staff->>API: POST /api/auth/login (temp password)
    API->>DB: Verify scrypt hash
    API-->>Staff: JWT + must_change_password=true
    Staff->>API: Force change-password flow
    API->>DB: Save new scrypt hash, must_change_password=0, password_changed_at
    API->>DB: Append audit_logs (FIRST_LOGIN_PASSWORD_CREATED)
    Note over Admin: Admin sees status & timestamp (never plaintext)
```

### 4.3 Lab Report Upload & Patient-Scoped Download

```mermaid
sequenceDiagram
    actor Patient
    actor Lab as "Lab Staff (lab_staff)"
    participant API as "LabController / LabService"
    participant DB as "PostgreSQL (lab_orders / lab_report_files)"

    Patient->>API: POST /api/lab/orders (patient scoped server-side)
    API->>DB: Insert lab_orders (status=ordered, slot, collection_type)
    Lab->>API: POST /api/lab/orders/{id}/report (multipart, max 5MB)
    API->>API: Validate extension & magic bytes (PDF/PNG/JPG/TXT)
    API->>DB: Store BYTEA in lab_report_files + update order metadata & status=completed
    Patient->>API: GET /api/lab/orders/{id}/report (Bearer JWT)
    API->>API: assertPatientOwnsRecord(authUser, order.patient_id)
    API-->>Patient: Stream bytes (Content-Disposition: attachment, nosniff, no-store)
```

---

## 5. Data Model (23 Tables)

Schema is managed explicitly in [DatabaseInitializer.java](../backend/src/main/java/com/hospital/management/config/DatabaseInitializer.java). Relationships below are **logical references enforced in the service layer** (SQL `FOREIGN KEY` constraints are planned via Flyway — see Section 10).

```mermaid
erDiagram
    users ||--o| patients : "user_id"
    users ||--o| doctors : "user_id"
    users ||--o| staff : "user_id"
    users ||--o{ otp_codes : "email/phone"
    users ||--o{ biometric_credentials : "user_id"
    users ||--o{ payment_methods : "user_id"
    users ||--o{ audit_logs : "user_id"

    departments ||--o{ doctors : "department_id"
    departments ||--o{ beds : "department_id"
    departments ||--o{ staff : "department_id"
    departments ||--o{ appointments : "department_id"

    patients ||--o{ patient_admissions : "patient_id"
    beds ||--o{ patient_admissions : "bed_id"
    beds ||--o| patients : "current_patient_id"

    patients ||--o{ medical_records : "patient_id"
    doctors ||--o{ medical_records : "doctor_id"

    patients ||--o{ appointments : "patient_id"
    doctors ||--o{ appointments : "doctor_id"

    lab_tests ||--o{ lab_orders : "test_id"
    patients ||--o{ lab_orders : "patient_id"
    doctors ||--o{ lab_orders : "doctor_id"
    lab_orders ||--o| lab_report_files : "order_id (BYTEA)"

    patients ||--o{ prescriptions : "patient_id"
    doctors ||--o{ prescriptions : "doctor_id"
    prescriptions ||--o{ prescription_items : "prescription_id"
    medicines ||--o{ prescription_items : "medicine_id"

    patients ||--o{ invoices : "patient_id"
    appointments ||--o| invoices : "appointment_id"
    invoices ||--o{ invoice_items : "invoice_id"
    invoices ||--o{ payments : "invoice_id"
```

### Standalone Configuration Table
- `hospital_settings` (`key` PK, `value`, `description`): campus metadata, hotline, currency, tax rate, visiting hours.

### Design Note on Denormalization
Tables such as `appointments`, `lab_orders`, `invoices`, `prescriptions`, and `beds` store snapshot display strings (`patient_name`, `doctor_name`, `department_name`, `test_name`) to serve list views without joins. Keep update hooks in mind when renaming entities.

---

## 6. Key Domain State Machines

### Inpatient Bed & Admission Lifecycle

```mermaid
stateDiagram-v2
    [*] --> available
    available --> occupied : Admit patient (doctor / staff / admin)
    occupied --> available : Discharge patient (closes patient_admissions)
    available --> maintenance : Mark maintenance (admin / staff)
    maintenance --> available : Return to service
```

### Laboratory Order Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ordered : Patient books slot / Doctor refers
    ordered --> sample_collected : Specimen logged
    sample_collected --> in_analysis : Lab processing
    ordered --> completed : Upload validated report (mark_completed=true)
    sample_collected --> completed : Publish report
    in_analysis --> completed : Publish report
    ordered --> cancelled : Cancel order
    sample_collected --> cancelled : Cancel order
```

---

## 7. API Surface & RBAC Matrix

All `/api/*` endpoints require a Bearer JWT except `/api/health`, `/api/auth/login`, `/api/auth/register`, `/api/auth/otp/{send,verify}`, and `/api/auth/biometric/{challenge,login}`.

| Base Path | Controller | Core Capabilities | Allowed Roles (Mutations / Restricted Reads) |
| :--- | :--- | :--- | :--- |
| `/api/health` | `HealthController` | Liveness/readiness health JSON | Public |
| `/api/auth` | `AuthController` | Login, Patient signup, OTP send/verify, biometric login, profile, password change | Public entrypoints (rate-limited); dept role signup blocked (`403`) |
| `/api/patients` | `PatientController` | Self profile (`/me`), CRUD, admit, discharge, medical records | List: non-patient; Write/Admit/Record: `admin`, `doctor`, `staff`; Delete: `admin` |
| `/api/doctors` | `DoctorController` | Directory, schedule, availability, CRUD | Read: authenticated; Edit/Availability: `admin`, `doctor`; Create/Delete: `admin` |
| `/api/departments` | `DepartmentController` | Units, head doctor, department members | Read: authenticated; Write: `admin` |
| `/api/appointments` | `AppointmentController` | Slot booking, status transitions (`completed` = Visited), cancellation | Patient scoped to own records; clinical transitions guarded |
| `/api/lab` | `LabController` | Catalog, slot booking, status update, multipart report upload/download | Add test/Delete order: `admin`; Status/Upload: `lab_staff`, `admin`, `doctor`, `staff`; Download: patient-scoped |
| `/api/pharmacy` | `PharmacyController` | Metrics, medicine inventory, stock adjust, prescriptions, dispensing | Inventory write: `admin`, `staff`; Prescribe/dispense role-guarded |
| `/api/staff` | `StaffController` | Roster, staff profiles | Read: authenticated; Create/Update/Delete: `admin` |
| `/api/billing` | `BillingController` | Invoices, payments, saved payment methods | Finance/admin mutations; patient scoped to own records |
| `/api/admin` | `AdminController` | Overview KPIs, audit logs, settings, beds, user provisioning & password reset | Overview: non-patient/non-lab; Beds write: `admin`/`staff`; Users/Audit/Settings: `admin` |

---

## 8. CI/CD, DevSecOps & Deployment Topologies

```mermaid
flowchart LR
    Git["GitHub main"] -->|"pollSCM H/5"| Env["1. Check Env"]
    Env --> NodeT["2. npm test (Frontend)"]
    NodeT --> Mvn["3. mvnw clean verify + JaCoCo"]
    Mvn --> Sonar["4. SonarQube Analysis"]
    Sonar --> TFVal["5. Terraform fmt & validate (app/oci/oke)"]
    TFVal --> Trivy["6. Trivy FS Scan (vuln/misconfig/secret)"]
    Trivy --> Arch["7. Archive JAR & Reports"]
    Arch -->|"DEPLOY_WITH_TERRAFORM=true"| Deploy["8. Terraform Plan & Apply"]
    Deploy --> Prod["OCI VM Live (Nginx + Boot + Node + PG)"]
```

### Supported Deployment Modes in This Repo
| Mode | Files | Best For | Key Characteristics |
| :--- | :--- | :--- | :--- |
| **OCI Single VM (Active)** | [terraform/app](../terraform/app/main.tf), [terraform/oci](../terraform/oci/network.tf), [deploy/](../deploy/nginx.conf) | Low-cost MVP / dev / single-hospital demo | Free-tier friendly, TLS via Let's Encrypt, nightly `pg_dump`, co-hosts Jenkins & SonarQube |
| **Docker Compose** | [docker-compose.yml](../docker-compose.yml), [Dockerfile](../Dockerfile) | Local reproducible full-stack dev | `postgres:16-alpine` + `eclipse-temurin:21-jre-alpine` + frontend container |
| **Oracle OKE (Kubernetes)** | [terraform/oke](../terraform/oke/cluster.tf), [k8s/](../k8s/kustomization.yaml) | Production HA & horizontal scale | Hardened non-root containers, `readOnlyRootFilesystem`, `seccomp RuntimeDefault`, HPA `2–6` pods @ `75%` CPU, `StatefulSet` PG (`20Gi oci-bv` PVC) |

---

## 9. Target Scale-Out Architecture (Production HA)

```mermaid
flowchart TD
    Users["Patients / Clinicians / Mobile"] --> WAF["DNS + OCI WAF + TLS Load Balancer"]
    WAF -->|"Static / SPA"| FE["Frontend Deployment (OKE HPA 2-6)"]
    WAF -->|"/api/*"| BE["Spring Boot API (OKE HPA 2-6)"]
    BE --> Redis["Managed Redis (Rate Limit, OTP TTL, JWT Revocation)"]
    BE --> PGPrimary["Managed PostgreSQL Primary (Multi-AD HA)"]
    PGPrimary -->|"Streaming Replication"| PGReplica["Read Replica (Reports & Analytics)"]
    BE --> Obj["OCI Object Storage (Encrypted Lab PDFs + Pre-Auth URLs)"]
    BE --> MQ["Async Queue (OTP Email/SMS, Audit Export, PDF Jobs)"]
    BE --> Vault["OCI Vault / KMS (JWT Keys, DB Creds, SMTP/SMS Secrets)"]
    BE -.->|"OTel Metrics, Logs, Traces"| Obs["Prometheus / Grafana / Loki / Alerts"]
    PGPrimary -.->|"PITR + Offsite Backup"| BackupObj["Immutable Backup Bucket"]
```

---

## 10. Hardening Status & Roadmap

| Priority | Area | Status | Action / Next Step |
| :--- | :--- | :--- | :--- |
| **P0** | **Auth & OTP Rate Limiting** | **Implemented** | Nginx `limit_req` (`20r/m` auth, `10r/m` OTP) + Spring Boot `AuthRateLimitInterceptor` (`429` + `Retry-After`) |
| **P0** | **Fail-Closed Production Profile** | **Implemented (`prod` profile)** | `application-prod.properties` requires `JWT_SECRET` (no default fallback), sets `OTP_EXPOSE_CODE=false`, `OTP_REQUIRE_LIVE_DELIVERY=true`. Activate `SPRING_PROFILES_ACTIVE=prod` once SMTP/SMS is configured |
| **P1** | **Database Query Indexes** | **Implemented** | 11 `CREATE INDEX IF NOT EXISTS` indexes in `DatabaseInitializer.java` across appointments, lab orders, invoices, payments, records, admissions, audit logs, OTP, and users |
| **P1** | **Request Correlation Tracing** | **Implemented** | `RequestIdFilter` propagates/generates sanitized `X-Request-ID` header + SLF4J `MDC` context |
| **P1** | **CI/CD Blast Radius** | Planned | Move Jenkins & SonarQube off the app VM to eliminate resource contention |
| **P1** | **Schema Migrations & FKs** | Planned | Introduce Flyway versioned migrations and SQL `FOREIGN KEY` constraints |
| **P1** | **Token Security & Revocation** | Planned | Shorten access TTL (`15–30 min`), `HttpOnly` refresh rotation + `jti` revocation in Redis/DB, migrate to `RS256`/`ES256` |
| **P1** | **Lab File Storage** | Planned | Move `lab_report_files` binaries out of PostgreSQL `BYTEA` to encrypted OCI Object Storage |
| **P2** | **Observability & Offsite DR** | Planned | Internal Prometheus metrics, centralized logs/alerts, offsite encrypted `pg_dump` backups + restore drills, OKE cutover |
| **P2** | **Test DB Isolation** | Planned | Keep mutating smoke tests strictly against staging/H2; clean stale `TEST-####` catalog rows when confirmed |
