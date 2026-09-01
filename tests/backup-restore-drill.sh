#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
drill_id="$(date +%s)-$RANDOM"
drill_db="qr-report-drill-db-${drill_id}"
drill_minio="qr-report-drill-minio-${drill_id}"
drill_dir="$(mktemp -d /tmp/qr-report-drill.XXXXXX)"
drill_bin="$drill_dir/bin"
drill_source_db="qr_report_source_${drill_id}"
drill_target_db="qr_report_target_${drill_id}"
drill_source_bucket="qr-report-source-${drill_id}"
drill_target_bucket="qr-report-target-${drill_id}"
mkdir -p "$drill_bin"

cleanup() {
  docker rm -f "$drill_db" "$drill_minio" >/dev/null 2>&1 || true
  rm -rf "$drill_dir"
}
trap cleanup EXIT

docker run --detach --name "$drill_db" \
  -e POSTGRES_USER=drill -e POSTGRES_HOST_AUTH_METHOD=trust postgres:16-alpine >/dev/null
docker run --detach --name "$drill_minio" \
  -e MINIO_ROOT_USER=drilladmin -e MINIO_ROOT_PASSWORD=drill-password-123 \
  minio/minio server /data --address :9000 >/dev/null

for attempt in $(seq 1 60); do
  if docker exec "$drill_db" pg_isready -U drill >/dev/null 2>&1; then break; fi
  sleep 1
done
docker exec "$drill_db" pg_isready -U drill >/dev/null

cat > "$drill_bin/pg_dump" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
output=""
args=()
while [[ $# -gt 0 ]]; do
  if [[ "$1" == --file ]]; then output="$2"; shift 2; else args+=("$1"); shift; fi
done
docker exec "$DRILL_DB_CONTAINER" pg_dump -U drill "${args[@]}" > "$output"
SH
cat > "$drill_bin/psql" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
args=()
while [[ $# -gt 0 ]]; do
  if [[ "$1" == --dbname ]]; then args+=("-d" "$2"); shift 2; else args+=("$1"); shift; fi
done
docker exec -i "$DRILL_DB_CONTAINER" psql -U drill "${args[@]}"
SH
cat > "$drill_bin/pg_restore" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
args=()
input=""
while [[ $# -gt 0 ]]; do
  if [[ "$1" == --dbname ]]; then args+=("-d" "$2"); shift 2;
  elif [[ "$1" == /*.dump ]]; then input="$1"; shift;
  else args+=("$1"); shift; fi
done
docker exec -i "$DRILL_DB_CONTAINER" pg_restore -U drill "${args[@]}" < "$input"
SH
cat > "$drill_bin/mc" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
args=()
for arg in "$@"; do
  args+=("${arg//$DRILL_DIR/\/work}")
done
docker run --rm --user "$(id -u):$(id -g)" --network "container:${DRILL_MINIO_CONTAINER}" -v "$DRILL_DIR:/work" \
  -e MC_CONFIG_DIR=/work/.mc -e MC_HOST_drill=http://drilladmin:drill-password-123@127.0.0.1:9000 \
  minio/mc "${args[@]}"
SH
chmod +x "$drill_bin/pg_dump" "$drill_bin/psql" "$drill_bin/pg_restore" "$drill_bin/mc"

docker exec "$drill_db" createdb -U drill "$drill_source_db"
docker exec "$drill_db" createdb -U drill "$drill_target_db"
docker exec -i "$drill_db" psql -U drill -d "$drill_source_db" <<'SQL'
CREATE TABLE organizations (id integer PRIMARY KEY, name text NOT NULL);
CREATE TABLE reports (id integer PRIMARY KEY, organization_id integer NOT NULL REFERENCES organizations(id), report_number text NOT NULL);
INSERT INTO organizations VALUES (1, 'Restore drill organization');
INSERT INTO reports VALUES (1, 1, 'RESTORE-001');
SQL

export DRILL_DB_CONTAINER="$drill_db"
export DRILL_MINIO_CONTAINER="$drill_minio"
export DRILL_DIR="$drill_dir"
export PATH="$drill_bin:$PATH"
mc mb "drill/$drill_source_bucket"
mc mb "drill/$drill_target_bucket"
printf 'restore drill PDF' | mc pipe "drill/$drill_source_bucket/reports/sample.pdf"

cd "$repo_root"
scripts/backup.sh --database "$drill_source_db" --s3-alias drill --s3-bucket "$drill_source_bucket" --output-dir "$drill_dir/backup"
scripts/restore.sh --backup-dir "$drill_dir/backup" --database "$drill_target_db" --s3-alias drill --s3-bucket "$drill_target_bucket" --confirm-restore

[[ "$(psql --dbname "$drill_target_db" --tuples-only --no-align -c 'SELECT count(*) FROM organizations')" == 1 ]]
[[ "$(psql --dbname "$drill_target_db" --tuples-only --no-align -c 'SELECT count(*) FROM reports')" == 1 ]]
[[ "$(mc cat "drill/$drill_target_bucket/reports/sample.pdf")" == 'restore drill PDF' ]]
echo "backup/restore drill: PASS"
