# QR Report MVP Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 관리자가 임상시험 보고서를 등록하고 고객사가 자기 자료와 QR을 관리하며 소비자가 공개 QR 페이지를 조회하는 실사용 MVP를 구축한다.

**Architecture:** Java 21 Spring Boot 모놀리스가 Thymeleaf/HTMX 화면, 서버 세션 인증, 도메인 서비스, PostgreSQL 접근을 담당한다. PDF는 비공개 S3 호환 저장소에 두고 권한 확인 후 단기 URL로 제공한다. 기능별 패키지가 웹, 애플리케이션, 도메인, 저장소 경계를 가진다.

**Tech Stack:** Java 21, Spring Boot 3, Gradle, Thymeleaf, HTMX, Tailwind CSS, Spring Security, Spring Data JPA, Flyway, PostgreSQL, AWS SDK S3, ZXing, JUnit 5, Testcontainers, Playwright, Docker Compose

**Spec:** `docs/superpowers/specs/2026-08-28-qr-report-mvp-design.md`

## Global Constraints

- 결제, 구독, 데이터 이관 대행, 전자서명, 다국어, QR 통계는 제외한다.
- `ADMIN`, `CLIENT`, `PUBLIC` 권한을 서버에서 검사한다.
- 고객사 사용자의 모든 조회는 세션의 `organizationId`로 제한한다.
- PDF 객체는 공개 버킷에 저장하지 않는다.
- 보고서 번호는 전역 유일값이며 공개 URL에는 랜덤 토큰을 쓴다.
- 삭제는 기본적으로 소프트 삭제하며 주요 작업을 감사 로그에 남긴다.
- 운영 계정과 Git 저장소는 발주사 소유를 전제로 문서화한다.
- 기존 `.env`의 PostgreSQL·MinIO 접속값을 로컬 실행에 사용하되 `.env` 자체는 절대 커밋하지 않는다.

## File Map

- `build.gradle`, `settings.gradle`, `gradlew*`: 빌드와 의존성
- `src/main/java/.../config`: Security, S3, MVC 설정
- `src/main/java/.../auth`: 로그인 사용자와 접근 정책
- `src/main/java/.../organization`: 고객사·사용자 관리
- `src/main/java/.../report`: 보고서·파일·검색
- `src/main/java/.../qr`: QR 발급·다운로드·공개 조회
- `src/main/java/.../audit`: 감사 로그 기록·조회
- `src/main/resources/templates`: 역할별 서버 렌더링 화면
- `src/main/resources/static`: CSS, HTMX, 최소 JavaScript
- `src/main/resources/db/migration`: Flyway 스키마
- `src/test/java`: 단위·통합 테스트
- `e2e`: Playwright 핵심 사용자 흐름
- `compose.yaml`, `Dockerfile`: 로컬·운영 컨테이너
- `docs/operations.md`: 배포·백업·복구·장애 대응

---

### Task 1: 실행 가능한 Spring Boot 기반과 DB 스키마

**Files:**
- Create: `settings.gradle`, `build.gradle`, `src/main/java/me/dgst/qrreport/QrReportApplication.java`
- Create: `src/main/resources/application.yml`, `src/main/resources/application-test.yml`
- Create: `src/main/resources/db/migration/V1__initial_schema.sql`
- Create: `compose.yaml`, `.env.example`, `.gitignore`
- Test: `src/test/java/me/dgst/qrreport/QrReportApplicationTest.java`

**Interfaces:**
- Produces: PostgreSQL tables `organizations`, `users`, `reports`, `report_files`, `qr_codes`, `qr_downloads`, `audit_logs`
- Produces: Spring application context and `DataSource`

- [ ] **Step 1: Generate Gradle wrapper and declare dependencies**

Use Java 21 toolchain. Add Spring Web, Thymeleaf, Security, Validation, Data JPA, Flyway PostgreSQL, PostgreSQL driver, AWS S3 SDK, ZXing, Actuator, Testcontainers PostgreSQL, Spring Security Test.

- [ ] **Step 2: Write failing context test**

```java
@SpringBootTest
@ActiveProfiles("test")
class QrReportApplicationTest {
  @Test void contextLoads() {}
}
```

- [ ] **Step 3: Run test and confirm failure**

Run: `./gradlew test --tests QrReportApplicationTest`

Expected: FAIL because application/configuration is absent.

- [ ] **Step 4: Add application, test database configuration, and migration**

Migration must define UUID primary keys, enums as checked varchar columns, unique `users.email`, unique `reports.report_number`, unique `qr_codes.public_token`, foreign keys, timestamps, and nullable `deleted_at` on organizations/reports.

Map `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` from the existing `.env`. Add `.env` to `.gitignore`; `.env.example` contains names and safe dummy values only.

- [ ] **Step 5: Run migration and tests**

Run: `docker compose up -d postgres && ./gradlew test`

Expected: PASS; Flyway applies `V1__initial_schema.sql`.

- [ ] **Step 6: Commit**

```bash
git add .
git commit -m "build: scaffold Spring Boot application"
```

### Task 2: 세션 인증과 서버 권한 정책

**Files:**
- Create: `src/main/java/me/dgst/qrreport/auth/AppUserPrincipal.java`
- Create: `src/main/java/me/dgst/qrreport/auth/AppUserDetailsService.java`
- Create: `src/main/java/me/dgst/qrreport/config/SecurityConfig.java`
- Create: `src/main/java/me/dgst/qrreport/auth/LoginController.java`
- Create: `src/main/resources/templates/auth/login.html`
- Test: `src/test/java/me/dgst/qrreport/auth/SecurityIntegrationTest.java`

**Interfaces:**
- Produces: `AppUserPrincipal(UUID userId, UUID organizationId, String email, UserRole role)`
- Produces: `/login`, `/logout`, `/admin/**`, `/client/**`, `/q/**`

- [ ] **Step 1: Write failing access tests**

```java
mockMvc.perform(get("/admin"))
    .andExpect(status().is3xxRedirection())
    .andExpect(redirectedUrlPattern("**/login"));

mockMvc.perform(get("/q/sample"))
    .andExpect(status().isNotFound());
```

Also test `CLIENT` receives 403 for `/admin/**` and `ADMIN` can open `/admin`.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests SecurityIntegrationTest`

- [ ] **Step 3: Implement principal, user lookup, and SecurityFilterChain**

Use BCrypt. Permit `/login`, `/q/**`, `/css/**`, `/js/**`, `/actuator/health`. Require `ADMIN` for `/admin/**` and authenticated users for `/client/**`. Rotate session ID after login and use `SameSite=Lax`, `HttpOnly`, secure cookie in production.

- [ ] **Step 4: Add login page and generic failure message**

Do not reveal whether email or password was wrong. Disabled users cannot authenticate.

- [ ] **Step 5: Run auth tests**

Run: `./gradlew test --tests SecurityIntegrationTest`

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main src/test
git commit -m "feat: add role-based session authentication"
```

### Task 3: 고객사와 고객사 계정 관리

**Files:**
- Create: `src/main/java/me/dgst/qrreport/organization/Organization.java`
- Create: `src/main/java/me/dgst/qrreport/organization/AppUser.java`
- Create: `src/main/java/me/dgst/qrreport/organization/OrganizationRepository.java`
- Create: `src/main/java/me/dgst/qrreport/organization/AppUserRepository.java`
- Create: `src/main/java/me/dgst/qrreport/organization/OrganizationService.java`
- Create: `src/main/java/me/dgst/qrreport/organization/AdminOrganizationController.java`
- Create: `src/main/resources/templates/admin/organizations/list.html`
- Create: `src/main/resources/templates/admin/organizations/form.html`
- Test: `src/test/java/me/dgst/qrreport/organization/OrganizationServiceTest.java`
- Test: `src/test/java/me/dgst/qrreport/organization/AdminOrganizationControllerTest.java`

**Interfaces:**
- Produces: `OrganizationService.create(CreateOrganizationCommand): UUID`
- Produces: `OrganizationService.createClientUser(UUID organizationId, CreateClientUserCommand): UUID`
- Produces: `OrganizationService.deactivate(UUID organizationId)`

- [ ] **Step 1: Write failing service tests**

Test creation, duplicate email rejection, client user requiring organization, and deactivation blocking member login.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests '*OrganizationServiceTest'`

- [ ] **Step 3: Implement entities, repositories, commands, and service**

Normalize email to lowercase. Store only BCrypt hashes. Reject assignment of `ADMIN` through customer-account endpoint. Deactivation updates status and writes audit event.

- [ ] **Step 4: Add admin controllers and Thymeleaf screens**

Routes: `GET/POST /admin/organizations`, `GET/POST /admin/organizations/{id}`, `POST /admin/organizations/{id}/users`, `POST /admin/organizations/{id}/deactivate`.

- [ ] **Step 5: Run tests**

Run: `./gradlew test --tests '*Organization*'`

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main src/test
git commit -m "feat: manage customer organizations and users"
```

### Task 4: 보고서 등록·검색·고객사 격리

**Files:**
- Create: `src/main/java/me/dgst/qrreport/report/Report.java`
- Create: `src/main/java/me/dgst/qrreport/report/ReportRepository.java`
- Create: `src/main/java/me/dgst/qrreport/report/ReportService.java`
- Create: `src/main/java/me/dgst/qrreport/report/ReportQueryService.java`
- Create: `src/main/java/me/dgst/qrreport/report/AdminReportController.java`
- Create: `src/main/java/me/dgst/qrreport/report/ClientReportController.java`
- Create: `src/main/resources/templates/admin/reports/list.html`
- Create: `src/main/resources/templates/admin/reports/form.html`
- Create: `src/main/resources/templates/client/reports/list.html`
- Create: `src/main/resources/templates/client/reports/detail.html`
- Test: `src/test/java/me/dgst/qrreport/report/ReportAccessIntegrationTest.java`

**Interfaces:**
- Produces: `ReportService.create(CreateReportCommand): UUID`
- Produces: `ReportService.update(UUID reportId, UpdateReportCommand)`
- Produces: `ReportQueryService.findForClient(UUID reportId, UUID organizationId): Optional<ReportView>`
- Produces: `ReportSearch(reportNumber, productName, testName, page, size)`

- [ ] **Step 1: Write failing isolation tests**

Create organizations A/B and one report each. Verify A can search/open only A, cannot open B by direct UUID, and duplicate report number fails.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests ReportAccessIntegrationTest`

- [ ] **Step 3: Implement report model and scoped queries**

All client repository methods require `organizationId` as an argument. Default page size is 20; maximum is 100. Escape search wildcards. Exclude inactive and soft-deleted rows.

- [ ] **Step 4: Implement admin/client routes and screens**

Admin routes manage all reports. Client routes read `organizationId` only from `AppUserPrincipal`, never request parameters. HTMX updates result table for searches.

- [ ] **Step 5: Run tests**

Run: `./gradlew test --tests '*Report*'`

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src/main src/test
git commit -m "feat: add tenant-isolated report management"
```

### Task 5: 비공개 PDF 저장과 권한 기반 다운로드

**Files:**
- Create: `src/main/java/me/dgst/qrreport/report/ReportFile.java`
- Create: `src/main/java/me/dgst/qrreport/storage/ObjectStorage.java`
- Create: `src/main/java/me/dgst/qrreport/storage/S3ObjectStorage.java`
- Create: `src/main/java/me/dgst/qrreport/storage/StoredObject.java`
- Create: `src/main/java/me/dgst/qrreport/report/ReportFileService.java`
- Create: `src/main/java/me/dgst/qrreport/report/ReportFileController.java`
- Test: `src/test/java/me/dgst/qrreport/report/ReportFileServiceTest.java`

**Interfaces:**
- Produces: `ObjectStorage.put(String key, InputStream input, long size, String contentType): StoredObject`
- Produces: `ObjectStorage.presignGet(String key, Duration ttl): URI`
- Produces: `ReportFileService.upload(UUID reportId, MultipartFile file, AppUserPrincipal actor)`
- Produces: `ReportFileService.download(UUID reportId, AppUserPrincipal actor): URI`

- [ ] **Step 1: Write failing validation and authorization tests**

Test non-PDF rejection, empty/oversize rejection, `%PDF-` signature requirement, client cross-tenant rejection, and 5-minute signed URL request.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests ReportFileServiceTest`

- [ ] **Step 3: Implement storage port and S3 adapter**

Use random object keys: `reports/{reportUuid}/{fileUuid}.pdf`. Never use original names as keys. Map `S3_ENDPOINT`, `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, `S3_REGION`, and `S3_FORCE_PATH_STYLE` from the existing `.env`. Store original filename only as metadata. MinIO uses path-style access; production AWS S3 may disable it.

- [ ] **Step 4: Implement upload transaction and cleanup**

Limit files to 30 MiB. On DB failure after object upload, delete uploaded object and record error. Replacing a file creates a new version and keeps prior metadata inactive.

- [ ] **Step 5: Add download endpoint and tests**

Admin can download any active report. Client must match organization. Public access is handled only by Task 6.

- [ ] **Step 6: Run tests and commit**

Run: `./gradlew test --tests '*ReportFile*'`

```bash
git add src/main src/test
git commit -m "feat: store report PDFs privately"
```

### Task 6: 고정 QR 발급·다운로드·공개 조회

**Files:**
- Create: `src/main/java/me/dgst/qrreport/qr/QrCode.java`
- Create: `src/main/java/me/dgst/qrreport/qr/QrCodeRepository.java`
- Create: `src/main/java/me/dgst/qrreport/qr/QrService.java`
- Create: `src/main/java/me/dgst/qrreport/qr/QrImageRenderer.java`
- Create: `src/main/java/me/dgst/qrreport/qr/QrController.java`
- Create: `src/main/java/me/dgst/qrreport/qr/PublicReportController.java`
- Create: `src/main/resources/templates/public/report.html`
- Create: `src/main/resources/templates/public/unavailable.html`
- Test: `src/test/java/me/dgst/qrreport/qr/QrFlowIntegrationTest.java`

**Interfaces:**
- Produces: `QrService.issue(UUID reportId, AppUserPrincipal actor): QrView`
- Produces: `QrImageRenderer.png(String url, int pixels): byte[]`
- Produces: `QrImageRenderer.svg(String url, int pixels): String`
- Produces: public route `/q/{token}` and downloads `/reports/{id}/qr.png`, `/reports/{id}/qr.svg`

- [ ] **Step 1: Write failing QR flow tests**

Verify one stable token per report, PNG header, valid SVG, tenant download isolation, public summary fields, hidden PDF when `publicPdfEnabled=false`, signed URL when true, and unavailable page for inactive token.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests QrFlowIntegrationTest`

- [ ] **Step 3: Implement token issuance and rendering**

Generate 256-bit random URL-safe tokens. Encode `${PUBLIC_BASE_URL}/q/{token}`. QR error correction level M. PNG default 1024 px; SVG viewBox must support print scaling.

- [ ] **Step 4: Implement public projection**

Expose only test name, report number, product name, test date, summary, organization display name, and allowed PDF URL. Add `noindex,nofollow` metadata. Never expose internal UUIDs or object keys.

- [ ] **Step 5: Record downloads and audit events**

Record authenticated QR downloads with user, format, and timestamp. Record issue/deactivate actions in `audit_logs`.

- [ ] **Step 6: Run tests and commit**

Run: `./gradlew test --tests '*Qr*'`

```bash
git add src/main src/test
git commit -m "feat: issue and serve report QR codes"
```

### Task 7: 대시보드, 감사 로그, 공통 UI

**Files:**
- Create: `src/main/java/me/dgst/qrreport/audit/AuditLog.java`
- Create: `src/main/java/me/dgst/qrreport/audit/AuditService.java`
- Create: `src/main/java/me/dgst/qrreport/audit/AuditAspect.java`
- Create: `src/main/java/me/dgst/qrreport/dashboard/DashboardController.java`
- Create: `src/main/resources/templates/layout/base.html`
- Create: `src/main/resources/templates/admin/dashboard.html`
- Create: `src/main/resources/templates/admin/audit/list.html`
- Create: `src/main/resources/static/css/app.css`
- Test: `src/test/java/me/dgst/qrreport/audit/AuditIntegrationTest.java`

**Interfaces:**
- Produces: `AuditService.record(AuditAction action, String targetType, UUID targetId, Map<String, ?> summary)`
- Produces: role-aware navigation and `/admin`, `/client` dashboards

- [ ] **Step 1: Write failing audit tests**

Verify report create/update, file upload/download, QR issue/download, organization deactivation include actor, target, IP, timestamp, and no password/file content.

- [ ] **Step 2: Run tests and confirm failure**

Run: `./gradlew test --tests AuditIntegrationTest`

- [ ] **Step 3: Implement audit service and explicit event calls**

Use `REQUIRES_NEW` for audit writes where failure must not break user reads. Redact secret fields and truncate summary values to 500 characters.

- [ ] **Step 4: Build common responsive layout**

Admin sees customer/report/audit navigation. Client sees report navigation only. Provide keyboard focus states, labelled form errors, empty states, status badges, and mobile table cards.

- [ ] **Step 5: Add dashboard metrics and recent activity**

Admin metrics: active organizations, active reports, QR count, recent actions. Client metrics must be scoped to organization.

- [ ] **Step 6: Run tests and commit**

Run: `./gradlew test`

```bash
git add src/main src/test
git commit -m "feat: add dashboards audit log and shared UI"
```

### Task 8: 브라우저 핵심 흐름과 보안 회귀 테스트

**Files:**
- Create: `package.json`, `playwright.config.ts`
- Create: `e2e/admin-report-flow.spec.ts`
- Create: `e2e/client-isolation.spec.ts`
- Create: `e2e/public-qr.spec.ts`
- Create: `src/test/java/me/dgst/qrreport/security/AuthorizationMatrixTest.java`

**Interfaces:**
- Consumes: all routes from Tasks 2-7
- Produces: repeatable browser and authorization regression suite

- [ ] **Step 1: Write authorization matrix test**

Cover anonymous, ADMIN, CLIENT-A, CLIENT-B against admin routes, client report list/detail/download, QR downloads, public active/inactive routes.

- [ ] **Step 2: Write failing Playwright flows**

Admin logs in, creates customer/report, uploads sample PDF, downloads QR. Client finds own report but cannot access another tenant URL. Public QR shows summary and conditionally shows PDF.

- [ ] **Step 3: Run tests and capture failures**

Run: `./gradlew test && npm test`

- [ ] **Step 4: Fix only behavior exposed by tests**

Keep selectors on accessible roles/labels. Add `data-testid` only when no stable user-facing selector exists.

- [ ] **Step 5: Run full suite**

Run: `./gradlew clean test && npm test`

Expected: all unit, integration, authorization, and browser tests PASS.

- [ ] **Step 6: Commit**

```bash
git add package.json playwright.config.ts e2e src
git commit -m "test: cover critical report and QR journeys"
```

### Task 9: 운영 배포와 인수인계 문서

**Files:**
- Create: `Dockerfile`, `src/main/resources/application-prod.yml`
- Modify: `compose.yaml`
- Create: `docs/operations.md`, `docs/requirements.md`, `docs/screens.md`
- Create: `scripts/backup.sh`, `scripts/restore.sh`
- Test: `tests/smoke.sh`

**Interfaces:**
- Produces: immutable application image, health check, production configuration contract, backup/restore commands

- [ ] **Step 1: Write failing smoke script**

Script starts PostgreSQL, object storage, and app; waits for `/actuator/health`; checks login page and a seeded public QR; exits nonzero on failure.

- [ ] **Step 2: Build Docker image and confirm smoke failure**

Run: `docker build -t qr-report:mvp . && bash tests/smoke.sh`

- [ ] **Step 3: Add multi-stage Dockerfile and production profile**

Run as non-root. Read DB, S3, session, and public base URL settings from environment. Enable proxy HTTPS headers and secure cookies. Add container health check.

- [ ] **Step 4: Document operations**

Document account ownership, environment variables, first admin creation, deploy/rollback, Flyway policy, daily DB backup, S3 versioning, quarterly restore drill, log locations, user deactivation, incident response, monthly cost inputs, and known MVP limits.

- [ ] **Step 5: Verify backup and restore**

Create sample data, run `scripts/backup.sh`, restore into a fresh database, and assert organization/report counts match. Scripts must require explicit database/container names and refuse empty values.

- [ ] **Step 6: Run final verification**

Run: `./gradlew clean test && npm test && docker build -t qr-report:mvp . && bash tests/smoke.sh && git diff --check`

Expected: every command exits 0.

- [ ] **Step 7: Commit**

```bash
git add Dockerfile compose.yaml src/main/resources/application-prod.yml docs scripts tests
git commit -m "docs: add deployment and operations handoff"
```
