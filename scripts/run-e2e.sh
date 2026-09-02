#!/usr/bin/env bash
set -euo pipefail

task8_run_id="$(date +%s)-$RANDOM"
task8_db_name="qr-report-e2e-db-${task8_run_id}"
task8_minio_name="qr-report-e2e-minio-${task8_run_id}"
task8_app_log="${TMPDIR:-/tmp}/qr-report-e2e-${task8_run_id}.log"
task8_admin_email="e2e-admin-${task8_run_id}@example.test"
task8_admin_password="$(openssl rand -hex 24)"
task8_created_client_password="$(openssl rand -hex 24)"
task8_client_a_email="e2e-client-a-${task8_run_id}@example.test"
task8_client_a_password="$(openssl rand -hex 24)"
task8_client_b_email="e2e-client-b-${task8_run_id}@example.test"
task8_client_b_password="$(openssl rand -hex 24)"
task8_admin_id="$(uuidgen)"
task8_client_a_id="$(uuidgen)"
task8_client_b_id="$(uuidgen)"
task8_organization_a_id="$(uuidgen)"
task8_organization_b_id="$(uuidgen)"
task8_report_a_id="$(uuidgen)"
task8_report_b_id="$(uuidgen)"
task8_inactive_report_id="$(uuidgen)"
task8_public_token="$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=')"
task8_inactive_token="$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=')"
task8_s3_user="e2e$(openssl rand -hex 8)"
task8_s3_password="$(openssl rand -hex 24)"
task8_app_pid=""

cleanup() {
  if [[ -n "$task8_app_pid" ]]; then
    kill "$task8_app_pid" 2>/dev/null || true
    wait "$task8_app_pid" 2>/dev/null || true
  fi
  docker rm -f "$task8_db_name" "$task8_minio_name" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker run --rm --detach --name "$task8_db_name" \
  -e POSTGRES_DB=qr_report_e2e \
  -e POSTGRES_USER=qr_report_e2e \
  -e POSTGRES_HOST_AUTH_METHOD=trust \
  -p 127.0.0.1::5432 postgres:16-alpine >/dev/null
docker run --rm --detach --name "$task8_minio_name" \
  -e MINIO_ROOT_USER="$task8_s3_user" \
  -e MINIO_ROOT_PASSWORD="$task8_s3_password" \
  -p 127.0.0.1::9000 minio/minio server /data --address :9000 >/dev/null

for task8_attempt in $(seq 1 60); do
  if docker exec "$task8_db_name" pg_isready -U qr_report_e2e -d qr_report_e2e >/dev/null 2>&1; then
    break
  fi
  sleep 1
done
task8_db_port="$(docker port "$task8_db_name" 5432/tcp | sed 's/.*://')"
task8_minio_port="$(docker port "$task8_minio_name" 9000/tcp | sed 's/.*://')"
task8_minio_endpoint="http://127.0.0.1:${task8_minio_port}"
for task8_attempt in $(seq 1 60); do
  if curl --silent --fail "${task8_minio_endpoint}/minio/health/live" >/dev/null; then
    break
  fi
  sleep 1
done
curl --silent --fail "${task8_minio_endpoint}/minio/health/live" >/dev/null
docker run --rm --network "container:${task8_minio_name}" --entrypoint /bin/sh minio/mc -c \
  "mc alias set fixture http://127.0.0.1:9000 '${task8_s3_user}' '${task8_s3_password}' >/dev/null && mc mb --ignore-existing fixture/qr-report-e2e >/dev/null"

export JAVA_HOME=/tmp/qr-report-jdk21
export PATH="$JAVA_HOME/bin:$PATH"
export GRADLE_USER_HOME=/tmp/qr-report-gradle-home
task8_app_port=$((20000 + RANDOM % 20000))
export SPRING_DATASOURCE_URL="jdbc:postgresql://127.0.0.1:${task8_db_port}/qr_report_e2e"
export SPRING_DATASOURCE_USERNAME=qr_report_e2e
export SPRING_DATASOURCE_PASSWORD=
export S3_ENDPOINT="$task8_minio_endpoint"
export S3_PUBLIC_URL="$task8_minio_endpoint"
export S3_BUCKET=qr-report-e2e
export S3_ACCESS_KEY_ID="$task8_s3_user"
export S3_SECRET_ACCESS_KEY="$task8_s3_password"
export S3_REGION=us-east-1
export S3_FORCE_PATH_STYLE=true
export PUBLIC_BASE_URL="http://127.0.0.1:${task8_app_port}"
export E2E_BASE_URL="$PUBLIC_BASE_URL"
export E2E_ADMIN_EMAIL="$task8_admin_email"
export E2E_ADMIN_PASSWORD="$task8_admin_password"
export E2E_CREATED_CLIENT_PASSWORD="$task8_created_client_password"
export E2E_CLIENT_A_EMAIL="$task8_client_a_email"
export E2E_CLIENT_A_PASSWORD="$task8_client_a_password"
export E2E_CLIENT_A_REPORT_ID="$task8_report_a_id"
export E2E_CLIENT_A_REPORT_NUMBER="E2E-A-${task8_run_id}"
export E2E_CLIENT_B_EMAIL="$task8_client_b_email"
export E2E_CLIENT_B_PASSWORD="$task8_client_b_password"
export E2E_CLIENT_B_REPORT_ID="$task8_report_b_id"
export E2E_CLIENT_B_REPORT_NUMBER="E2E-B-${task8_run_id}"
export E2E_PUBLIC_TOKEN="$task8_public_token"
export E2E_INACTIVE_PUBLIC_TOKEN="$task8_inactive_token"
export E2E_PUBLIC_REPORT_NUMBER="$E2E_CLIENT_A_REPORT_NUMBER"
export E2E_PUBLIC_PDF_ENABLED=true

./gradlew --no-daemon bootRun --args="--server.port=${task8_app_port}" >"$task8_app_log" 2>&1 &
task8_app_pid=$!
for task8_attempt in $(seq 1 90); do
  if curl --silent --fail "${E2E_BASE_URL}/actuator/health" >/dev/null; then
    break
  fi
  if ! kill -0 "$task8_app_pid" 2>/dev/null; then
    tail -120 "$task8_app_log"
    exit 1
  fi
  sleep 1
done
curl --silent --fail "${E2E_BASE_URL}/actuator/health" >/dev/null

docker exec -i "$task8_db_name" psql -U qr_report_e2e -d qr_report_e2e \
  -v admin_id="$task8_admin_id" \
  -v admin_email="$task8_admin_email" \
  -v admin_password="$task8_admin_password" \
  -v organization_a_id="$task8_organization_a_id" \
  -v organization_b_id="$task8_organization_b_id" \
  -v client_a_id="$task8_client_a_id" \
  -v client_b_id="$task8_client_b_id" \
  -v client_a_email="$task8_client_a_email" \
  -v client_a_password="$task8_client_a_password" \
  -v client_b_email="$task8_client_b_email" \
  -v client_b_password="$task8_client_b_password" \
  -v report_a_id="$task8_report_a_id" \
  -v report_b_id="$task8_report_b_id" \
  -v inactive_report_id="$task8_inactive_report_id" \
  -v report_a_number="$E2E_CLIENT_A_REPORT_NUMBER" \
  -v report_b_number="$E2E_CLIENT_B_REPORT_NUMBER" \
  -v public_token="$task8_public_token" \
  -v inactive_token="$task8_inactive_token" <<'SQL'
INSERT INTO organizations (id, name) VALUES
  (:'organization_a_id'::uuid, 'E2E Client A'),
  (:'organization_b_id'::uuid, 'E2E Client B');
INSERT INTO users (id, email, password_hash, display_name, role, status) VALUES
  (:'admin_id'::uuid, :'admin_email', crypt(:'admin_password', gen_salt('bf')), 'E2E administrator', 'ADMIN', 'ACTIVE');
INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status) VALUES
  (:'client_a_id'::uuid, :'organization_a_id'::uuid, :'client_a_email', crypt(:'client_a_password', gen_salt('bf')), 'E2E Client A', 'CLIENT', 'ACTIVE'),
  (:'client_b_id'::uuid, :'organization_b_id'::uuid, :'client_b_email', crypt(:'client_b_password', gen_salt('bf')), 'E2E Client B', 'CLIENT', 'ACTIVE');
INSERT INTO reports (id, organization_id, report_number, product_name, test_name, test_date, result_summary, status, public_pdf_enabled) VALUES
  (:'report_a_id'::uuid, :'organization_a_id'::uuid, :'report_a_number', 'E2E public product', 'E2E safety test', '2026-08-28', 'E2E public summary', 'ACTIVE', TRUE),
  (:'report_b_id'::uuid, :'organization_b_id'::uuid, :'report_b_number', 'E2E client B product', 'E2E safety test', '2026-08-28', 'E2E client B summary', 'ACTIVE', FALSE),
  (:'inactive_report_id'::uuid, :'organization_a_id'::uuid, 'E2E-INACTIVE', 'E2E inactive product', 'E2E safety test', '2026-08-28', 'E2E inactive summary', 'INACTIVE', FALSE);
INSERT INTO report_files (id, report_id, object_key, original_filename, content_type, size_bytes, version, status)
VALUES (gen_random_uuid(), :'report_a_id'::uuid, 'reports/' || :'report_a_id' || '/fixture.pdf', 'fixture.pdf', 'application/pdf', 12, 1, 'ACTIVE');
INSERT INTO qr_codes (id, report_id, public_token, status, issued_by) VALUES
  (gen_random_uuid(), :'report_a_id'::uuid, :'public_token', 'ACTIVE', :'client_a_id'::uuid),
  (gen_random_uuid(), :'inactive_report_id'::uuid, :'inactive_token', 'INACTIVE', :'client_a_id'::uuid);
SQL

npx playwright install chromium >/dev/null
npm run test:e2e
