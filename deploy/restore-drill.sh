#!/usr/bin/env bash
# ==============================================================================
# Non-Destructive PostgreSQL Restore Drill (2C)
# Verifies backup integrity and restores into a temporary database, checks row
# counts across core tables, then drops the temporary database automatically.
# Usage: sudo bash deploy/restore-drill.sh /var/backups/hospital-db/<file>.sql.gz[.gpg]
# ==============================================================================
set -euo pipefail

BACKUP_FILE="${1:-}"
BACKUP_ENCRYPTION_PASSPHRASE_FILE="${BACKUP_ENCRYPTION_PASSPHRASE_FILE:-}"
TEMP_DB="hospital_restore_drill_$(date -u +%Y%m%d%H%M%S)"
TMP_DECRYPTED=""

if [[ -z "${BACKUP_FILE}" || ! -f "${BACKUP_FILE}" ]]; then
  echo "Usage: $0 <path-to-backup.sql.gz-or-.sql.gz.gpg>" >&2
  exit 1
fi

cleanup() {
  if [[ -n "${TMP_DECRYPTED}" ]]; then
    rm -f "${TMP_DECRYPTED}"
  fi
  su - postgres -c "psql -v ON_ERROR_STOP=0 -c \"DROP DATABASE IF EXISTS ${TEMP_DB};\"" >/dev/null 2>&1 || true
}
trap cleanup EXIT

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  echo "[drill] Verifying SHA-256 checksum..."
  sha256sum -c "${BACKUP_FILE}.sha256"
fi

SQL_GZ_FILE="${BACKUP_FILE}"
if [[ "${BACKUP_FILE}" == *.gpg ]]; then
  if [[ -z "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" || ! -r "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" ]]; then
    echo "[drill] ERROR: Encrypted backup requires readable BACKUP_ENCRYPTION_PASSPHRASE_FILE" >&2
    exit 1
  fi
  TMP_DECRYPTED="$(mktemp /tmp/hms_drill_XXXXXX.sql.gz)"
  chmod 600 "${TMP_DECRYPTED}"
  echo "[drill] Decrypting backup archive..."
  gpg --batch --yes --pinentry-mode loopback \
    --passphrase-file "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" \
    -o "${TMP_DECRYPTED}" \
    -d "${BACKUP_FILE}"
  SQL_GZ_FILE="${TMP_DECRYPTED}"
fi

echo "[drill] Verifying gzip integrity..."
gzip -t "${SQL_GZ_FILE}"

echo "[drill] Creating temporary database '${TEMP_DB}'..."
su - postgres -c "createdb '${TEMP_DB}'"

echo "[drill] Restoring archive into '${TEMP_DB}'..."
zcat "${SQL_GZ_FILE}" | su - postgres -c "psql -v ON_ERROR_STOP=1 -q '${TEMP_DB}'"

echo "[drill] Verifying core table row counts:"
su - postgres -c "psql -d '${TEMP_DB}' -c \"
SELECT table_name, (xpath('/row/cnt/text()', query_to_xml(format('SELECT count(*) AS cnt FROM %I.%I', table_schema, table_name), false, true, '')))[1]::text::int AS row_count
FROM information_schema.tables
WHERE table_schema = 'public' AND table_name IN ('users','patients','doctors','departments','lab_tests','lab_orders','appointments','invoices')
ORDER BY table_name;
\""

echo "[drill] SUCCESS: Backup restored and verified cleanly. Temporary DB dropped."
