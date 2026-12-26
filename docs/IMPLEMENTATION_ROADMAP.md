# Implementation Roadmap — Metropolitan General HMS

> **Companion to:** [PROJECT_AUDIT.md](PROJECT_AUDIT.md)  
> **Working Branch Strategy:** All changes happen on dedicated feature branches (`feat/*`) with small, traceable commits. Production (`main` / OCI VM) is never modified without explicit approval and passing verification.

---

## Execution Phases

| Phase | Scope | Priority | Key Deliverables & Exit Criteria | Status |
| :--- | :--- | :--- | :--- | :--- |
| **Phase 1** | Complete Repository Audit | P0 | `docs/PROJECT_AUDIT.md`, `docs/IMPLEMENTATION_ROADMAP.md`, dedicated dev branch | **DONE** |
| **Phase 2** | Critical Auth, Security & IDOR Fixes | **P0** | Fix `SEC-01`..`SEC-08`, `SEC-10`, `SEC-11`, `DB-07`: ownership checks on all `/{id}` endpoints, disable unsigned biometric bypass, strip plaintext passwords from `app.js`, mask 500 internal errors, log real client IP, use Jackson for vitals JSON, regression tests passing | **NEXT (in progress on dev branch)** |
| **Phase 3** | Data Integrity, Transactions & Bug Fixes | **P1** | Fix `DB-03`..`DB-06`: `@Transactional` + atomic bed admission/discharge, appointment valid status transitions, pharmacy expiry check & transactional dispensing, billing transactional payment + idempotency key, safe HTML escaping audit | Planned |
| **Phase 4** | Flyway Migrations & Schema Normalization | **P1** | `V1__baseline.sql` (non-destructive baseline), `V2__constraints_and_numeric.sql` (`NUMERIC(12,2)`, `TIMESTAMPTZ`, FKs, unique partial index on doctor slot, soft-delete/archival columns), `docs/DATABASE_DESIGN.md` | Planned |
| **Phase 5** | Granular 12-Role RBAC & Token Lifecycle | **P1** | Permission matrix (`super_admin`, `hospital_admin`, `doctor`, `nurse`, `receptionist`, `lab_technician`, `pharmacist`, `accountant`, `radiologist`, `hr_manager`, `inventory_manager`, `patient`), access/refresh token rotation + `jti` revocation + logout-all-devices + account lockout + forgot/reset password, `docs/RBAC_MATRIX.md`, `docs/SECURITY.md` | Planned |
| **Phase 6** | Role Portals & Core Clinical Workflows | **P1–P2** | Dedicated **Nurse**, **Receptionist**, enhanced **Doctor** (signed/versioned records, referrals, discharge summaries), **OPD/IPD** separation, bed states (`available → reserved → occupied → cleaning → available` + `maintenance`), **Patient** duplicate detection, consent, QR ID & verified-only lab reports | Planned |
| **Phase 7** | Pharmacy, Lab & Finance Integration | **P2** | Batch/FEFO stock, purchase orders, returns, lab barcode/rejection/amendment/critical alerts, billing `BigDecimal`, credit notes/refunds/TPA claims/daily reconciliation, move `lab_report_files` to encrypted OCI Object Storage | Planned |
| **Phase 8** | Additional Hospital Departments | **P3** | Ordered delivery: (1) Emergency & Triage, (2) Radiology, (3) Operation Theatre, (4) Blood Bank, (5) HR Management, (6) Inventory & Procurement, (7) Housekeeping, (8) Ambulance, (9) Telemedicine | Planned |
| **Phase 9** | UI/UX, Accessibility & API Standards | **P2** | Typed DTOs + `@Valid`, `/api/v1` + OpenAPI/Swagger, pagination/sorting, global auth-aware search, breadcrumbs, notification center, skeletons, WCAG keyboard/contrast pass, `docs/API_DOCUMENTATION.md` | Planned |
| **Phase 10** | Testing, DevSecOps & DR Hardening | **P2** | Testcontainers PostgreSQL suite, Playwright E2E + a11y, k6 load tests, Jenkins image build/push/Trivy image scan/staging/manual prod approval/rollback, Prometheus/Grafana/Loki, encrypted offsite backups + restore drills, `docs/TEST_REPORT.md`, `docs/DEPLOYMENT_GUIDE.md`, `docs/DISASTER_RECOVERY.md`, `CHANGELOG.md` | Planned |

---

## Non-Negotiable Safety Gates
1. **Zero destructive production changes:** Never drop/reset `hospital_db` or deploy breaking schema migrations automatically to `main`.
2. **Real verification only:** Every phase records exact executed commands and pass/fail counts in `docs/TEST_REPORT.md`.
3. **No secrets or demo bypasses in production:** `prod` profile fails closed if `JWT_SECRET`, `DB_PASSWORD`, or live OTP credentials are missing; no plaintext credentials in public JS.
4. **Backward compatibility:** Preserve working URLs, existing patient/lab/pharmacy records, and non-breaking API envelopes while introducing `/api/v1` and Flyway incrementally.
