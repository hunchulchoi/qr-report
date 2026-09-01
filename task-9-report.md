# Task 9 Report — 운영 배포와 인수인계

## Delivered

- Multi-stage non-root image now has an application readiness healthcheck.
- Production profile enables secure session cookies, forwarded headers, graceful shutdown, Flyway validation, and non-detailed health probes.
- Compose preserves the existing external `traefik_default`, `postgres_default`, and `minio_default` networks; it adds app health, graceful stop time, immutable image selection, and Traefik backend health checks.
- Backup/restore scripts require explicit database, S3 alias, and bucket names. They use libpq/`mc` operator credentials only, write no secrets, checksum the backup, reject source-database restores, and reject nonempty targets unless explicitly overridden.
- `tests/smoke.sh` runs PostgreSQL, MinIO, and the app in an isolated Docker network, then checks health, the image readiness command, login, and a seeded public QR.
- Operations, requirements, and screen-flow handover documents cover ownership, first-admin rotation, deployment/rollback, Flyway, backup/restore drills, logs, deactivation, incident handling, cost inputs, and MVP limits.

## Verification evidence

- Red/green safety check: `bash tests/backup-restore-safety.sh` initially failed because `scripts/backup.sh` was absent; after implementation it passed.
- `bash -n scripts/backup.sh scripts/restore.sh tests/backup-restore-safety.sh tests/backup-restore-drill.sh tests/smoke.sh` passed.
- `bash tests/backup-restore-drill.sh` completed a real disposable PostgreSQL custom dump/restore and MinIO object copy into a different database and bucket; both organization and report counts and the sample file were asserted.
- `docker build --tag qr-report:mvp .` passed.
- `bash tests/smoke.sh` passed: `/actuator/health`, image readiness probe, `/login`, and `/q/{token}` all returned expected results in isolated containers.
- `docker compose config --no-interpolate` passed; this form avoids rendering `.env` values.
- `git diff --check` and `git diff --cached --check` passed on the final staged Task 9 changes.

## Verification limitations

- `shellcheck` is not installed in this environment, so Bash syntax checks were used instead.
- The full `./gradlew --no-daemon clean test` command could compile but was terminated by the execution harness before test completion (the sandboxed invocation also cannot choose a wildcard IP). It is not recorded as passing.
- `npm test` was not rerun for Task 9 because it is the existing browser suite and the same harness execution limit applies. Run both suites in CI or an unrestricted runner before production release.
- Compose health checks reduce the observed startup routing failure, but one recreated Compose container cannot provide a zero-downtime guarantee. The operations manual documents the required blue/green or multi-replica strategy when that guarantee is needed.
