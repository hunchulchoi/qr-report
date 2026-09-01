# Task 9 Report — 운영 배포와 인수인계

## Delivered

- Multi-stage non-root image now has an application readiness healthcheck.
- Production profile enables secure session cookies, forwarded headers, graceful shutdown, Flyway validation, and non-detailed health probes.
- Compose preserves the existing external `traefik_default`, `postgres_default`, and `minio_default` networks; it adds app health, graceful stop time, immutable image selection, `APP_DOMAIN` Traefik routing, and backend health checks. Development PostgreSQL binds loopback only.
- Backup/restore scripts require explicit database, S3 alias, and bucket names. They use libpq/`mc` operator credentials only, write no secrets, checksum the dump, metadata, manifest, and every copied object, reject URI-shaped and source-matching database names, and require fresh empty DB and bucket targets.
- `tests/smoke.sh` runs PostgreSQL, MinIO, and the app in an isolated Docker network, then checks health, the image readiness command, login, and a seeded public QR.
- Operations, requirements, and screen-flow handover documents cover ownership, safe BCrypt first-admin creation and immediate rotation, immutable-image deployment/rollback, Flyway, external networks and `mc` aliases, backup/restore drills, logs, deactivation, incident handling, cost inputs, partial-restore handling, and MVP limits.

## Verification evidence

- Red/green safety check: `bash tests/backup-restore-safety.sh` initially failed because `scripts/backup.sh` was absent; after implementation it passed.
- `bash -n scripts/backup.sh scripts/restore.sh tests/backup-restore-safety.sh tests/backup-restore-drill.sh tests/smoke.sh` passed.
- `bash tests/backup-restore-drill.sh` completed a real disposable PostgreSQL custom dump/restore and MinIO object copy into a different database and bucket; both organization and report counts and the sample file were asserted.
- Review regression: the drill initially copied a 0-byte object because its temporary `mc` Docker client omitted `-i`, while its cleanup trap masked the assertion failure. After preserving the trap status and forwarding stdin, the drill copied 17 bytes. It now verifies a tampered object backup is rejected by checksum before restore, then restores the intact backup successfully.
- `bash tests/backup-restore-safety.sh` covers missing values, a URI-shaped target DB, source=target, nonempty targets, and checksum tampering.
- `bash tests/compose-contract.sh` renders Compose with `COMPOSE_DISABLE_ENV_FILE=1` and `.env.example`, proving `APP_DOMAIN` routing, aligned `qr_report` DB defaults, and loopback-only dev PostgreSQL without reading `.env` secrets.
- `docker build --tag qr-report:mvp .` passed.
- `bash tests/smoke.sh` passed: `/actuator/health`, image readiness probe, `/login`, and `/q/{token}` all returned expected results in isolated containers.
- `docker compose config --no-interpolate` passed; the contract test additionally uses a safe example env file rather than rendering `.env` values.
- `git diff --check` and `git diff --cached --check` passed on the final staged Task 9 changes.

## Verification limitations

- `shellcheck` is not installed in this environment, so Bash syntax checks were used instead.
- The full `./gradlew --no-daemon clean test` command could compile but was terminated by the execution harness before test completion (the sandboxed invocation also cannot choose a wildcard IP). It is not recorded as passing.
- `npm test` was not rerun for Task 9 because it is the existing browser suite and the same harness execution limit applies. Run both suites in CI or an unrestricted runner before production release.
- Compose health checks reduce the observed startup routing failure, but one recreated Compose container cannot provide a zero-downtime guarantee. The operations manual documents the required blue/green or multi-replica strategy when that guarantee is needed.
