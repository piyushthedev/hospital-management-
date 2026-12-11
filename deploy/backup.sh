#!/usr/bin/env bash
# ==============================================================================
# Automated PostgreSQL Database Backup and Rotation (Backend Database)
# Run via cron (e.g. daily at 2:00 AM)
# ==============================================================================

set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/hospital}"
PG_HOST="${PG_HOST:-localhost}"
PG_DB="${PG_DB:-hospital_db}"
PG_USER="${PG_USER:-hospital_user}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
TIMESTAMP=$(date +"%Y%m%d_%H%M%S")
BACKUP_FILE="${BACKUP_DIR}/hospital_pg_${TIMESTAMP}.sql.gz"

mkdir -p "$BACKUP_DIR"

echo ">>> Creating PostgreSQL backup of ${PG_DB}..."
PGPASSWORD="${DB_PASSWORD:-12345}" pg_dump -h "$PG_HOST" -U "$PG_USER" "$PG_DB" | gzip -c > "${BACKUP_FILE}"

echo ">>> Backup created successfully: ${BACKUP_FILE}"

# Rotate backups older than retention days
echo ">>> Pruning backups older than ${RETENTION_DAYS} days..."
find "$BACKUP_DIR" -type f -name "hospital_pg_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete

echo ">>> Backup and retention cleanup completed."
