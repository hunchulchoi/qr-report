# Task 6 Report: Stable QR issuance, download, and public projection

## RED

- Added `QrFlowIntegrationTest` before any QR production types existed.
- `./gradlew test --tests QrFlowIntegrationTest` failed at test compilation with the expected missing `QrService` and `QrImageRenderer` symbols.

## GREEN

- Added one idempotent QR row per report with 32 random bytes encoded as a 43-character URL-safe public token. QR payloads use the configurable `PUBLIC_BASE_URL` (default `https://qr-report.devfor.link`).
- PNG and SVG renderers use QR error correction level M. Authenticated image downloads use a fixed safe attachment name, PNG defaults to 1024 pixels, and SVG includes a scalable `viewBox`.
- `ADMIN` can issue/download for any non-deleted report; `CLIENT` access is derived only from `AppUserPrincipal.organizationId` and is limited to active reports in that organization. Each successful download creates both `qr_downloads` history and an audit event.
- Public `/q/{token}` is limited to an active QR and active, non-deleted report. It renders only the approved report fields and a `noindex,nofollow` directive.
- A public PDF is available only for `public_pdf_enabled` reports with an active file. The page exposes a token-scoped application route rather than an object key; that route obtains the five-minute presigned URL through `ObjectStorage` (and therefore the existing `S3_PUBLIC_URL` presigner policy) and redirects to it.
- Added explicit QR deactivation audit support and an unavailable 404 page.

## Verification

- Focused `QrFlowIntegrationTest`: 6 tests, 0 failures, 0 errors.
- Full clean suite: 53 tests across 8 test classes, 0 failures, 0 errors, confirmed from fresh Gradle XML reports.
- `git diff --check`: passed.

## Files

- Added the `qr` domain entity, repository, service, renderer, authenticated download controller, public controller, and public templates.
- Added `QrFlowIntegrationTest`.

## Deployment hardening tests

### RED/GREEN

- Added a regression test proving `/q/{token}/file` returns 404 when `public_pdf_enabled` is false.
- Added a public-file regression test that records the `ObjectStorage` fake call and verifies that the redirect presigns exactly the active object key with `Duration.ofMinutes(5)`.
- The added storage-call assertion first failed to compile because the prior test fake did not expose presigning history. The fake was then enhanced only in test code; no production change was required.

### Verification

- `QrFlowIntegrationTest`: 8 tests, 0 failures, 0 errors.
- Full suite: 55 tests across 8 test classes, 0 failures, 0 errors.
- `git diff --check`: passed.
