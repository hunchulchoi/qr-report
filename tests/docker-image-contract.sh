#!/usr/bin/env bash
set -euo pipefail

image="${1:-qr-report:mvp}"

docker run --rm --entrypoint bash "$image" -c '
  test "$(id -un)" = app
  test -w /app/data
'

echo "docker image contract: PASS"
