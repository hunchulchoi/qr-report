#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"
fixture_dir="$(mktemp -d /tmp/qr-report-restore-safety.XXXXXX)"
fake_bin="$fixture_dir/bin"
mkdir -p "$fixture_dir/objects/reports" "$fake_bin"

cleanup() {
  local status=$?
  rm -rf "$fixture_dir"
  exit "$status"
}
trap cleanup EXIT

expect_failure() {
  local expected="$1"
  shift
  local output
  if output="$("$@" 2>&1)"; then
    echo "expected command to fail: $*" >&2
    exit 1
  fi
  [[ "$output" == *"$expected"* ]] || {
    echo "expected '$expected' in: $output" >&2
    exit 1
  }
}

# A missing target selection must never default to a production database or bucket.
expect_failure "--database is required" scripts/backup.sh
expect_failure "--confirm-restore is required" scripts/restore.sh --backup-dir /tmp/not-a-backup --database replacement --s3-bucket replacement
expect_failure "--s3-alias is required" scripts/restore.sh --backup-dir /tmp/not-a-backup --database replacement --confirm-restore
expect_failure "invalid database name" scripts/restore.sh --backup-dir /tmp/not-a-backup --database 'postgresql://host/unsafe' --s3-alias target --s3-bucket target --confirm-restore

printf 'SOURCE_DATABASE=source_db\nS3_BUCKET=source-bucket\n' > "$fixture_dir/manifest.env"
printf 'database' > "$fixture_dir/database.dump"
printf 'object' > "$fixture_dir/objects/reports/sample.pdf"
(cd "$fixture_dir" && sha256sum database.dump manifest.env objects/reports/sample.pdf > SHA256SUMS)

expect_failure "target database must not match the source database" scripts/restore.sh \
  --backup-dir "$fixture_dir" --database source_db --s3-alias target --s3-bucket target --confirm-restore

cat > "$fake_bin/psql" <<'SH'
#!/usr/bin/env bash
printf '1\n'
SH
cat > "$fake_bin/mc" <<'SH'
#!/usr/bin/env bash
if [[ "$1" == ls ]]; then printf '{"key":"existing"}\n'; fi
SH
cat > "$fake_bin/pg_restore" <<'SH'
#!/usr/bin/env bash
echo 'pg_restore must not run for a rejected backup' >&2
exit 99
SH
chmod +x "$fake_bin/psql" "$fake_bin/mc" "$fake_bin/pg_restore"

expect_failure "target database or bucket is not empty" env PATH="$fake_bin:$PATH" scripts/restore.sh \
  --backup-dir "$fixture_dir" --database target_db --s3-alias target --s3-bucket target --confirm-restore

printf 'tampered' >> "$fixture_dir/objects/reports/sample.pdf"
expect_failure "FAILED" env PATH="$fake_bin:$PATH" scripts/restore.sh \
  --backup-dir "$fixture_dir" --database target_db --s3-alias target --s3-bucket target --confirm-restore

echo "backup/restore safety: PASS"
