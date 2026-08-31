# Task 7 Report: Dashboard, Audit Log, Shared UI

## Delivered

- Added explicit `AuditService`/`AuditLog` persistence using `REQUIRES_NEW`; `AuditAspect` was intentionally omitted under the ledger ruling because explicit service calls keep all business-event sources traceable.
- Added audit events for report create/update, file upload/download, QR issue/deactivate/download, and organization deactivation. The service derives request IP, records the authenticated actor where it exists, redacts secret/content/file fields, and truncates individual summary values at 500 characters.
- Added `/admin`, `/client`, and `/admin/audit`, with global and organization-scoped metrics, recent reports, recent activity, and audit pagination.
- Added the shared Korean layout and standalone responsive CSS system. The implementation includes landmarks, skip navigation, role-aware links, mobile table cards, visible `:focus-visible`, 44px actions, AA palette values, status text badges, labels/help/error conventions, and empty states.
- Updated login and public QR views to Korean and the shared visual system; legacy security tests now consume the actual Task 7 routes rather than their temporary route-controller stand-in.

## TDD Evidence

- RED: `AuditIntegrationTest` observed only the pre-existing QR and organization rows; report/file actions were absent.
- GREEN: `AuditIntegrationTest` passed after the explicit audit boundary was added (1 test, 0 failures).
- RED: `DashboardControllerTest` returned 404 for both `/admin` and `/client` (2 failures).
- GREEN: `DashboardControllerTest` passed after controller/template implementation (2 tests, 0 failures).

## Design-guide Decisions

- Used the specified Slate/Blue custom-property system without a Node build step.
- Used server-rendered role flags instead of the optional Thymeleaf Security dialect, avoiding an extra dependency while retaining role-aware navigation.
- Kept audit rows as a responsive semantic table with captions and scoped headers; mobile CSS turns rows into labelled cards below 640px.
- Kept public verification intentionally separate from authenticated navigation, with `noindex,nofollow` retained.

## Accessibility Checks

- Dashboard tests assert Korean document language, header/main/footer landmarks, table caption/header scope, skip-link target, and role-specific navigation content.
- Manual keyboard check to perform in browser: Tab from the skip link through navigation, page actions, responsive table links, and logout; verify each focus outline is visible and the page remains horizontally contained at 320px.

## Verification

- Focused RED/GREEN commands and the final `./gradlew test` command use `JAVA_HOME=/tmp/qr-report-jdk21` and `GRADLE_USER_HOME=/tmp/qr-report-gradle-home`.
