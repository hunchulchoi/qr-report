# Task 8 verification report

## Delivered

- Added the authorization matrix for anonymous, admin, client A, and client B access to admin, client report, PDF, QR, and public-token routes.
- Added session/login coverage for disabled accounts and inactive organizations, a 30 MiB upload boundary, and audit-write failure resilience.
- Added Playwright coverage for the admin customer/report/PDF/QR workflow, client tenant isolation, active/inactive public QR policies, landmarks/forms/tables, skip-link focus, and 320px overflow.
- Added persistent admin PDF/QR actions: a fresh report page now reflects active file and QR state instead of relying on a one-time flash attribute.
- Added a committed disposable browser runner. `npm test` creates fresh PostgreSQL and MinIO containers, seeds generated local fixtures, starts the app with a loopback public base URL, runs Playwright, and removes all test containers.
- Kept no-op storage and fixture seeding out of the production application classpath; the browser runner uses real private S3-compatible storage.

## Evidence

| Check | Result |
| --- | --- |
| `./gradlew --no-daemon test --tests 'me.dgst.qrreport.security.AuthorizationMatrixTest' --console=plain` | `BUILD SUCCESSFUL in 53s`; 3 tests, 0 failures, 0 errors |
| `./gradlew --no-daemon clean test --console=plain` | `BUILD SUCCESSFUL in 2m`; 5 actionable tasks executed |
| `npm test` | starts fresh disposable PostgreSQL + MinIO + app; 7 Playwright checks passed in 9.6s and cleanup left no containers |
| `git diff --check` | no whitespace errors |

## Gaps / follow-up

- No external deployment is contacted by the default browser suite. Direct `npm run test:e2e` requires explicit fixture variables and fails when they are missing rather than skipping tests.
- Gradle reports existing/dependency deprecation warnings for `MockBean` and the S3 SDK API. They do not fail the suite.
