#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
rendered="$(mktemp)"
trap 'rm -f "$rendered"' EXIT

cd "$repo_root"
COMPOSE_DISABLE_ENV_FILE=1 APP_DOMAIN=preview.qr-report.example.test \
  docker compose --env-file .env.example --profile dev config > "$rendered"
grep -Fq 'Host(`preview.qr-report.example.test`)' "$rendered"
grep -Fq 'jdbc:postgresql://postgres:5432/qr_report' "$rendered"
grep -Fq 'host_ip: 127.0.0.1' "$rendered"
grep -Fq 'redirectscheme.scheme: https' "$rendered"
grep -Fq 'entrypoints: websecure' "$rendered"

echo "compose contract: PASS"
