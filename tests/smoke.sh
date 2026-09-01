#!/usr/bin/env bash
set -euo pipefail

smoke_id="$(date +%s)-$RANDOM"
smoke_network="qr-report-smoke-${smoke_id}"
smoke_db="qr-report-smoke-db-${smoke_id}"
smoke_minio="qr-report-smoke-minio-${smoke_id}"
smoke_app="qr-report-smoke-app-${smoke_id}"
smoke_token="smoke-${smoke_id}"
smoke_image="${SMOKE_IMAGE:-qr-report:mvp}"

cleanup() {
  docker rm -f "$smoke_app" "$smoke_db" "$smoke_minio" >/dev/null 2>&1 || true
  docker network rm "$smoke_network" >/dev/null 2>&1 || true
}
trap cleanup EXIT

if ! docker image inspect "$smoke_image" >/dev/null 2>&1; then
  docker build --tag "$smoke_image" .
fi
docker network create "$smoke_network" >/dev/null
docker run --detach --name "$smoke_db" --network "$smoke_network" --network-alias postgres \
  -e POSTGRES_DB=qr_report_smoke -e POSTGRES_USER=qr_report_smoke \
  -e POSTGRES_HOST_AUTH_METHOD=trust postgres:16-alpine >/dev/null
docker run --detach --name "$smoke_minio" --network "$smoke_network" --network-alias minio \
  -e MINIO_ROOT_USER=smokeadmin -e MINIO_ROOT_PASSWORD=smoke-password-123 \
  minio/minio server /data --address :9000 >/dev/null

for attempt in $(seq 1 60); do
  if docker exec "$smoke_db" pg_isready -U qr_report_smoke -d qr_report_smoke >/dev/null 2>&1; then break; fi
  sleep 1
done
docker exec "$smoke_db" pg_isready -U qr_report_smoke -d qr_report_smoke >/dev/null
for attempt in $(seq 1 60); do
  if docker run --rm --network "container:${smoke_minio}" --entrypoint /bin/sh minio/mc -c \
    "mc alias set smoke http://127.0.0.1:9000 smokeadmin smoke-password-123 >/dev/null && mc ready smoke >/dev/null"; then
    break
  fi
  sleep 1
done
docker run --rm --network "container:${smoke_minio}" --entrypoint /bin/sh minio/mc -c \
  "mc alias set smoke http://127.0.0.1:9000 smokeadmin smoke-password-123 >/dev/null && mc ready smoke >/dev/null && mc mb --ignore-existing smoke/qr-report-smoke >/dev/null"

docker run --detach --name "$smoke_app" --network "$smoke_network" -p 127.0.0.1::8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/qr_report_smoke \
  -e SPRING_DATASOURCE_USERNAME=qr_report_smoke -e SPRING_DATASOURCE_PASSWORD= \
  -e S3_ENDPOINT=http://minio:9000 -e S3_PUBLIC_URL=http://minio:9000 \
  -e S3_BUCKET=qr-report-smoke -e S3_ACCESS_KEY_ID=smokeadmin -e S3_SECRET_ACCESS_KEY=smoke-password-123 \
  -e S3_REGION=us-east-1 -e S3_FORCE_PATH_STYLE=true -e PUBLIC_BASE_URL=http://localhost \
  "$smoke_image" >/dev/null
smoke_port="$(docker port "$smoke_app" 8080/tcp | sed 's/.*://')"
smoke_url="http://127.0.0.1:${smoke_port}"
for attempt in $(seq 1 90); do
  if curl --fail --silent "${smoke_url}/actuator/health" >/dev/null; then break; fi
  if [[ "$(docker inspect -f '{{.State.Running}}' "$smoke_app")" != true ]]; then
    docker logs "$smoke_app" >&2
    exit 1
  fi
  sleep 1
done
curl --fail --silent "${smoke_url}/actuator/health" >/dev/null
docker exec "$smoke_app" bash -c "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /actuator/health HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && grep -q UP <&3"

docker exec -i "$smoke_db" psql -U qr_report_smoke -d qr_report_smoke -v token="$smoke_token" <<'SQL'
INSERT INTO organizations (id, name) VALUES ('00000000-0000-0000-0000-000000000001', 'Smoke organization');
INSERT INTO users (id, email, password_hash, display_name, role, status) VALUES
  ('00000000-0000-0000-0000-000000000002', 'smoke-admin@example.test', crypt('unused', gen_salt('bf')), 'Smoke admin', 'ADMIN', 'ACTIVE');
INSERT INTO reports (id, organization_id, report_number, product_name, test_name, status, public_pdf_enabled) VALUES
  ('00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001', 'SMOKE-001', 'Smoke product', 'Smoke test', 'ACTIVE', FALSE);
INSERT INTO qr_codes (id, report_id, public_token, status, issued_by) VALUES
  ('00000000-0000-0000-0000-000000000004', '00000000-0000-0000-0000-000000000003', :'token', 'ACTIVE', '00000000-0000-0000-0000-000000000002');
SQL

curl --fail --silent "${smoke_url}/login" | grep -Fq '임상보고서 플랫폼 로그인'
curl --fail --silent "${smoke_url}/q/${smoke_token}" | grep -Fq 'Smoke product'
echo "smoke: PASS (${smoke_url})"
