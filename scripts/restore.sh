#!/usr/bin/env bash
set -euo pipefail
umask 077

usage() {
  cat <<'USAGE'
Usage: scripts/restore.sh --backup-dir DIR --database NAME --s3-alias ALIAS --s3-bucket BUCKET --confirm-restore

Restore is intentionally destructive only after explicit confirmation. Use a
fresh disposable database and empty bucket for drills. A nonempty target is
always rejected so stale objects cannot survive a restore. PostgreSQL
credentials come from libpq variables; mc credentials remain in the operator's
mc config.
USAGE
}

backup_dir=""
database=""
s3_alias=""
s3_bucket=""
confirmed=false
while [[ $# -gt 0 ]]; do
  case "$1" in
    --backup-dir) backup_dir="${2:-}"; shift 2 ;;
    --database) database="${2:-}"; shift 2 ;;
    --s3-alias) s3_alias="${2:-}"; shift 2 ;;
    --s3-bucket) s3_bucket="${2:-}"; shift 2 ;;
    --confirm-restore) confirmed=true; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "unknown option: $1" >&2; usage >&2; exit 2 ;;
  esac
done

[[ "$confirmed" == true ]] || { echo "--confirm-restore is required" >&2; exit 2; }
[[ -n "$backup_dir" ]] || { echo "--backup-dir is required" >&2; exit 2; }
[[ -n "$database" ]] || { echo "--database is required" >&2; exit 2; }
[[ -n "$s3_alias" ]] || { echo "--s3-alias is required" >&2; exit 2; }
[[ -n "$s3_bucket" ]] || { echo "--s3-bucket is required" >&2; exit 2; }
[[ "$database" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "invalid database name" >&2; exit 2; }
[[ "$s3_alias" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "invalid S3 alias" >&2; exit 2; }
[[ "$s3_bucket" =~ ^[A-Za-z0-9][A-Za-z0-9.-]*$ ]] || { echo "invalid S3 bucket" >&2; exit 2; }
[[ -f "$backup_dir/database.dump" && -f "$backup_dir/manifest.env" && -f "$backup_dir/SHA256SUMS" ]] || {
  echo "backup directory is incomplete" >&2; exit 2;
}

source_database="$(sed -n 's/^SOURCE_DATABASE=//p' "$backup_dir/manifest.env")"
[[ -n "$source_database" ]] || { echo "backup manifest has no source database" >&2; exit 2; }
[[ "$source_database" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "backup manifest has an invalid source database" >&2; exit 2; }
[[ "$database" != "$source_database" ]] || { echo "target database must not match the source database" >&2; exit 2; }
command -v psql >/dev/null || { echo "psql is required" >&2; exit 127; }
command -v pg_restore >/dev/null || { echo "pg_restore is required" >&2; exit 127; }
command -v mc >/dev/null || { echo "MinIO client (mc) is required" >&2; exit 127; }
command -v sha256sum >/dev/null || { echo "sha256sum is required" >&2; exit 127; }
(cd "$backup_dir" && sha256sum --check SHA256SUMS)

table_count="$(psql --dbname "$database" --tuples-only --no-align -c "SELECT count(*) FROM pg_tables WHERE schemaname = 'public'")"
object_listing="$(mktemp)"
cleanup() {
  local status=$?
  rm -f "$object_listing"
  exit "$status"
}
trap cleanup EXIT
mc ls --recursive --json "$s3_alias/$s3_bucket" > "$object_listing"
if [[ "$table_count" != 0 || -s "$object_listing" ]]; then
  echo "target database or bucket is not empty; restore requires a fresh empty target" >&2
  exit 2
fi

pg_restore --clean --if-exists --no-owner --no-privileges --dbname "$database" "$backup_dir/database.dump"
mc mirror --quiet --overwrite "$backup_dir/objects" "$s3_alias/$s3_bucket"
echo "restore completed into database '$database' and bucket '$s3_bucket'"
