# QR 임상시험 보고서 플랫폼

관리자와 고객사가 임상시험 보고서를 관리하고, 보고서마다 고정 QR로 소비자가 공개 검증 페이지를 여는 Spring Boot MVP입니다.

## 요구 사항

- Java 21, Docker Engine/Compose
- PostgreSQL 16+, S3 호환 객체 저장소(MinIO 등)
- 운영은 HTTPS 도메인, Traefik 외부 네트워크

## 로컬 실행

1. `.env.example`을 `.env`로 복사하고 DB·S3 값을 채웁니다. `.env`는 커밋하지 않습니다.
2. 개발용 PostgreSQL:

```bash
docker compose --env-file .env --profile dev up -d postgres
```

3. 앱:

```bash
./gradlew bootRun
```

기본 로그인 화면은 `http://localhost:8080/login`입니다. 첫 ADMIN 계정은 `docs/operations.md`의 생성 절차를 따릅니다.

## 테스트

```bash
./gradlew test
```

호스트 Java가 21이 아니면 Temurin 21 컨테이너에서 실행합니다. 브라우저 회귀는 `npx playwright test tests/tour.spec.ts --config playwright.tour.config.ts`, 핵심 흐름은 `npm test`(격리 DB·MinIO 하니스).

## 배포

검증된 이미지로 Compose 앱만 갱신합니다. 상세는 `docs/operations.md`.

```bash
export APP_IMAGE=registry.example/qr-report@sha256:replace-with-approved-digest
docker compose pull app
docker compose up -d --no-build --no-deps app
```

배포 후 `/actuator/health`가 `UP`, `/login`이 200인지 확인합니다. `tests/smoke.sh`가 이 경로를 검사합니다.

## 문서

- 요구사항: `docs/requirements.md`
- 화면 흐름: `docs/screens.md`
- 운영·백업·복구: `docs/operations.md`
- 월 예상비용: `docs/cost.md`
- MVP 설계: `docs/superpowers/specs/2026-08-28-qr-report-mvp-design.md`

정적 `*.html` 파일은 화면 데모입니다. 실서비스는 `src/main/resources/templates` Thymeleaf 앱입니다.
