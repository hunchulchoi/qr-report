#!/usr/bin/env bash
set -euo pipefail
umask 077

usage() {
  cat <<'USAGE'
Usage: scripts/backup.sh --database NAME --s3-alias ALIAS --s3-bucket BUCKET [--output-dir DIR]

The PostgreSQL connection is supplied by standard libpq variables (PGHOST,
PGPORT, PGUSER, and PGPASSFILE or another external credential provider). No
credential is written into the backup. ALIAS is an already configured `mc`
alias; its credentials stay in the operator's mc configuration.
USAGE
}

database=""
s3_alias=""
s3_bucket=""
output_dir=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --database) database="${2:-}"; shift 2 ;;
    --s3-alias) s3_alias="${2:-}"; shift 2 ;;
    --s3-bucket) s3_bucket="${2:-}"; shift 2 ;;
    --output-dir) output_dir="${2:-}"; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) echo "unknown option: $1" >&2; usage >&2; exit 2 ;;
  esac
done

[[ -n "$database" ]] || { echo "--database is required" >&2; exit 2; }
[[ -n "$s3_alias" ]] || { echo "--s3-alias is required" >&2; exit 2; }
[[ -n "$s3_bucket" ]] || { echo "--s3-bucket is required" >&2; exit 2; }
[[ "$database" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "invalid database name" >&2; exit 2; }
[[ "$s3_alias" =~ ^[A-Za-z0-9_.-]+$ ]] || { echo "invalid S3 alias" >&2; exit 2; }
[[ "$s3_bucket" =~ ^[A-Za-z0-9][A-Za-z0-9.-]*$ ]] || { echo "invalid S3 bucket" >&2; exit 2; }
command -v pg_dump >/dev/null || { echo "pg_dump is required" >&2; exit 127; }
command -v mc >/dev/null || { echo "MinIO client (mc) is required" >&2; exit 127; }
command -v sha256sum >/dev/null || { echo "sha256sum is required" >&2; exit 127; }

if [[ -z "$output_dir" ]]; then
  output_dir="backups/qr-report-$(date -u +%Y%m%dT%H%M%SZ)"
fi
[[ ! -e "$output_dir" ]] || { echo "backup output already exists: $output_dir" >&2; exit 2; }

mkdir -p "$output_dir/objects"
printf 'SOURCE_DATABASE=%s\nS3_BUCKET=%s\nCREATED_AT_UTC=%s\n' \
  "$database" "$s3_bucket" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > "$output_dir/manifest.env"

pg_dump --format=custom --no-owner --no-privileges --file "$output_dir/database.dump" --dbname "$database"
mc stat --json "$s3_alias/$s3_bucket" > "$output_dir/object-store-bucket.json"
mc ls --recursive --json "$s3_alias/$s3_bucket" > "$output_dir/object-store-objects.jsonl"
mc mirror --quiet "$s3_alias/$s3_bucket" "$output_dir/objects"
(cd "$output_dir" && find . -type f ! -name SHA256SUMS -print | LC_ALL=C sort | xargs sha256sum --binary > SHA256SUMS)

echo "backup created: $output_dir"
