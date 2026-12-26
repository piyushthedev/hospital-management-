# Project Audit — Metropolitan General Hospital Management System

> **Audit Date:** 2026-12-27  
> **Baseline Commit:** `7a78ffc` (`main`)  
> **Auditor Scope:** Complete repository inspection covering Spring Boot backend (`39` main Java files, `3` test suites), pure Node.js frontend server (`server.js`), vanilla JS SPA (`11` views, `14.4k` total backend+view LOC), PostgreSQL schema (`24` tables), Docker, Nginx, Jenkinsfile, Terraform (`app`, `oci`, `oke`), and Oracle OKE Kubernetes manifests.

---

## 1. Executive Summary

The repository is a functioning **3-tier modular monolith** (Nginx TLS → Node.js static proxy `:3000` + Spring Boot `4.1.2` / Java `21` API `:8080` → PostgreSQL `16`). Core workflows (Auth, Patients, Doctors, Departments, Appointments, Labsmart-format Laboratory, Pharmacy box inventory & POS billing, Billing/Invoices, Staff, Admin) are live and passing `23` backend tests + `3` frontend tests.

However, the audit identified **8 P0 Critical security/authorization issues**, **9 P1 High data-integrity/concurrency/architecture gaps**, and **P2/P3 enterprise gaps** that must be fixed on a dedicated development branch before treating this as a production-hardened healthcare platform.

---

## 2. Technology Stack & Verified Versions

| Layer | Technology | Verified Version / Config | Status |
| :--- | :--- | :--- | :--- |
| Backend Runtime | Java / Spring Boot | Java `21`, Spring Boot `4.1.2` (`backend/pom.xml:8,30`) | Current |
| Security / Persistence | Spring Security, `JdbcTemplate`, PostgreSQL | PostgreSQL `16` runtime, H2 test DB (`hibernate.ddl-auto=none`) | Manual DDL (no Flyway) |
| Frontend | HTML5, CSS3, Vanilla JS SPA | Zero framework, `11` views under `public/js/views/` | Functional; partial escaping |
| Frontend Proxy | Node.js HTTP proxy | `node:22-alpine` (`Dockerfile`), zero npm deps (`package.json`) | Clean; pure proxy |
| Edge Proxy | Nginx TLS | HTTP/2, Let's Encrypt, HSTS, `limit_req` auth/OTP (`deploy/nginx.conf`) | Good |
| Containers | Docker / Compose | Multi-stage non-root `10001:10001` Dockerfiles; `compose` uses weak defaults | Needs prod hardening |
| CI/CD & Scanners | Jenkins, SonarQube, Trivy, JaCoCo | `8`-stage `Jenkinsfile`, JaCoCo `0.8.12`, Sonar plugin `4.0.0.4121` | Missing image scan/staging/rollback |
| IaC / K8s | Terraform + Oracle OKE (`k8s/`) | Hardened non-root pods, `readOnlyRootFilesystem`, HPA `2–6` | Ready to promote after P0/P1 |

### Legacy / Redundant / Local Untracked Artifacts
- **`data/hospital.db`** (untracked, ignored by `.gitignore`): legacy SQLite prototype database. Do not commit or reference.
- **`hospital_management.pem`** (untracked, ignored by `.gitignore`): local private key file in workspace root. Move out of repo directory safely.
- **`deploy/backup.sh`**: legacy backup script defaulting `DB_PASSWORD` to `12345`; superseded by `deploy/backup-postgres.sh` and `deploy/backup-postgres-offsite.sh`.
- **`README.md` & `deploy/DEPLOYMENT_GUIDE.md`**: contain outdated Node.js + `node:sqlite` instructions and `src/core/` directory trees that no longer exist.
- **`sonar-project.properties`**: unrelated trailing whitespace modification observed in working tree (left untouched).

---

## 3. Security & Authorization Findings

### P0 — Critical (Fix Immediately on Dev Branch)

| ID | Location | Vulnerability / Bug | Impact |
| :--- | :--- | :--- | :--- |
| **SEC-01** | `AppointmentController.java:32-35` | `GET /api/appointments/{id}` lacks `assertPatientOwnsRecord` | Any authenticated patient can read another patient's appointment (IDOR). |
| **SEC-02** | `AppointmentController.java:52-60` | `PUT /api/appointments/{id}/reschedule` and `DELETE /api/appointments/{id}` lack ownership checks | Any patient can reschedule or cancel another patient's appointment (IDOR). |
| **SEC-03** | `BillingController.java:44-47` | `GET /api/billing/invoices/{id}/receipt` lacks `assertPatientOwnsRecord` | Any patient can view another patient's itemized bill/receipt (IDOR). |
| **SEC-04** | `PharmacyController.java:65-68` | `GET /api/pharmacy/prescriptions/{id}` lacks `assertPatientOwnsRecord` | Any patient can view another patient's diagnosis & prescriptions (IDOR). |
| **SEC-05** | `AuthService.java:286-318` | `POST /api/auth/biometric/login` trusts `email` + arbitrary `credentialId` with zero WebAuthn signature or challenge verification | Full passwordless account takeover of **any account including `admin`**. |
| **SEC-06** | `public/js/app.js:261-268`, `public/index.html:103-112` | Public frontend bundle ships plaintext passwords for all 7 seeded accounts (`credentialsMap` + Persona Switcher) | Exposes privileged default credentials to every visitor; violates production security. |
| **SEC-07** | `application.properties:16`, `JwtUtil.java:24`, `docker-compose.yml:9,31,32`, `deploy/backup.sh:20` | Hardcoded fallback secrets (`hospital-mgmt-sys-super-secret-key-2026`, `12345`, `hospital-production-jwt-secret-key-change-in-prod`) | Forged JWTs and trivial DB compromise if env vars are omitted outside `prod` profile. |
| **SEC-08** | `application.properties:23-24`, `k8s/configmap.yaml:11-12` | `OTP_EXPOSE_CODE=true` and `OTP_REQUIRE_LIVE_DELIVERY=false` return 6-digit OTP codes in API JSON when SMTP/SMS isn't configured | OTP authentication bypass if deployed to prod without live SMS/SMTP credentials. |

### P1 — High

| ID | Location | Issue | Impact |
| :--- | :--- | :--- | :--- |
| **SEC-09** | `JwtUtil.java` | 24h `HS256` access tokens only; no `jti`, no refresh rotation, no session revocation / logout-all-devices | Stolen tokens stay valid for 24h; no server-side logout. |
| **SEC-10** | `GlobalExceptionHandler.java:30-32` | Returns raw `ex.getMessage()` on generic `500` errors | Leaks SQL/internal error details to clients. |
| **SEC-11** | `AuthService.java` (all `audit.log` calls) | Logs hardcoded `127.0.0.1` instead of real client IP | Weakens forensic audit trail behind Nginx. |
| **SEC-12** | `AuthService.java` | No per-account lockout after repeated failed logins or failed OTP verification attempts; no forgot-password/reset endpoint | Brute-force exposure across distributed IPs. |
| **SEC-13** | `PatientService.java:125`, `DoctorService.java:99`, `StaffService.java:77`, `doctors.view.js:769`, `staff.view.js:240` | Hardcoded default employee/patient passwords (`Patient123!`, `Doctor123!`, `Staff123!`) when creating portal logins | Predictable credentials unless rotated. |
| **SEC-14** | `LabController.java:42-54` | Patients can view unverified/in-analysis lab orders and results before pathologist verification | Violates clinical verification workflow. |
| **SEC-15** | `PatientController.java:24`, `PharmacyController.java`, `LabController.java` | `7` roles today (`admin`, `doctor`, `staff`, `lab_staff`, `pharmacist`, `accountant`, `patient`) instead of `12` granular roles with resource-level care-team scoping | Over-broad access for clinical staff and doctors. |
| **SEC-16** | `public/js/views/*.js`, `app.js:249` | Several legacy views interpolate server/error strings directly into `innerHTML` without `escapeHtml` | Stored/reflected XSS risk if malicious input is entered. |
| **SEC-17** | `AuthInterceptor.java` | No fine-grained permission matrix (view/create/update/approve/export/manage) — coarse role arrays only | Hard to enforce least-privilege across 12 roles. |

---

## 4. Database, Concurrency & Business Logic Findings

| ID | Severity | Location | Finding |
| :--- | :--- | :--- | :--- |
| **DB-01** | **P1** | `DatabaseInitializer.java` | All `24` tables lack SQL `FOREIGN KEY` constraints, `CHECK` constraints, and Flyway/Liquibase versioned migrations. |
| **DB-02** | **P1** | `DatabaseInitializer.java` | Monetary columns use `DOUBLE PRECISION` instead of `NUMERIC(12,2)`; timestamps use `VARCHAR(64)` instead of `TIMESTAMPTZ`. |
| **DB-03** | **P1** | `PatientService.java:191-235` | `admit` and `discharge` lack `@Transactional` and atomic conditional bed updates (`WHERE status='available'`) — race condition can double-allocate one bed. Bed lifecycle lacks `reserved` and `cleaning` states. |
| **DB-04** | **P1** | `AppointmentService.java:59-165` | Double-booking check is non-atomic (no partial unique index); `updateStatus` permits invalid transitions (e.g., `cancelled → completed` generating an invoice!). |
| **DB-05** | **P1** | `PharmacyService.java:248-286` | `dispensePrescription` lacks `@Transactional`, does not block **expired medicines**, and does not support batch/FEFO allocation, partial dispensing, or returns. |
| **DB-06** | **P1** | `BillingService.java:249-292` | `recordPayment` lacks `@Transactional`, row locking, idempotency key / duplicate payment guard, and uses `double` (`+ 0.01` rounding tolerance). |
| **DB-07** | **P1** | `PatientService.java:299-313` | `serializeVitals` hand-rolls JSON without escaping `\`, `\n`, `\r`, `\t` (broken JSON on special characters). |
| **DB-08** | **P2** | `DatabaseInitializer.java` (`lab_report_files`) | Binary PDFs/images (`<=5MB`) stored in PostgreSQL `BYTEA`, inflating RAM and backup sizes instead of encrypted object storage. |
| **DB-09** | **P2** | `AppointmentController`, `PatientController`, etc. | Raw `Map<String, Object>` inputs instead of typed validated DTOs (`@Valid`); no pagination/sorting/OpenAPI (`/v3/api-docs`). |

---

## 5. Missing Hospital Modules & Role Portals (P2–P3)

- **Missing Roles (5):** `super_admin`, `hospital_admin` (split from `admin`), `nurse` (split from `staff`), `receptionist` (split from `staff`), `radiologist`, `hr_manager`, `inventory_manager`.
- **Missing Core Enhancements:** OPD/IPD separation with daily progress notes, MAR (medication administration records), nursing shift handover, reception queue tokens, lab specimen barcode/rejection/verification gate, pharmacy purchase orders & FEFO batch ledger, credit notes/refunds/reconciliation, duplicate patient detection, patient consent & documents.
- **Missing Departments (9):** Emergency & Triage, Radiology (X-ray/MRI/CT), Operation Theatre (OT), Blood Bank, HR Management, Inventory & Procurement, Housekeeping, Ambulance Management, Telemedicine.
- **UI/UX Enhancements:** Global auth-aware search, breadcrumbs, notification center, skeleton loaders, paginated/sortable tables, WCAG keyboard focus & contrast pass.
- **DevSecOps & Testing Gaps:** No Testcontainers PostgreSQL suite, no Playwright E2E/a11y tests, no Docker image build/scan/registry/staging/rollback stages in `Jenkinsfile`, CI/CD co-located on app VM, no Prometheus/Grafana dashboards or offsite encrypted backup bucket wired yet.

---

## 6. Risk Summary

| Priority | Count | Focus |
| :--- | :--- | :--- |
| **P0** | 8 | IDOR fixes, unsigned biometric takeover fix, remove public password map, secret/OTP fail-closed defaults |
| **P1** | 16 | Transactions/locking, expiry & state-machine guards, Flyway + `NUMERIC` money + FKs, JWT refresh/revocation, safe error/JSON handling, XSS cleanup, 12-role RBAC |
| **P2** | 6+ | Object storage, typed DTOs + OpenAPI + pagination, Prometheus/Grafana, Testcontainers/Playwright, staging CI/CD pipeline |
| **P3** | 9 | Emergency, Radiology, OT, Blood Bank, HR, Inventory, Housekeeping, Ambulance, Telemedicine |

*(See [IMPLEMENTATION_ROADMAP.md](IMPLEMENTATION_ROADMAP.md) for the phased execution plan.)*
