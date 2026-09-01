# 운영 요구사항과 MVP 범위

## 제공 기능

관리자는 고객사·사용자·임상 보고서·PDF·QR을 관리하고 감사 로그를 확인한다. 고객사 사용자는 자기 조직의 보고서와 파일·QR을 본다. 소비자는 활성 QR의 공개 검증 페이지를 본다. 권한, 조직 격리, 비활성화, 공개 QR 상태는 서버에서 검증한다.

## 운영 전제

- Java 21, Docker Engine/Compose, Traefik 외부 네트워크, PostgreSQL 16+, S3 호환 저장소가 필요하다.
- 프로덕션은 HTTPS 도메인과 private DB/S3 연결을 사용하며, `APP_DOMAIN`과 `PUBLIC_BASE_URL`의 host를 일치시킨다.
- 운영자가 Git·도메인·DB·S3·백업의 소유권을 보유하고 최소 권한 접근을 관리한다.
- DB 변경은 Flyway migration으로만 전달하며 매일 백업, S3 versioning, 분기별 복구 훈련을 한다.

## MVP 제한

- 고가용성, 다중 리전, 자동 failover, 무중단 rolling deployment는 포함하지 않는다.
- 외부 IdP SSO, MFA 강제, 세분화된 관리자 역할, 고객 셀프서비스 계정 복구는 후속 범위다.
- 파일 바이러스 검사, DLP, 장기 아카이브·법무 보존 자동화는 별도 보안 설계가 필요하다.
- 대규모 분석·CSV 내보내기·API 공개·모바일 앱·다국어는 포함하지 않는다.
- 백업 스크립트는 운영 비밀을 생성·저장·전송하지 않으며, 객체의 이전 version 전체 복원은 제공하지 않는다. restore는 빈 target만 허용하고 DB/S3 복사는 원자적이지 않다.
