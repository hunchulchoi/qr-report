/**
 * QR Report Platform - Tour Guide System using Driver.js
 * Supports: Step-by-step guides, Skip, Don't Show Again, localStorage persistence,
 * Floating & Header "사용법 보기" Buttons, and Manual Re-triggering.
 */

(function (global) {
  'use strict';

  const STORAGE_PREFIX = 'qr_tour_dont_show_';
  const STORAGE_COMPLETED_PREFIX = 'qr_tour_completed_';

  // Step definitions for each page
  const tourConfigs = {
    'login': {
      title: '로그인 화면 사용법',
      steps: [
        {
          element: '#login-card',
          popover: {
            title: '🔐 QR 보고서 플랫폼 로그인',
            description: '임상시험 보고서 및 제품 QR 코드를 안전하게 관리하고 발급할 수 있는 통합 포털입니다.',
            side: 'bottom',
            align: 'center'
          }
        },
        {
          element: '#quick-login-buttons',
          popover: {
            title: '⚡ 빠른 데모 로그인',
            description: '관리자(ADMIN) 또는 고객사(CLIENT) 계정 버튼을 클릭하면 이메일과 비밀번호가 자동으로 입력되어 편리하게 체험할 수 있습니다.',
            side: 'top',
            align: 'center'
          }
        },
        {
          element: '#security-notice',
          popover: {
            title: '🛡️ 철저한 보안 정책',
            description: '역할 기반 접근 제어(RBAC), 임상 보고서 비공개 격리 보관, 그리고 고유 토큰 기반 QR 시스템으로 안전하게 보호됩니다.',
            side: 'top',
            align: 'center'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '언제든 이 버튼이나 우측 하단 플로팅 버튼을 누르면 화면 사용법 투어를 다시 확인할 수 있습니다.',
            side: 'left',
            align: 'start'
          }
        }
      ]
    },

    'admin-dashboard': {
      title: '관리자 대시보드 사용법',
      steps: [
        {
          element: '#dashboard-stats-grid',
          popover: {
            title: '📊 실시간 현황 KPI 지표',
            description: '등록된 전체 고객사 수, 활성 임상 보고서 수, 발급된 고정 QR 수, 그리고 오늘 발생한 QR 다운로드 수를 한눈에 파악할 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#quick-actions-card',
          popover: {
            title: '🚀 빠른 작업 바로가기',
            description: '새로운 임상 보고서를 즉시 등록하거나, 신규 고객사 계정을 신속하게 발급할 수 있는 바로가기 메뉴입니다.',
            side: 'bottom',
            align: 'center'
          }
        },
        {
          element: '#recent-reports-section',
          popover: {
            title: '📋 최근 등록된 보고서 및 QR',
            description: '가장 최근에 등록된 임상시험 보고서와 생성된 QR 코드의 실시간 상태를 확인하고 즉시 다운로드(PNG/SVG)할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#recent-audit-section',
          popover: {
            title: '🔍 최근 시스템 감사 로그',
            description: '관리자와 고객사의 주요 활동(보고서 등록, QR 발급, PDF 다운로드 등)이 위변조 불가능하게 실시간 기록됩니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#global-nav',
          popover: {
            title: '🧭 관리자 메뉴 네비게이션',
            description: '고객사 관리, 보고서/QR 관리, 감사 로그 전체 내역으로 손쉽게 이동할 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '화면 이용 중 궁금한 점이 생기면 언제든 [사용법 보기] 버튼을 눌러 투어를 다시 시작하세요.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'admin-organizations': {
      title: '고객사 관리 사용법',
      steps: [
        {
          element: '#btn-open-org-modal',
          popover: {
            title: '🏢 신규 고객사 등록',
            description: '임상시험을 의뢰한 화장품 브랜드사(고객사)의 기본 정보 및 사업자 정보를 등록합니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#org-search-filter-bar',
          popover: {
            title: '🔎 고객사 검색 & 필터링',
            description: '상호명, 사업자등록번호, 또는 활성/비활성 상태별로 고객사를 빠르게 검색할 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#org-table-container',
          popover: {
            title: '📑 고객사 목록 및 계정 관리',
            description: '등록된 고객사 목록입니다. 각 고객사별로 보고서 배정 현황, 소속 사용자 계정 추가/수정, 비활성화 처리를 지원합니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '고객사 관리 사용법을 언제든 다시 확인하실 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'admin-reports': {
      title: '보고서 및 QR 관리 사용법',
      steps: [
        {
          element: '#btn-open-report-modal',
          popover: {
            title: '📝 새 임상 보고서 등록',
            description: '시험명, 제품명, 보고서 번호, 시험 기간, 핵심 결과 요약 및 원본 PDF 파일을 업로드하고 고유 QR 코드를 발급합니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#report-search-filter-bar',
          popover: {
            title: '🔍 보고서 다중 조건 검색',
            description: '보고서 번호, 제품명, 시험명 및 고객사별로 등록된 보고서를 신속히 조회하고 필터링합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#report-table-container',
          popover: {
            title: '📊 보고서 목록 및 상태',
            description: '발행된 보고서 목록입니다. 소비자를 위한 원본 PDF 공개 여부(스위치)를 관리자 권한으로 설정할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '.btn-qr-download-group',
          popover: {
            title: '📲 고정 QR 코드 다운로드',
            description: '인쇄용 고해상도 PNG(1024px) 또는 벡터 SVG 포맷으로 제품 단상자 인쇄용 QR을 즉시 내려받습니다.',
            side: 'left',
            align: 'center'
          }
        },
        {
          element: '.btn-preview-public-qr',
          popover: {
            title: '🌐 소비자 공개 페이지 미리보기',
            description: 'QR 스캔 시 소비자에게 표시되는 모바일 최적화 공개 시험성적서 화면을 미리 확인합니다.',
            side: 'left',
            align: 'center'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '보고서 등록 및 QR 발급 가이드를 언제든 다시 확인할 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'admin-audit': {
      title: '감사 로그 사용법',
      steps: [
        {
          element: '#audit-filter-bar',
          popover: {
            title: '🔎 감사 로그 다차원 필터',
            description: '작업자 역할(관리자/고객사), 행위 유형(보고서 등록, QR 다운로드, 로그인 등), 일자별로 상세 추적합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#audit-table-container',
          popover: {
            title: '🛡️ 시스템 보안 및 변경 이력',
            description: '누가, 언제, 어떤 IP에서 어떤 보고서나 QR을 열람하고 수정했는지 투명하게 기록됩니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#btn-export-audit',
          popover: {
            title: '📥 감사 로그 내보내기',
            description: '컴플라이언스 제출 및 보안 감사를 위해 전체 이력을 CSV 또는 Excel 형식으로 다운로드합니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '감사 로그 페이지의 사용법을 다시 확인합니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'client-reports': {
      title: '고객사 전용 포털 사용법',
      steps: [
        {
          element: '#client-welcome-banner',
          popover: {
            title: '🏢 고객사 전용 보고서 포털',
            description: '귀사(고객사)에 발급된 공인 임상시험 보고서와 고유 제품 QR 코드만을 안전하게 격리 조회할 수 있는 공간입니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-search-bar',
          popover: {
            title: '🔍 자사 보고서 검색',
            description: '제품명, 시험명, 또는 보고서 번호로 필요한 시험성적서를 빠르게 찾아보세요.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-reports-table',
          popover: {
            title: '📄 시험성적서 및 QR 목록',
            description: '등록된 시험 결과 요약과 고정 QR 코드를 확인하고, 허용된 공인 원본 PDF를 열람할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '.btn-client-qr-download',
          popover: {
            title: '📦 제품 패키지용 QR 다운로드',
            description: '화장품 단상자 및 홍보물에 바로 인쇄할 수 있는 고화질 PNG / SVG QR 이미지를 다운로드하세요.',
            side: 'left',
            align: 'center'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '포털 사용 중 궁금한 사항이 있다면 언제든 [사용법 보기] 버튼을 클릭하여 도움말 투어를 열람하세요.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'public-report': {
      title: '공개 QR 보고서 사용법',
      steps: [
        {
          element: '#public-badge-header',
          popover: {
            title: '🏅 공인 임상시험 검증 배지',
            description: '공인 시험기관에서 정식 발급된 위변조 방지 인증 마크와 시험 보고서 번호입니다.',
            side: 'bottom',
            align: 'center'
          }
        },
        {
          element: '#public-product-info',
          popover: {
            title: '🧴 시험 대상 제품 및 정보',
            description: '임상시험이 진행된 제품명, 시험 기관, 시험 기간 및 의뢰 고객사 정보가 명시되어 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#public-summary-card',
          popover: {
            title: '📈 핵심 임상 효능 결과 요약',
            description: '소비자가 직관적으로 이해할 수 있는 피부 개선율, 통계적 유의성, 안전성 테스트 결과가 요약되어 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#public-pdf-section',
          popover: {
            title: '📑 원본 공인 성적서 열람',
            description: '관리자가 공개 승인한 경우, 전문 시험 데이터가 포함된 원본 PDF 시험성적서를 열람할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#guide-help-btn',
          popover: {
            title: '📖 사용법 보기 버튼',
            description: '공개 페이지 확인 요령을 다시 확인할 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    }
  };

  /**
   * Check whether the tour should be automatically shown for this page
   */
  function shouldShowTour(pageKey) {
    if (!pageKey || !tourConfigs[pageKey]) return false;
    const dontShow = localStorage.getItem(STORAGE_PREFIX + pageKey);
    return dontShow !== 'true';
  }

  /**
   * Set "Don't show again" preference in localStorage
   */
  function setDontShowAgain(pageKey, value) {
    if (!pageKey) return;
    if (value) {
      localStorage.setItem(STORAGE_PREFIX + pageKey, 'true');
    } else {
      localStorage.removeItem(STORAGE_PREFIX + pageKey);
    }
  }

  /**
   * Mark tour as completed in localStorage
   */
  function markTourCompleted(pageKey) {
    if (!pageKey) return;
    localStorage.setItem(STORAGE_COMPLETED_PREFIX + pageKey, 'true');
  }

  /**
   * Show a lightweight toast notification
   */
  function showToast(message, type = 'info') {
    let container = document.getElementById('qr-toast-container');
    if (!container) {
      container = document.createElement('div');
      container.id = 'qr-toast-container';
      container.className = 'fixed bottom-5 right-5 z-[99999] flex flex-col gap-2 pointer-events-none';
      document.body.appendChild(container);
    }

    const toast = document.createElement('div');
    const bgColors = {
      info: 'bg-slate-900 text-white border border-slate-700',
      success: 'bg-emerald-900 text-emerald-100 border border-emerald-700',
      warning: 'bg-amber-900 text-amber-100 border border-amber-700'
    };
    
    toast.className = `pointer-events-auto px-4 py-3 rounded-xl shadow-2xl text-sm font-medium flex items-center gap-3 transform transition-all duration-300 translate-y-3 opacity-0 ${bgColors[type] || bgColors.info}`;
    toast.innerHTML = `
      <span class="text-base">💡</span>
      <span class="flex-1">${message}</span>
      <button class="text-slate-400 hover:text-white text-xs font-bold px-1.5 py-0.5 rounded ml-2" onclick="this.parentElement.remove()">✕</button>
    `;

    container.appendChild(toast);
    requestAnimationFrame(() => {
      toast.classList.remove('translate-y-3', 'opacity-0');
    });

    setTimeout(() => {
      toast.classList.add('opacity-0', 'translate-y-2');
      setTimeout(() => toast.remove(), 300);
    }, 4500);
  }

  /**
   * Helper to inject custom Skip and Don't Show Again controls into the active popover
   */
  function injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef) {
    const popover = document.querySelector('.driver-popover');
    if (!popover) return;

    const footer = popover.querySelector('.driver-popover-footer');
    if (!footer) return;

    let customControls = popover.querySelector('.qr-tour-custom-controls');
    if (!customControls) {
      customControls = document.createElement('div');
      customControls.className = 'qr-tour-custom-controls';
      customControls.innerHTML = `
        <div class="qr-tour-custom-bar">
          <label class="qr-tour-checkbox-label" title="선택 시 이 페이지 접속 시 자동으로 가이드가 열리지 않습니다.">
            <input type="checkbox" id="qr-tour-dont-show-checkbox" ${isDontShowCheckedRef.value ? 'checked' : ''} />
            <span>다시 보지 않기</span>
          </label>
          <button type="button" class="qr-tour-skip-btn" title="가이드를 건너뜁니다">
            건너뛰기 (Skip)
          </button>
        </div>
      `;

      footer.insertAdjacentElement('beforebegin', customControls);

      const checkbox = customControls.querySelector('#qr-tour-dont-show-checkbox');
      checkbox?.addEventListener('change', (e) => {
        isDontShowCheckedRef.value = e.target.checked;
        setDontShowAgain(pageKey, isDontShowCheckedRef.value);
      });

      const skipBtn = customControls.querySelector('.qr-tour-skip-btn');
      skipBtn?.addEventListener('click', () => {
        if (isDontShowCheckedRef.value) {
          setDontShowAgain(pageKey, true);
          showToast('다시 보지 않기가 설정되었습니다. [📖 사용법 보기] 버튼으로 언제든 다시 볼 수 있습니다.', 'info');
        } else {
          showToast('사용법 가이드를 건너뛰었습니다. 필요 시 언제든 [📖 사용법 보기]를 눌러주세요.', 'info');
        }
        driverInstance.destroy();
      });
    } else {
      const checkbox = customControls.querySelector('#qr-tour-dont-show-checkbox');
      if (checkbox) checkbox.checked = isDontShowCheckedRef.value;
    }
  }

  /**
   * Ensure a floating "사용법 보기" button exists on the page
   */
  function ensureFloatingUsageButton(pageKey) {
    if (document.getElementById('floating-usage-btn')) return;

    const fab = document.createElement('button');
    fab.id = 'floating-usage-btn';
    fab.className = 'qr-floating-usage-btn';
    fab.setAttribute('title', '화면 사용법 투어 보기');
    fab.innerHTML = `
      <span class="pulse-ping"></span>
      <svg fill="none" stroke="currentColor" viewBox="0 0 24 24">
        <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 6.253v13m0-13C10.832 5.477 9.246 5 7.5 5S4.168 5.477 3 6.253v13C4.168 18.477 5.754 18 7.5 18s3.332.477 4.5 1.253m0-13C13.168 5.477 14.754 5 16.5 5c1.747 0 3.332.477 4.5 1.253v13C19.832 18.477 18.247 18 16.5 18c-1.746 0-3.332.477-4.5 1.253" />
      </svg>
      <span>사용법 보기</span>
    `;

    fab.addEventListener('click', (e) => {
      e.preventDefault();
      startTour(pageKey, { force: true });
    });

    document.body.appendChild(fab);
  }

  /**
   * Start Driver.js tour for a specific page
   */
  function startTour(pageKey, options = {}) {
    const { force = false } = options;
    const config = tourConfigs[pageKey];
    if (!config) {
      console.warn(`[Tour] No tour configuration found for page "${pageKey}".`);
      return;
    }

    // If not forced and user selected "don't show again", skip
    if (!force && !shouldShowTour(pageKey)) {
      return;
    }

    if (typeof window.driver === 'undefined' && typeof window.driver?.js?.driver === 'undefined') {
      console.error('[Tour] Driver.js library is not loaded.');
      return;
    }

    const driverFn = window.driver?.js?.driver || window.driver?.driver || window.driver;

    // Filter out steps whose element doesn't exist on current DOM
    const validSteps = config.steps.filter(step => {
      if (!step.element) return true;
      const el = document.querySelector(step.element);
      return Boolean(el);
    });

    if (validSteps.length === 0) {
      console.warn(`[Tour] No matching elements found on DOM for page "${pageKey}".`);
      return;
    }

    const isDontShowCheckedRef = {
      value: localStorage.getItem(STORAGE_PREFIX + pageKey) === 'true'
    };

    let driverInstance;

    const driverOptions = {
      showProgress: true,
      animate: true,
      allowClose: true,
      overlayColor: 'rgba(15, 23, 42, 0.75)',
      nextBtnText: '다음 →',
      prevBtnText: '← 이전',
      doneBtnText: '완료 ✓',
      steps: validSteps,

      onHighlighted: () => {
        setTimeout(() => {
          injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef);
        }, 30);
      },

      onPopoverRender: () => {
        setTimeout(() => {
          injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef);
        }, 30);
      },

      onDestroyStarted: () => {
        if (isDontShowCheckedRef.value) {
          setDontShowAgain(pageKey, true);
        }
        markTourCompleted(pageKey);
        driverInstance.destroy();
      },

      onDestroyed: () => {
        if (isDontShowCheckedRef.value) {
          setDontShowAgain(pageKey, true);
        }
      }
    };

    driverInstance = driverFn(driverOptions);

    // Start tour
    driverInstance.drive();

    // Trigger immediate control injection on step 0
    setTimeout(() => {
      injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef);
    }, 60);
  }

  /**
   * Initialize tour on DOM ready
   */
  function initPageTour(pageKey, delay = 450) {
    const init = () => {
      ensureFloatingUsageButton(pageKey);
      setupHelpButton(pageKey);
      setTimeout(() => startTour(pageKey), delay);
    };

    if (document.readyState === 'loading') {
      document.addEventListener('DOMContentLoaded', init);
    } else {
      init();
    }
  }

  /**
   * Bind click event to all help & usage buttons
   */
  function setupHelpButton(pageKey) {
    const triggerButtons = document.querySelectorAll('#guide-help-btn, #btn-show-usage, .btn-show-usage, .btn-trigger-tour, .qr-floating-usage-btn, [data-tour-trigger]');
    triggerButtons.forEach(btn => {
      btn.addEventListener('click', (e) => {
        e.preventDefault();
        startTour(pageKey, { force: true });
      });
    });
  }

  /**
   * Reset all tour preferences (useful for testing or full reset)
   */
  function resetAllTourPreferences() {
    Object.keys(tourConfigs).forEach(pageKey => {
      localStorage.removeItem(STORAGE_PREFIX + pageKey);
      localStorage.removeItem(STORAGE_COMPLETED_PREFIX + pageKey);
    });
    showToast('모든 페이지의 가이드 투어 설정이 초기화되었습니다.', 'success');
  }

  // Export to global window object
  global.QRTourGuide = {
    configs: tourConfigs,
    startTour,
    initPageTour,
    ensureFloatingUsageButton,
    shouldShowTour,
    setDontShowAgain,
    markTourCompleted,
    resetAllTourPreferences,
    showToast
  };

})(window);
