# 운영·배포·인수인계 매뉴얼

## 소유권과 접근 권한

발주사가 Git 저장소, Docker 호스트/레지스트리, 도메인·DNS, Traefik, PostgreSQL, S3/MinIO, 백업 저장소의 조직 소유자여야 한다. 운영 담당자 두 명 이상을 각 서비스의 소유자 또는 복구 관리자로 지정하고, 개발 협력사는 기간이 있는 최소 권한 계정만 받는다. 퇴사·계약 종료 시 그 계정을 같은 날 비활성화하고 API 키·SSH 키·레지스트리 토큰을 회전한다.

비밀값은 `.env`, 배포 플랫폼의 secret store, `~/.pgpass` 또는 클라우드 IAM 역할에만 둔다. `.env`는 저장소에 커밋하지 않으며, 티켓·채팅·로그에 붙여 넣지 않는다. `.env.example`은 이름과 안전한 예시만 제공한다.

## 환경 변수 계약

| 변수 | 용도 | 운영 규칙 |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | PostgreSQL 연결 | 전용 애플리케이션 계정, TLS/사설망 사용 |
| `DB_NAME` | Compose 개발 PostgreSQL DB 이름 | app와 postgres 모두 기본값 `qr_report` 사용 |
| `S3_ENDPOINT`, `S3_PUBLIC_URL`, `S3_BUCKET` | 객체 저장소 내부 연결·브라우저용 서명 URL·버킷 | `S3_PUBLIC_URL`은 사용자가 접근 가능한 HTTPS 주소 |
| `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, `S3_REGION`, `S3_FORCE_PATH_STYLE` | S3 인증·호환성 | 버킷 단위 최소 권한 키 또는 IAM 역할 |
| `PUBLIC_BASE_URL` | QR 공개 URL의 정규 원본 | 실제 HTTPS 도메인, 끝 `/` 없음 |
| `APP_DOMAIN` | Traefik router의 Host 규칙 | `PUBLIC_BASE_URL`의 호스트와 일치, 배포 시 필수 |
| `SESSION_COOKIE_NAME`, `SESSION_TIMEOUT` | 세션 쿠키 이름·만료 | prod에서는 Secure/HttpOnly/SameSite=Lax 강제 |
| `APP_IMAGE` | 검증된 immutable 이미지 태그/다이제스트 | `latest` 금지, 릴리스 다이제스트 기록 |

`prod` 프로필은 forwarded header 처리, 보안 쿠키, graceful shutdown, Flyway 검증, `/actuator/health`를 켠다. 헬스 엔드포인트에는 상세 정보를 노출하지 않는다.

## 첫 관리자 생성과 계정 회전

첫 ADMIN은 승인된 운영자가 비밀 터미널에서 아래 절차로 만든다. 평문 비밀번호를 SQL·명령행 인자·로그·문서에 넣지 않는다. 사전 조건은 `htpasswd`(Apache `apache2-utils`)와 PostgreSQL 접근이며, `set +x` 상태를 확인한다.

```bash
read -r -p 'Admin email: ' admin_email
read -r -p 'Admin display name: ' admin_name
read -r -s -p 'Temporary password: ' admin_password; printf '\n'
admin_hash="$(printf '%s\n' "$admin_password" | htpasswd -inBC 12 '' | cut -d: -f2)"
unset admin_password
PGHOST=db.example.internal PGPORT=5432 PGUSER=qr_admin PGPASSFILE=/secure/pgpass \
  psql --set=ON_ERROR_STOP=1 --dbname=qr_report \
  -v admin_email="$admin_email" -v admin_name="$admin_name" -v admin_hash="$admin_hash" <<'SQL'
INSERT INTO users (id, email, password_hash, display_name, role, status)
VALUES (gen_random_uuid(), :'admin_email', :'admin_hash', :'admin_name', 'ADMIN', 'ACTIVE')
ON CONFLICT (email) DO NOTHING;
SELECT email, role, status FROM users WHERE email = :'admin_email';
SQL
unset admin_hash
```

첫 로그인 성공 직후 운영자는 새 비밀번호를 같은 방식으로 BCrypt hash로 만들고 다음 명령으로 즉시 회전한다. 이 SQL에도 평문 비밀번호는 전달되지 않는다.

```bash
read -r -s -p 'Replacement password: ' replacement_password; printf '\n'
replacement_hash="$(printf '%s\n' "$replacement_password" | htpasswd -inBC 12 '' | cut -d: -f2)"
unset replacement_password
PGHOST=db.example.internal PGPORT=5432 PGUSER=qr_admin PGPASSFILE=/secure/pgpass \
  psql --set=ON_ERROR_STOP=1 --dbname=qr_report \
  -v admin_email="$admin_email" -v replacement_hash="$replacement_hash" <<'SQL'
UPDATE users SET password_hash = :'replacement_hash', updated_at = CURRENT_TIMESTAMP
WHERE email = :'admin_email' AND role = 'ADMIN' AND status = 'ACTIVE';
SQL
unset replacement_hash
```

생성·회전의 성공 여부, 담당자, 시각만 감사 티켓에 남긴다. 관리자 계정은 개인 계정으로 발급하고 공유 계정을 만들지 않는다. 분기마다 활성 ADMIN 목록을 검토하며, 인수인계·의심 로그인·권한 변경 후 즉시 비밀번호와 관련 비밀을 회전한다. 고객사 사용자는 조직을 비활성화하거나 사용자 상태를 `DISABLED`로 바꿔 차단한다. 삭제 전에 보존 정책과 계약상 보관 의무를 확인한다.

## 배포와 롤백

1. CI 또는 신뢰할 수 있는 빌드 호스트에서 테스트를 통과시킨 이미지에 불변 태그와 digest를 기록한다.
2. staging에서 `docker compose config`, 이미지 헬스, 로그인 및 공개 QR smoke를 확인한다.
3. 운영 `.env`를 열람만 해 `APP_DOMAIN`, `PUBLIC_BASE_URL`, 변수 누락을 점검한다. 비밀값은 출력하지 않는다.
4. 검증·서명된 registry digest를 `APP_IMAGE`에 지정하고 먼저 pull한 뒤 build를 금지한 상태로 앱만 갱신한다.

   ```bash
   export APP_IMAGE=registry.example/qr-report@sha256:replace-with-approved-digest
   docker compose pull app
   docker compose up -d --no-build --no-deps app
   ```
5. `docker compose ps`, `docker inspect --format '{{.State.Health.Status}}' <app-container>`, Traefik 로그, 외부 HTTPS `/login`을 확인한다.
6. 문제가 있으면 이전에 기록한 `APP_IMAGE` digest로 같은 명령을 실행하고, 헬스와 로그인까지 다시 확인한다. DB를 되돌리기 전에 새 릴리스가 만든 Flyway migration을 확인한다.

앱 컨테이너에는 45초 `start_period`, `/actuator/health` Docker healthcheck, Traefik 서비스 healthcheck가 있다. 이는 약 30초 부팅 중인 컨테이너로 요청이 가는 502를 줄이기 위한 readiness 신호다. 단일 Compose 서비스의 recreate는 기존 컨테이너를 종료한 다음 새 컨테이너를 만든다. 따라서 Compose만으로 무중단을 보장하지 않으며, 초기 구동 또는 health 전환 중에는 짧은 502/503이 가능하다. 무중단이 계약 조건이면 두 개의 앱 replica와 blue/green 라우팅(또는 오케스트레이터의 readiness-aware rolling update)을 별도로 운영한다. healthcheck가 실패한 상태에서 강제 재시작을 반복하지 말고 로그와 DB 연결부터 조사한다.

Traefik의 `traefik_default`, PostgreSQL의 `postgres_default`, MinIO의 `minio_default` 외부 네트워크는 기존 이름을 유지한다. 배포 전 `docker network inspect traefik_default postgres_default minio_default`로 존재와 권한을 확인하되 생성·삭제하지 않는다. `docker compose down -v`를 운영에서 실행하지 않는다.

### devfor.link 운영 배포 (Portainer Git 스택)

- 스택: Portainer `qr-report` (id 33, endpoint local), Git `https://forgejo.dgst.me/choihunchul/qr-report`, ref `refs/heads/main`, compose path `compose.yaml`. AutoUpdate webhook + `ForceUpdate`, `ForcePullImage` 활성.
- CD: `git tag vX.Y.Z && git push origin vX.Y.Z` → Forgejo repo webhook(events=push, branch_filter=`refs/tags/*`) → Portainer 스택 webhook → git pull + build + 재배포. 스택은 항상 main HEAD를 배포하며 태그는 트리거일 뿐이다.
- 스택 Env는 Portainer가 주입한다(`SPRING_DATASOURCE_*`, `S3_*`, `PUBLIC_BASE_URL`, `APP_DOMAIN` 등). `compose.yaml`은 `env_file` 대신 `environment:` 보간을 사용하므로 `.env` 파일이 없는 git checkout에서도 동작하고, 로컬에서는 compose가 `.env`를 자동 읽는다.
- `app` 서비스는 `pull_policy: build` — ForcePullImage의 `compose pull`이 로컬 빌드 이미지(`qr-report:mvp`)를 레지스트리에서 찾다 실패하는 것을 막는다.
- 엣지: `qr-report.devfor.link`는 Cloudflare Tunnel(cloudflared 컨테이너, `~/.cloudflared/config.yml` ingress + `cloudflared tunnel route dns`)로 들어와 Traefik websecure(443)로 전달된다. Traefik 라우터에 `crowdsec-bouncer@file,global-ratelimit@file,sablier-qr-report@file` 미들웨어가 붙는다.
- Sablier: 그룹 `qr-report`, 무활동 시 컨테이너 정지, 요청 시 wakeup 페이지(`wakeup-ko` 테마) 후 자동 기동. `restart: "no"`는 의도된 값이다(Sablier가 라이프사이클 관리).
- 수동 재배포: 스택 webhook POST(204 응답) 또는 Portainer UI → Stacks → qr-report → Pull and redeploy. 배포가 다른 스택 빌드와 직렬화되어 webhook이 409를 반환하면 잠시 후 재시도한다.

## Flyway와 데이터베이스 변경

운영 스키마는 Flyway만 변경한다. 이미 운영에 적용한 migration 파일은 수정·삭제·재번호하지 않고, 교정은 새 버전 migration으로 낸다. 배포 전 staging에서 `validate`와 migration을 검증하고, 배포 전후 `flyway_schema_history`와 애플리케이션 로그를 확인한다. 깨진 migration은 무분별한 `repair` 대신 백업·영향 범위를 확인하고 승인된 복구 절차로 처리한다. 롤백 이미지가 더 오래된 스키마와 호환되는지 먼저 검토한다.

## 백업·복구와 분기별 복구 훈련

매일 PostgreSQL 논리 백업과 객체 저장소 백업을 수행하고, 백업 폴더는 별도 계정·별도 리전에 보관한다. PostgreSQL은 보존 기간·암호화·접근 로그가 있는 관리형 백업 또는 `scripts/backup.sh`로, 객체는 S3 버킷 버전 관리와 보존 정책을 켠다. 버전 관리는 삭제·덮어쓰기 복구를 보조하지만 별도 백업을 대체하지 않는다.

예시(운영 자격 증명은 `PG*`/`PGPASSFILE` 및 기존 `mc` alias에서만 제공):

```bash
PGHOST=db.example.internal PGPORT=5432 PGUSER=qr_backup PGPASSFILE=/secure/pgpass \
  scripts/backup.sh --database qr_report --s3-alias production --s3-bucket qr-report-files \
  --output-dir /secure/backups/qr-report-2026-09-01
```

백업 호스트에는 대상 endpoint와 최소 권한 bucket credential을 가진 `mc` alias(예: `production`)를 운영자가 미리 구성한다. alias의 credential은 `mc` 설정 또는 secret store에만 두고 명령행·티켓·CI 출력에 넣지 않는다. `mc alias ls`와 `mc admin info production`으로 endpoint/접근을 확인하고, alias는 해당 bucket의 list/get/put 권한만 가진다.

백업에는 custom-format DB dump, 객체 버킷/객체 JSON 메타데이터, 현재 객체 파일, 그리고 `manifest.env`와 각 객체 파일까지 포함하는 SHA-256 manifest가 포함되며 비밀은 포함하지 않는다. 현재 객체의 사본은 복원할 수 있지만, 과거 객체 version 전체를 export하는 도구는 아니다. S3 version history 보존은 provider snapshot/replication 정책으로 담당한다.

분기별 복구 훈련은 반드시 새 DB와 빈 드릴 버킷에서 한다. 운영 DB·버킷을 대상으로 `restore.sh`를 실행하지 않는다.

```bash
PGHOST=dr-db.example.internal PGPORT=5432 PGUSER=qr_restore PGPASSFILE=/secure/pgpass \
  scripts/restore.sh --backup-dir /secure/backups/qr-report-2026-09-01 \
  --database qr_report_restore_202609 --s3-alias drill --s3-bucket qr-report-restore-202609 \
  --confirm-restore
```

restore는 source와 같은 DB명, libpq URI 형태의 DB명, 비어 있지 않은 DB·버킷을 거부한다. `--allow-nonempty-target` 우회는 제공하지 않는다. 이렇게 해야 target에만 있던 stale object가 정상 backup에 남는 문제가 없다. DB restore와 S3 copy는 하나의 원자적 transaction이 아니므로 어느 단계든 실패하면 그 drill/target DB·bucket을 폐기하고 새 빈 target에서 처음부터 다시 실행한다. 훈련 후 조직·보고서·파일 수와 SHA-256을 원본 backup manifest와 비교하고, 로그인·QR·PDF 다운로드를 점검한다. 소요 시간(RTO), 허용 가능한 데이터 시점(RPO), 실패·후속 조치는 티켓에 남긴다.

## 모니터링, 로그와 장애 대응

컨테이너 로그는 `docker compose logs --since 1h app`, Traefik access/error 로그는 Traefik 운영 위치, PostgreSQL·S3 감사 로그는 각 관리형 서비스 콘솔에 있다. 로그에는 비밀번호·서명 URL·쿠키를 남기지 않는다. 최소 알림은 app unhealthy, 5xx 증가, DB 연결 실패, 디스크/버킷 용량, 백업 실패, 인증 실패 급증이다.

장애 시 (1) 사용자 영향과 시작 시각 기록, (2) health·Traefik·app·DB·S3 로그를 보존, (3) 최근 이미지·migration·secret·DNS 변경을 확인, (4) 안전한 롤백 또는 우회 적용, (5) 외부 공지와 상태 갱신, (6) 복구 후 smoke와 데이터 정합성 확인, (7) 원인·영향·재발 방지·책임자를 사후 기록한다. 유출 의심이면 해당 키/세션을 즉시 폐기·회전하고 접근 로그를 보존한다.

## 월 비용 점검 입력

월 예상 금액의 기준표는 `docs/cost.md`입니다. 매월 다음 값을 소유자가 기록한다: 앱 호스트 CPU/RAM/디스크와 트래픽, PostgreSQL 인스턴스·스토리지·백업·egress, S3 저장량·요청·egress·version 저장량, 백업 보관량, 도메인/DNS/TLS, 로그·모니터링, 지원 인력 시간. 실제 청구서와 예산 차이, 다음 달 용량 계획, 불필요한 version/백업 정리 승인 여부를 함께 검토한다.

## 알려진 MVP 제한

- 단일 Compose app 갱신은 완전한 무중단 배포가 아니다.
- 세션은 단일 인스턴스의 메모리 기반이다. 다중 replica에는 공유 세션 저장소와 배포 설계가 필요하다.
- 객체 백업 스크립트는 현재 객체와 메타데이터를 복사하며 version history의 완전한 export는 아니다.
- 복구의 DB와 객체 복사는 원자적이지 않으므로 실패한 target은 재사용하지 않는다.
- CI/운영 관측·경보·장기 로그 보관은 호스팅 환경에서 별도 구성해야 한다.
- QR 공개 페이지와 PDF 공개 여부는 운영자가 상태를 검토해야 하며, 법정 보존·개인정보 정책은 제품 밖의 승인 절차가 필요하다.
