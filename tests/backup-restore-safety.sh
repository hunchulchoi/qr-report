#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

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

echo "backup/restore safety: PASS"
