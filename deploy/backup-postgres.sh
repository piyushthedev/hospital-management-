#!/usr/bin/env bash
set -euo pipefail

DB_NAME="${DB_NAME:-hospital_db}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/hospital-db}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="${BACKUP_DIR}/${DB_NAME}_${TIMESTAMP}.sql.gz"
TMP_FILE="${OUT_FILE}.tmp"

mkdir -p "${BACKUP_DIR}"
chmod 700 "${BACKUP_DIR}"

su - postgres -c "pg_dump --no-owner --no-acl '${DB_NAME}'" | gzip -9 > "${TMP_FILE}"
gzip -t "${TMP_FILE}"
mv "${TMP_FILE}" "${OUT_FILE}"
chmod 600 "${OUT_FILE}"

find "${BACKUP_DIR}" -type f -name "${DB_NAME}_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete

echo "Backup created and verified: ${OUT_FILE} ($(du -h "${OUT_FILE}" | cut -f1))"
