/**
 * QR Report Platform - Tour Guide System using Driver.js
 * Supports: Step-by-step guides, Skip, Don't Show Again, localStorage persistence,
 * Floating "사용법 보기" button and manual re-triggering.
 */

(function (global) {
  'use strict';

  const STORAGE_PREFIX = 'qr_tour_dont_show_';
  const STORAGE_COMPLETED_PREFIX = 'qr_tour_completed_';
  let activeDriverInstance = null;

  function step(element, title, description, side, align) {
    return {
      element,
      popover: {
        title,
        description,
        side: side || 'bottom',
        align: align || 'start'
      }
    };
  }

  const STEP_SEARCH = step(
    '#global-search',
    '보고서 빠르게 찾기',
    '보고서 번호, 제품명, 시험명, 고객사명을 입력하면 관련 후보가 먼저 보입니다. 띄어쓰기나 표현이 조금 달라도 찾기 쉽고, 결과에서 맞는 부분을 표시합니다.'
  );
  const STEP_NAV = step(
    '#global-nav',
    '현재 역할에 맞는 메뉴',
    '로그인한 사람에게 필요한 메뉴만 표시됩니다. 관리자는 전체 고객사와 보고서를, 고객사는 자기 회사의 보고서만 확인합니다.'
  );
  const STEP_HELP = step(
    '#floating-usage-btn',
    '사용법 보기',
    '오른쪽 아래 [사용법 보기]를 누르면 현재 화면의 안내를 다시 볼 수 있습니다.',
    'left',
    'center'
  );

  // Step definitions for each page
  const tourConfigs = {
    'admin-dashboard': {
      title: '관리자 첫 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#dashboard-stats-grid',
          popover: {
            title: '전체 운영 현황',
            description: '현재 사용 중인 고객사, 공개 중인 보고서, 발급된 QR, 주요 작업 기록 수를 한눈에 확인합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#quick-actions-card',
          popover: {
            title: '자주 쓰는 업무',
            description: '새 보고서를 등록하거나 고객사를 추가하는 화면으로 바로 이동합니다.',
            side: 'bottom',
            align: 'center'
          }
        },
        {
          element: '#recent-reports-section',
          popover: {
            title: '최근 등록된 보고서',
            description: '최근 등록하거나 수정한 보고서의 고객사, 제품명, 공개 상태를 확인합니다. 보고서 번호를 누르면 상세 화면으로 이동합니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#recent-audit-section',
          popover: {
            title: '최근 발급한 QR',
            description: '최근 어떤 보고서의 QR을 누가 발급했는지 확인합니다. 보고서 번호를 누르면 상세 내용과 발급 이력을 볼 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#floating-usage-btn',
          popover: {
            title: '사용법 보기',
            description: '오른쪽 아래 [사용법 보기]를 누르면 이 안내를 다시 시작합니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'admin-organizations': {
      title: '고객사 관리 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#btn-open-org-modal',
          popover: {
            title: '새 고객사 등록',
            description: '고객사 이름과 사업자등록번호를 입력해 새 고객사를 등록합니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#org-search-filter-bar',
          popover: {
            title: '고객사 찾기',
            description: '고객사 이름이나 사업자등록번호로 찾고, 현재 사용 중인지 중지된 상태인지 구분해서 볼 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#org-table-container',
          popover: {
            title: '고객사와 담당자 관리',
            description: '고객사별 보고서 수와 사용 상태를 확인합니다. 고객사 이름을 누르면 담당자 계정을 추가하거나 이용을 중지할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#floating-usage-btn',
          popover: {
            title: '사용법 보기',
            description: '오른쪽 아래 [사용법 보기]를 누르면 고객사 관리 안내를 다시 볼 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'admin-organization-detail': {
      title: '고객사 상세 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#org-logo-card',
          popover: {
            title: '고객사 로고',
            description: '고객사 전용 화면과 소비자 공개 화면에 표시할 로고를 등록합니다. 이미지 파일은 최대 2MB까지 올릴 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#org-profile-form',
          popover: {
            title: '고객사 정보',
            description: '고객사 이름과 사업자등록번호를 확인하거나 수정한 뒤 저장합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#org-user-form',
          popover: {
            title: '고객사 계정',
            description: '이 고객사의 담당자가 로그인할 수 있도록 이메일, 이름, 임시 비밀번호를 등록합니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#org-deactivate-form',
          popover: {
            title: '고객사 이용 중지',
            description: '이용을 중지하면 해당 고객사는 로그인할 수 없고 새 보고서도 배정할 수 없습니다. 이전 작업 기록은 그대로 보관됩니다.',
            side: 'top',
            align: 'start'
          }
        },
        STEP_HELP
      ]
    },

    'admin-reports': {
      title: '보고서·QR 관리 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#btn-open-report-modal',
          popover: {
            title: '새 보고서 등록',
            description: '고객사와 보고서 번호, 제품명, 시험 정보, 결과 요약을 입력하고 원본 파일을 올립니다. 등록하면 이 보고서 전용 QR이 함께 만들어집니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#report-search-filter-bar',
          popover: {
            title: '필요한 보고서 찾기',
            description: '보고서 번호, 제품명, 시험명, 고객사명으로 찾고 공개 상태별로 나누어 볼 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#report-table-container',
          popover: {
            title: '보고서 목록과 공개 상태',
            description: '검색된 이유와 맞는 문구를 결과에서 바로 확인합니다. 보고서 번호를 누르면 원본 파일과 QR을 관리할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '.search-match-kind',
          popover: {
            title: '검색된 이유 확인',
            description: '입력한 검색어가 보고서 번호, 제품명, 고객사명, 시험명 중 어디와 맞았는지 표시합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '.btn-qr-download-group',
          popover: {
            title: '제품에 사용할 QR 받기',
            description: '제품 상자나 홍보물에 사용할 QR을 일반 이미지 또는 인쇄에 적합한 형태로 내려받습니다.',
            side: 'left',
            align: 'center'
          }
        },
        {
          element: '.btn-preview-public-qr',
          popover: {
            title: '소비자 화면 미리보기',
            description: '소비자가 제품의 QR을 찍었을 때 보게 될 시험 결과 화면을 미리 확인합니다.',
            side: 'left',
            align: 'center'
          }
        },
        STEP_HELP
      ]
    },

    'admin-report-form': {
      title: '보고서 등록·수정 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#report-create-form',
          popover: {
            title: '보고서 기본 정보 입력',
            description: '고객사, 보고서 번호, 제품명, 시험명, 시험일, 결과 요약을 입력합니다. 저장하면 이 보고서 전용 QR 주소가 함께 만들어집니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#report-edit-form',
          popover: {
            title: '보고서 수정',
            description: '제품명과 시험 정보, 공개 상태를 수정합니다. 원본 공개를 허용하면 소비자가 QR 화면에서 보고서 파일도 열 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#file-qr-section',
          popover: {
            title: '원본 파일과 QR 관리',
            description: '원본 보고서 파일을 올리고 제품에 사용할 QR을 받습니다. 보고서를 수정해도 QR 주소는 유지되며 발급·다운로드 이력을 확인할 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#qr-download-group',
          popover: {
            title: 'QR 내려받기',
            description: '일반 이미지 또는 인쇄에 적합한 형태로 QR을 내려받고 소비자 화면을 미리 확인합니다.',
            side: 'top',
            align: 'start'
          }
        },
        STEP_HELP
      ]
    },

    'admin-wiki': {
      title: '업무 WIKI 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '.wiki-sidebar',
          popover: {
            title: '업무 문서 바로가기',
            description: '업무 영역별 문서 목록에서 필요한 제목을 누르면 해당 안내로 바로 이동합니다.',
            side: 'right',
            align: 'start'
          }
        },
        {
          element: '.wiki-content',
          popover: {
            title: '운영 기준 확인',
            description: '절차, 체크리스트, 처리 기준과 담당 영역을 읽고 실제 업무에 참고합니다. 이 화면은 열람 전용입니다.',
            side: 'left',
            align: 'start'
          }
        },
        STEP_HELP
      ]
    },

    'admin-audit': {
      title: '주요 작업 기록 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#audit-filter-bar',
          popover: {
            title: '필요한 작업 기록 찾기',
            description: '관리자·고객사, 작업 종류, 날짜를 선택해 필요한 기록만 확인합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#audit-table-container',
          popover: {
            title: '누가 무엇을 했는지 확인',
            description: '누가 언제 로그인하고 보고서나 QR을 열거나 수정했는지 확인합니다. 접속 위치를 확인할 수 있는 정보도 함께 남습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#btn-export-audit',
          popover: {
            title: '작업 기록 내려받기',
            description: '내부 확인이나 제출 자료로 사용할 수 있도록 작업 기록을 표 파일로 내려받습니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        {
          element: '#floating-usage-btn',
          popover: {
            title: '사용법 보기',
            description: '오른쪽 아래 [사용법 보기]를 누르면 작업 기록 안내를 다시 볼 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'client-dashboard': {
      title: '고객사 첫 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#client-welcome-banner',
          popover: {
            title: '우리 회사 전용 화면',
            description: '우리 회사에 배정된 보고서만 표시됩니다. 다른 고객사의 자료는 볼 수 없습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-stats-grid',
          popover: {
            title: '우리 회사 보고서 현황',
            description: '우리 회사에 배정된 보고서, 발급된 QR, 내려받을 수 있는 원본 파일 수를 확인합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-recent-reports',
          popover: {
            title: '최근 변경된 보고서',
            description: '최근 배정되거나 수정된 보고서를 열어 원본 파일과 QR을 받을 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        STEP_HELP
      ]
    },

    'client-reports': {
      title: '고객사 보고서 목록 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#client-welcome-banner',
          popover: {
            title: '우리 회사 보고서',
            description: '우리 회사에 발급된 보고서와 제품용 QR만 확인할 수 있습니다. 다른 고객사의 자료는 표시되지 않습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-search-bar',
          popover: {
            title: '우리 회사 보고서 찾기',
            description: '제품명, 시험명, 보고서 번호를 입력해 필요한 자료를 찾습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-reports-table',
          popover: {
            title: '보고서와 QR 목록',
            description: '시험 결과 요약과 제품용 QR을 확인합니다. 공개가 허용된 원본 파일도 열 수 있으며, 검색 결과에는 맞는 문구가 표시됩니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '.search-match-kind',
          popover: {
            title: '검색된 이유 확인',
            description: '입력한 검색어가 보고서 번호, 제품명, 시험명 중 어디와 맞았는지 표시합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '.btn-client-qr-download',
          popover: {
            title: '제품용 QR 내려받기',
            description: '제품 상자나 홍보물에 사용할 QR을 일반 이미지 또는 인쇄에 적합한 형태로 내려받습니다.',
            side: 'left',
            align: 'center'
          }
        },
        {
          element: '#floating-usage-btn',
          popover: {
            title: '사용법 보기',
            description: '오른쪽 아래 [사용법 보기]를 누르면 이 안내를 다시 볼 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'client-report-detail': {
      title: '보고서 상세 화면 안내',
      steps: [
        STEP_SEARCH,
        STEP_NAV,
        {
          element: '#client-report-summary',
          popover: {
            title: '임상시험 상세',
            description: '제품명, 시험명, 시험일, 결과 요약을 확인합니다. 우리 회사에 배정된 보고서만 열 수 있습니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#client-download-actions',
          popover: {
            title: '원본 보고서와 QR 받기',
            description: '허용된 원본 보고서와 제품용 QR을 내려받습니다. 내려받은 기록은 주요 작업 기록에 남습니다.',
            side: 'bottom',
            align: 'end'
          }
        },
        STEP_HELP
      ]
    },

    'public-report': {
      title: '소비자용 시험 결과 화면 안내',
      steps: [
        {
          element: '#public-badge-header',
          popover: {
            title: '보고서 확인 정보',
            description: '이 QR에 연결된 보고서 번호와 현재 공개 상태를 확인합니다.',
            side: 'bottom',
            align: 'center'
          }
        },
        {
          element: '#public-product-info',
          popover: {
            title: '시험 대상 제품',
            description: '시험을 진행한 제품명, 시험명, 시험 기간과 의뢰 고객사를 확인합니다.',
            side: 'bottom',
            align: 'start'
          }
        },
        {
          element: '#public-summary-card',
          popover: {
            title: '주요 시험 결과',
            description: '소비자가 이해하기 쉽도록 주요 측정 결과와 안전성 관련 내용을 요약해 보여줍니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#public-pdf-section',
          popover: {
            title: '원본 보고서 보기',
            description: '관리자가 공개를 허용한 경우에만 원본 보고서 파일을 열 수 있습니다.',
            side: 'top',
            align: 'start'
          }
        },
        {
          element: '#floating-usage-btn',
          popover: {
            title: '사용법 보기',
            description: '오른쪽 아래 [사용법 보기]를 누르면 이 화면의 확인 방법을 다시 볼 수 있습니다.',
            side: 'left',
            align: 'center'
          }
        }
      ]
    },

    'public-unavailable': {
      title: 'QR 확인 불가 안내',
      steps: [
        {
          element: '#unavailable-card',
          popover: {
            title: '이 QR은 확인할 수 없습니다',
            description: '사용이 중지되었거나 올바르지 않은 QR입니다. 제품이나 보고서에 관한 문의는 발급 기관에 해주세요.',
            side: 'bottom',
            align: 'center'
          }
        },
        STEP_HELP
      ]
    }
  };

  /**
   * Check whether the user is on a mobile device or narrow screen (< 768px)
   */
  function isMobileDevice() {
    if (typeof window === 'undefined') return false;
    const isSmallScreen = (window.innerWidth < 768) ||
      (typeof window.matchMedia === 'function' && window.matchMedia('(max-width: 767px)').matches);
    const isMobileUA = /Android|webOS|iPhone|iPad|iPod|BlackBerry|IEMobile|Opera Mini|Mobile/i.test(navigator.userAgent || '');
    return isSmallScreen || isMobileUA;
  }

  /**
   * Check whether the page is a dashboard page
   */
  function isDashboardPage(pageKey) {
    return pageKey === 'admin-dashboard' || pageKey === 'client-dashboard';
  }

  function isBlockingDialogOpen() {
    const dialog = document.querySelector('.swal2-popup:not(.swal2-toast)');
    return Boolean(dialog && window.getComputedStyle(dialog).display !== 'none');
  }

  /**
   * Check whether the tour should be automatically shown for this page.
   * As requested: Auto-show only on first visit to the dashboard on desktop.
   * On mobile devices or other pages, the tour never auto-starts.
   */
  function shouldShowTour(pageKey) {
    if (!pageKey || !tourConfigs[pageKey]) return false;
    // Never auto-show on mobile devices
    if (isMobileDevice()) {
      return false;
    }
    // Only dashboard pages auto-start the tour
    if (!isDashboardPage(pageKey)) {
      return false;
    }
    // Show only on the first visit (neither "don't show again" nor "completed" set)
    const dontShow = localStorage.getItem(STORAGE_PREFIX + pageKey);
    const completed = localStorage.getItem(STORAGE_COMPLETED_PREFIX + pageKey);
    return dontShow !== 'true' && completed !== 'true';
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
    const icon = type === 'success' ? 'success' : type === 'warning' ? 'warning' : type === 'error' ? 'error' : 'info';
    if (window.QRNotify) {
      window.QRNotify.toast(message, icon);
      return;
    }
    if (window.Swal) {
      window.Swal.fire({
        toast: true,
        position: 'top-end',
        icon,
        title: message,
        showConfirmButton: false,
        timer: 3600,
        timerProgressBar: true,
        customClass: { popup: 'qr-toast' }
      });
    }
  }

  /**
   * Helper to inject custom Skip and Don't Show Again controls into the active popover
   */
  function injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef) {
    const popover = document.querySelector('.driver-popover');
    if (!popover) return;

    const closeButton = popover.querySelector('.driver-popover-close-btn');
    if (closeButton) {
      closeButton.setAttribute('aria-label', '안내 닫기');
      closeButton.setAttribute('title', '안내 닫기');
    }

    const footer = popover.querySelector('.driver-popover-footer');
    if (!footer) return;

    let customControls = popover.querySelector('.qr-tour-custom-controls');
    if (!customControls) {
      customControls = document.createElement('div');
      customControls.className = 'qr-tour-custom-controls';
      customControls.innerHTML = `
        <div class="qr-tour-custom-bar">
          <label class="qr-tour-checkbox-label" title="선택하면 다음 방문부터 안내가 자동으로 열리지 않습니다.">
            <input type="checkbox" id="qr-tour-dont-show-checkbox" ${isDontShowCheckedRef.value ? 'checked' : ''} />
            <span>자동 안내 끄기</span>
          </label>
          <button type="button" class="qr-tour-skip-btn" title="현재 안내를 종료합니다">
            안내 건너뛰기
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
        markTourCompleted(pageKey);
        if (isDontShowCheckedRef.value) {
          setDontShowAgain(pageKey, true);
          showToast('자동 안내를 껐습니다. 오른쪽 아래 [사용법 보기]에서 언제든 다시 볼 수 있습니다.', 'info');
        } else {
          showToast('안내를 종료했습니다. 필요할 때 오른쪽 아래 [사용법 보기]를 눌러주세요.', 'info');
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
    if (isMobileDevice()) return;
    if (document.getElementById('floating-usage-btn')) return;

    const fab = document.createElement('button');
    fab.id = 'floating-usage-btn';
    fab.className = 'qr-floating-usage-btn';
    fab.setAttribute('title', '현재 화면 사용법 보기');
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

    if (isBlockingDialogOpen()) {
      return;
    }

    // Never run driver tour on mobile devices
    if (isMobileDevice()) {
      if (force) {
        showToast('화면 안내는 넓은 화면에서 확인할 수 있습니다.', 'info');
      }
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

    // Filter out steps whose element doesn't exist or is hidden on current DOM
    const validSteps = config.steps.filter(tourStep => {
      if (!tourStep.element) return true;
      const el = document.querySelector(tourStep.element);
      if (!el) return false;
      const style = window.getComputedStyle(el);
      const rect = el.getBoundingClientRect();
      return style.display !== 'none' && style.visibility !== 'hidden' && (rect.width > 0 || rect.height > 0);
    }).map(tourStep => ({
      element: tourStep.element,
      popover: tourStep.popover ? Object.assign({}, tourStep.popover) : tourStep.popover
    }));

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
      progressText: '{{current}} / {{total}}',
      animate: true,
      allowClose: true,
      overlayColor: 'rgba(15, 23, 42, 0.75)',
      nextBtnText: '다음',
      prevBtnText: '이전',
      doneBtnText: '완료',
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
        if (activeDriverInstance === driverInstance) {
          activeDriverInstance = null;
        }
        if (isDontShowCheckedRef.value) {
          setDontShowAgain(pageKey, true);
        }
      }
    };

    driverInstance = driverFn(driverOptions);
    activeDriverInstance = driverInstance;

    // Start tour
    driverInstance.drive();

    // Trigger immediate control injection on step 0
    setTimeout(() => {
      injectCustomPopoverControls(driverInstance, pageKey, isDontShowCheckedRef);
    }, 60);
  }

  function stopActiveTour() {
    if (activeDriverInstance?.isActive()) {
      activeDriverInstance.destroy();
    }
    activeDriverInstance = null;
  }

  document.addEventListener('qr:modal-opening', stopActiveTour);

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
    const triggerButtons = document.querySelectorAll('#floating-usage-btn, #btn-show-usage, .btn-show-usage, .btn-trigger-tour, .qr-floating-usage-btn, [data-tour-trigger]');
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
    showToast('모든 화면의 자동 안내 설정을 초기화했습니다.', 'success');
  }

  // Export to global window object
  global.QRTourGuide = {
    configs: tourConfigs,
    startTour,
    initPageTour,
    ensureFloatingUsageButton,
    shouldShowTour,
    isMobileDevice,
    setDontShowAgain,
    markTourCompleted,
    resetAllTourPreferences,
    stopActiveTour,
    showToast
  };

})(window);
