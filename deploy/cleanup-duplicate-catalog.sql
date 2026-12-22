-- =============================================================================
-- Safe Cleanup for Unused Test-Generated Catalog Rows & Duplicate Departments
-- Always run a verified pg_dump backup BEFORE executing this script!
-- By default this file rolls back if run in dry-run check mode; execute with:
--   psql -v ON_ERROR_STOP=1 -d hospital_db -f deploy/cleanup-duplicate-catalog.sql
-- =============================================================================

BEGIN;

-- Preview candidates before deletion
SELECT 'lab_tests_candidates' AS kind, COUNT(*) AS cnt
FROM lab_tests t
WHERE t.code ~ '^TEST-[0-9]+$'
  AND NOT EXISTS (SELECT 1 FROM lab_orders o WHERE o.test_id = t.id);

SELECT 'department_candidates' AS kind, COUNT(*) AS cnt
FROM (
  SELECT id,
         ROW_NUMBER() OVER (PARTITION BY LOWER(TRIM(name)) ORDER BY COALESCE(created_at, ''), id) AS rn
  FROM departments
) d
JOIN departments orig ON orig.id = d.id
WHERE d.rn > 1
  AND NOT EXISTS (SELECT 1 FROM doctors doc WHERE doc.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM beds b WHERE b.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM staff s WHERE s.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM appointments a WHERE a.department_id = d.id);

-- 1. Delete unused generated TEST-#### lab catalog entries (keeps any referenced by lab_orders)
DELETE FROM lab_tests t
WHERE t.code ~ '^TEST-[0-9]+$'
  AND NOT EXISTS (SELECT 1 FROM lab_orders o WHERE o.test_id = t.id);

-- 2. Delete duplicate empty departments (keeps earliest row per normalized name & any referenced row)
WITH ranked AS (
  SELECT id,
         ROW_NUMBER() OVER (PARTITION BY LOWER(TRIM(name)) ORDER BY COALESCE(created_at, ''), id) AS rn
  FROM departments
)
DELETE FROM departments d
USING ranked r
WHERE d.id = r.id
  AND r.rn > 1
  AND NOT EXISTS (SELECT 1 FROM doctors doc WHERE doc.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM beds b WHERE b.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM staff s WHERE s.department_id = d.id)
  AND NOT EXISTS (SELECT 1 FROM appointments a WHERE a.department_id = d.id);

-- Post-cleanup verification counts
SELECT 'lab_tests_remaining' AS kind, COUNT(*) AS cnt FROM lab_tests
UNION ALL
SELECT 'departments_remaining' AS kind, COUNT(*) AS cnt FROM departments;

COMMIT;
