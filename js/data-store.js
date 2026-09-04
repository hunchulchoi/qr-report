/**
 * QR Report Platform - Mock Data Store & State Management
 */

(function (global) {
  'use strict';

  const STORAGE_KEY_ORGS = 'qr_store_organizations';
  const STORAGE_KEY_REPORTS = 'qr_store_reports';
  const STORAGE_KEY_AUDIT = 'qr_store_audit_logs';

  const DEFAULT_ORGANIZATIONS = [
    {
      id: 'org-01',
      name: '(주)아모레퍼시픽',
      bizNo: '106-86-43373',
      contactEmail: 'lab@amorepacific.com',
      status: 'active',
      reportCount: 14,
      createdAt: '2026-08-10'
    },
    {
      id: 'org-02',
      name: '(주)LG생활건강',
      bizNo: '107-81-98243',
      contactEmail: 'clinical@lghnh.com',
      status: 'active',
      reportCount: 9,
      createdAt: '2026-08-15'
    },
    {
      id: 'org-03',
      name: '코스맥스(주)',
      bizNo: '214-81-36521',
      contactEmail: 'rnd@cosmax.com',
      status: 'active',
      reportCount: 22,
      createdAt: '2026-08-18'
    },
    {
      id: 'org-04',
      name: '(주)한국콜마',
      bizNo: '124-81-00923',
      contactEmail: 'qa@kolmar.co.kr',
      status: 'active',
      reportCount: 6,
      createdAt: '2026-08-20'
    },
    {
      id: 'org-05',
      name: '(주)네오젠랩',
      bizNo: '220-88-77123',
      contactEmail: 'contact@neogenlab.com',
      status: 'inactive',
      reportCount: 2,
      createdAt: '2026-08-25'
    }
  ];

  const DEFAULT_REPORTS = [
    {
      id: 'rep-01',
      reportNumber: 'PNK-2026-C0892',
      orgId: 'org-01',
      orgName: '(주)아모레퍼시픽',
      productName: '타임 리스폰스 인텐시브 앰플',
      testName: '피부 탄력 및 안면 리프팅 개선도 인체적용시험',
      institution: '피앤케이피부임상연구센타',
      testPeriod: '2026.07.01 ~ 2026.07.28 (4주)',
      subjects: '만 35~59세 여성 32명',
      summary: '사용 4주 후 안면 볼 부위 리프팅 12.8% 개선, 피부 치밀도 24.3% 증가 확인. 피부 이상반응 없음.',
      publicPdfEnabled: true,
      token: 'tok-amr-01-c892',
      status: 'active',
      createdAt: '2026-08-28',
      downloadCount: 142
    },
    {
      id: 'rep-02',
      reportNumber: 'PNK-2026-C0911',
      orgId: 'org-02',
      orgName: '(주)LG생활건강',
      productName: '더 퍼스트 제너츄어 아이크림',
      testName: '눈가 주름 및 눈밑 다크서클 완화 평가 시험',
      institution: '피앤케이피부임상연구센타',
      testPeriod: '2026.07.10 ~ 2026.08.07 (4주)',
      subjects: '성인 여성 28명',
      summary: '사용 4주 후 눈가 잔주름 깊이 18.5% 완화, 눈밑 밝기 8.4% 개선 확인 (p < 0.05).',
      publicPdfEnabled: false,
      token: 'tok-lg-02-c911',
      status: 'active',
      createdAt: '2026-08-29',
      downloadCount: 88
    },
    {
      id: 'rep-03',
      reportNumber: 'PNK-2026-C0945',
      orgId: 'org-03',
      orgName: '코스맥스(주)',
      productName: '비건 세라마이드 장벽 크림',
      testName: '손상 피부 장벽 강화 및 100시간 보습 지속력 시험',
      institution: '피앤케이피부임상연구센타',
      testPeriod: '2026.07.20 ~ 2026.08.15',
      subjects: '건조 피부 성인 남녀 30명',
      summary: '화학적 자극 후 손상 장벽 78.2% 회복, 100시간 경과 시 수분량 148% 유지.',
      publicPdfEnabled: true,
      token: 'tok-csx-03-c945',
      status: 'active',
      createdAt: '2026-08-30',
      downloadCount: 310
    },
    {
      id: 'rep-04',
      reportNumber: 'PNK-2026-C0980',
      orgId: 'org-04',
      orgName: '(주)한국콜마',
      productName: '시카 릴리프 쿨링 수딩 젤',
      testName: '열 자극에 의한 피부 온도 감소(쿨링) 및 진정 시험',
      institution: '피앤케이피부임상연구센타',
      testPeriod: '2026.08.01 ~ 2026.08.10',
      subjects: '민감성 피부 성인 25명',
      summary: '1회 사용 직후 일시적 피부 온도 -5.4℃ 감소, 열 자극 진정 42.1% 개선.',
      publicPdfEnabled: true,
      token: 'tok-kol-04-c980',
      status: 'active',
      createdAt: '2026-08-31',
      downloadCount: 64
    }
  ];

  const DEFAULT_AUDIT_LOGS = [
    {
      id: 'aud-101',
      actor: 'admin@qr.demo (관리자)',
      action: 'REPORT_CREATE',
      actionLabel: '보고서 등록',
      target: 'PNK-2026-C0980 (시카 릴리프 쿨링 수딩 젤)',
      ip: '121.134.52.18',
      timestamp: '2026-08-31 15:20:14'
    },
    {
      id: 'aud-102',
      actor: 'admin@qr.demo (관리자)',
      action: 'QR_ISSUE',
      actionLabel: '고정 QR 발급',
      target: 'PNK-2026-C0980 (tok-kol-04-c980)',
      ip: '121.134.52.18',
      timestamp: '2026-08-31 15:21:05'
    },
    {
      id: 'aud-103',
      actor: 'lab@amorepacific.com (고객사)',
      action: 'QR_DOWNLOAD',
      actionLabel: 'QR 이미지 다운로드 (PNG 1024px)',
      target: 'PNK-2026-C0892',
      ip: '211.233.78.90',
      timestamp: '2026-08-31 16:45:22'
    },
    {
      id: 'aud-104',
      actor: 'admin@qr.demo (관리자)',
      action: 'PUBLIC_PDF_TOGGLE',
      actionLabel: '공개 PDF 허용 변경 (ON)',
      target: 'PNK-2026-C0945',
      ip: '121.134.52.18',
      timestamp: '2026-09-01 09:12:44'
    },
    {
      id: 'aud-105',
      actor: 'clinical@lghnh.com (고객사)',
      action: 'REPORT_VIEW',
      actionLabel: '소속 보고서 조회',
      target: 'PNK-2026-C0911',
      ip: '182.222.14.33',
      timestamp: '2026-09-01 11:30:19'
    }
  ];

  function getOrganizations() {
    const raw = localStorage.getItem(STORAGE_KEY_ORGS);
    if (!raw) {
      localStorage.setItem(STORAGE_KEY_ORGS, JSON.stringify(DEFAULT_ORGANIZATIONS));
      return DEFAULT_ORGANIZATIONS;
    }
    return JSON.parse(raw);
  }

  function getReports() {
    const raw = localStorage.getItem(STORAGE_KEY_REPORTS);
    if (!raw) {
      localStorage.setItem(STORAGE_KEY_REPORTS, JSON.stringify(DEFAULT_REPORTS));
      return DEFAULT_REPORTS;
    }
    return JSON.parse(raw);
  }

  function getAuditLogs() {
    const raw = localStorage.getItem(STORAGE_KEY_AUDIT);
    if (!raw) {
      localStorage.setItem(STORAGE_KEY_AUDIT, JSON.stringify(DEFAULT_AUDIT_LOGS));
      return DEFAULT_AUDIT_LOGS;
    }
    return JSON.parse(raw);
  }

  function addReport(reportData) {
    const reports = getReports();
    const newReport = {
      id: 'rep-' + String(Date.now()).slice(-6),
      token: 'tok-' + Math.random().toString(36).substring(2, 10),
      createdAt: new Date().toISOString().split('T')[0],
      downloadCount: 0,
      status: 'active',
      ...reportData
    };
    reports.unshift(newReport);
    localStorage.setItem(STORAGE_KEY_REPORTS, JSON.stringify(reports));

    // Append audit log
    appendAuditLog({
      actor: 'admin@qr.demo (관리자)',
      action: 'REPORT_CREATE',
      actionLabel: '신규 보고서 등록 및 QR 발급',
      target: `${newReport.reportNumber} (${newReport.productName})`,
      ip: '121.134.52.18'
    });

    return newReport;
  }

  function addOrganization(orgData) {
    const orgs = getOrganizations();
    const newOrg = {
      id: 'org-' + String(Date.now()).slice(-4),
      reportCount: 0,
      status: 'active',
      createdAt: new Date().toISOString().split('T')[0],
      ...orgData
    };
    orgs.unshift(newOrg);
    localStorage.setItem(STORAGE_KEY_ORGS, JSON.stringify(orgs));

    appendAuditLog({
      actor: 'admin@qr.demo (관리자)',
      action: 'ORG_CREATE',
      actionLabel: '고객사 신규 등록',
      target: `${newOrg.name} (${newOrg.bizNo})`,
      ip: '121.134.52.18'
    });

    return newOrg;
  }

  function appendAuditLog(logItem) {
    const logs = getAuditLogs();
    const now = new Date();
    const timeStr = `${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,'0')}-${String(now.getDate()).padStart(2,'0')} ${String(now.getHours()).padStart(2,'0')}:${String(now.getMinutes()).padStart(2,'0')}:${String(now.getSeconds()).padStart(2,'0')}`;
    logs.unshift({
      id: 'aud-' + String(Date.now()).slice(-5),
      timestamp: timeStr,
      ...logItem
    });
    localStorage.setItem(STORAGE_KEY_AUDIT, JSON.stringify(logs));
  }

  function toggleReportPdf(reportId) {
    const reports = getReports();
    const report = reports.find(r => r.id === reportId);
    if (report) {
      report.publicPdfEnabled = !report.publicPdfEnabled;
      localStorage.setItem(STORAGE_KEY_REPORTS, JSON.stringify(reports));
      appendAuditLog({
        actor: 'admin@qr.demo (관리자)',
        action: 'PUBLIC_PDF_TOGGLE',
        actionLabel: `공개 PDF 허용 변경 (${report.publicPdfEnabled ? 'ON' : 'OFF'})`,
        target: report.reportNumber,
        ip: '121.134.52.18'
      });
    }
    return report;
  }

  global.QRDataStore = {
    getOrganizations,
    getReports,
    getAuditLogs,
    addReport,
    addOrganization,
    appendAuditLog,
    toggleReportPdf
  };

})(window);
