# QR Clinical Report Platform (QR 임상시험 보고서 플랫폼)

화장품 임상시험 보고서 및 제품 인쇄용 고정 QR 코드 관리 플랫폼 MVP에 **Driver.js 온보딩 화면 가이드(투어)** 시스템이 탑재되었습니다.

---

## 🌟 주요 기능 및 화면 구성

1. **[로그인 / 포털 게이트웨이](file:///home/choi/project/workspace/qr-report/index.html)**
   - 관리자(ADMIN) / 고객사(CLIENT) 원클릭 데모 전환
   - 역할 기반 세션 및 보안 정책 안내
2. **[관리자 대시보드](file:///home/choi/project/workspace/qr-report/admin-dashboard.html)**
   - 실시간 KPI 지표 (등록 고객사, 보고서 수, 고정 QR 발급수, 일일 다운로드)
   - 최근 등록 보고서 현황 및 빠른 작업
   - 최근 시스템 감사 로그 피드
3. **[고객사 관리](file:///home/choi/project/workspace/qr-report/admin-organizations.html)**
   - 의뢰사(브랜드사) 목록 검색 및 필터링
   - 신규 고객사 등록 및 계정 발급 모달
4. **[보고서 및 QR 관리](file:///home/choi/project/workspace/qr-report/admin-reports.html)**
   - 새 임상성적서 등록 및 고유 QR 발급
   - 인쇄용 고해상도 PNG (1024px) / 벡터 SVG 다운로드
   - 소비자 대상 원본 PDF 열람 허용 여부 제어 스위치
5. **[시스템 감사 로그](file:///home/choi/project/workspace/qr-report/admin-audit.html)**
   - 작업자, 행위 유형(생성, 다운로드, 설정 변경 등), 대상, IP, 일시 추적
   - 감사 로그 CSV 내보내기
6. **[고객사 전용 포털](file:///home/choi/project/workspace/qr-report/client-reports.html)**
   - 소속 고객사 전용 보고서 격리 조회
   - 제품 단상자 인쇄용 고정 QR 코드 다운로드
7. **[소비자 공개 QR 검증 화면](file:///home/choi/project/workspace/qr-report/public-report.html)**
   - 모바일 최적화 공인 임상 검증 페이지
   - 피부 개선율 등 핵심 결과 요약 및 공식 시험성적서 원본 열람

---

## 🧭 Driver.js 온보딩 투어 시스템 ([tour-guide.js](file:///home/choi/project/workspace/qr-report/js/tour-guide.js))

- **단계별 가이드(Step-by-step)**: 각 페이지의 주요 기능(KPI 지표, 검색 바, 등록 버튼, QR 다운로드, PDF 토글 등)을 직관적으로 하이라이트하고 설명합니다.
- **건너뛰기 (Skip)**: 팝오버 하단 `건너뛰기 (Skip)` 버튼으로 언제든 투어를 중단할 수 있습니다.
- **다시 보지 않기 (Don't show again)**:
  - 팝오버 내 `[ ] 다시 보지 않기` 체크박스 제공
  - 체크 후 닫거나 Skip 시 `localStorage.setItem('qr_tour_dont_show_<pageKey>', 'true')`에 저장되어 이후 접속 시 자동 실행되지 않습니다.
- **도움말 / 가이드 다시 보기 버튼**:
  - 모든 페이지 상단 헤더에 `[💡 화면 가이드]` 버튼 제공
  - '다시 보지 않기'가 설정되어 있어도 언제든 클릭하면 투어를 강제로 다시 실행할 수 있습니다.
- **설정 초기화**: 푸터의 `투어 설정 초기화` 클릭 시 전체 페이지의 가이드 설정을 초기화할 수 있습니다.

---

## 🚀 로컬 실행 및 테스트

```bash
# 개발 서버 실행 (포트 3333)
npm run dev

# Playwright E2E 테스트 (21개 케이스 검증)
npm test
```
