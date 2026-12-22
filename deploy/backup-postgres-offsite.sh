#!/usr/bin/env bash
# ==============================================================================
# Offsite Encrypted PostgreSQL Backup with Checksum & Retention (2C)
# Supports local atomic dump, optional GPG AES-256 encryption, and optional
# upload to OCI Object Storage (`oci`) or S3-compatible storage (`aws`).
# ==============================================================================
set -euo pipefail

DB_NAME="${DB_NAME:-hospital_db}"
BACKUP_DIR="${BACKUP_DIR:-/var/backups/hospital-db}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
BASE_NAME="${DB_NAME}_${TIMESTAMP}.sql.gz"
PLAIN_FILE="${BACKUP_DIR}/${BASE_NAME}"
TMP_FILE="${PLAIN_FILE}.tmp"
FINAL_FILE="${PLAIN_FILE}"

# Optional encryption (path to file containing passphrase; avoids CLI argv leaks)
BACKUP_ENCRYPTION_PASSPHRASE_FILE="${BACKUP_ENCRYPTION_PASSPHRASE_FILE:-}"

# Optional offsite destinations
OCI_BACKUP_NAMESPACE="${OCI_BACKUP_NAMESPACE:-}"
OCI_BACKUP_BUCKET="${OCI_BACKUP_BUCKET:-}"
OCI_BACKUP_PREFIX="${OCI_BACKUP_PREFIX:-postgres-backups}"
S3_BACKUP_URI="${S3_BACKUP_URI:-}"

cleanup_tmp() {
  rm -f "${TMP_FILE}" "${PLAIN_FILE}.gpg.tmp"
}
trap cleanup_tmp EXIT

umask 077
mkdir -p "${BACKUP_DIR}"
chmod 700 "${BACKUP_DIR}"

echo "[backup] Dumping PostgreSQL database '${DB_NAME}'..."
su - postgres -c "pg_dump --no-owner --no-acl '${DB_NAME}'" | gzip -9 > "${TMP_FILE}"
gzip -t "${TMP_FILE}"
mv "${TMP_FILE}" "${PLAIN_FILE}"
chmod 600 "${PLAIN_FILE}"

if [[ -n "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" ]]; then
  if [[ ! -r "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" ]]; then
    echo "[backup] ERROR: passphrase file not readable: ${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" >&2
    exit 1
  fi
  if ! command -v gpg >/dev/null 2>&1; then
    echo "[backup] ERROR: gpg is required when BACKUP_ENCRYPTION_PASSPHRASE_FILE is set" >&2
    exit 1
  fi
  echo "[backup] Encrypting archive with AES-256 (GPG symmetric)..."
  gpg --batch --yes --pinentry-mode loopback \
    --cipher-algo AES256 \
    --passphrase-file "${BACKUP_ENCRYPTION_PASSPHRASE_FILE}" \
    -o "${PLAIN_FILE}.gpg.tmp" \
    -c "${PLAIN_FILE}"
  mv "${PLAIN_FILE}.gpg.tmp" "${PLAIN_FILE}.gpg"
  chmod 600 "${PLAIN_FILE}.gpg"
  rm -f "${PLAIN_FILE}"
  FINAL_FILE="${PLAIN_FILE}.gpg"
fi

sha256sum "${FINAL_FILE}" > "${FINAL_FILE}.sha256"
chmod 600 "${FINAL_FILE}.sha256"
echo "[backup] Verified local archive: ${FINAL_FILE} ($(du -h "${FINAL_FILE}" | cut -f1))"

UPLOADED=false

if [[ -n "${OCI_BACKUP_BUCKET}" && -n "${OCI_BACKUP_NAMESPACE}" ]]; then
  if command -v oci >/dev/null 2>&1; then
    OBJECT_NAME="${OCI_BACKUP_PREFIX}/$(basename "${FINAL_FILE}")"
    echo "[backup] Uploading to OCI Object Storage: oci://${OCI_BACKUP_NAMESPACE}/${OCI_BACKUP_BUCKET}/${OBJECT_NAME}"
    oci os object put \
      --namespace "${OCI_BACKUP_NAMESPACE}" \
      --bucket-name "${OCI_BACKUP_BUCKET}" \
      --name "${OBJECT_NAME}" \
      --file "${FINAL_FILE}" \
      --force
    oci os object put \
      --namespace "${OCI_BACKUP_NAMESPACE}" \
      --bucket-name "${OCI_BACKUP_BUCKET}" \
      --name "${OBJECT_NAME}.sha256" \
      --file "${FINAL_FILE}.sha256" \
      --force
    UPLOADED=true
  else
    echo "[backup] WARN: OCI bucket configured, but 'oci' CLI is not installed; kept local backup only." >&2
  fi
fi

if [[ -n "${S3_BACKUP_URI}" ]]; then
  if command -v aws >/dev/null 2>&1; then
    DEST="${S3_BACKUP_URI%/}/$(basename "${FINAL_FILE}")"
    echo "[backup] Uploading to S3-compatible destination: ${DEST}"
    aws s3 cp "${FINAL_FILE}" "${DEST}" --only-show-errors
    aws s3 cp "${FINAL_FILE}.sha256" "${DEST}.sha256" --only-show-errors
    UPLOADED=true
  else
    echo "[backup] WARN: S3_BACKUP_URI configured, but 'aws' CLI is not installed; kept local backup only." >&2
  fi
fi

if [[ "${UPLOADED}" == "false" ]]; then
  echo "[backup] INFO: No offsite bucket uploaded (set OCI_BACKUP_NAMESPACE+OCI_BACKUP_BUCKET or S3_BACKUP_URI)."
fi

find "${BACKUP_DIR}" -type f \( -name "${DB_NAME}_*.sql.gz" -o -name "${DB_NAME}_*.sql.gz.gpg" -o -name "${DB_NAME}_*.sha256" \) -mtime +"${RETENTION_DAYS}" -delete
echo "[backup] Local retention pruned (>${RETENTION_DAYS} days). Done."
