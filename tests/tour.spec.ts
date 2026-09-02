import { test, expect } from '@playwright/test';

declare global {
  interface Window {
    QRTourGuide: {
      configs: Record<string, { steps: Array<{ element?: string }> }>;
    };
  }
}

const APP_TOUR_KEYS = [
  'admin-dashboard',
  'admin-organizations',
  'admin-organization-detail',
  'admin-reports',
  'admin-report-form',
  'admin-audit',
  'client-dashboard',
  'client-reports',
  'client-report-detail',
  'public-report',
  'public-unavailable',
];

const SEARCH_TOUR_KEYS = [
  'admin-dashboard',
  'admin-organizations',
  'admin-organization-detail',
  'admin-reports',
  'admin-report-form',
  'admin-audit',
  'client-dashboard',
  'client-reports',
  'client-report-detail',
];

const PAGES = [
  { url: '/admin-dashboard.html', key: 'admin-dashboard', name: '관리자 대시보드' },
  { url: '/admin-organizations.html', key: 'admin-organizations', name: '고객사 관리' },
  { url: '/admin-reports.html', key: 'admin-reports', name: '보고서·QR 관리' },
  { url: '/admin-audit.html', key: 'admin-audit', name: '감사 로그' },
  { url: '/client-reports.html', key: 'client-reports', name: '고객사 포털' },
  { url: '/public-report.html', key: 'public-report', name: '공개 QR 검증' },
];

test.describe('Driver.js Onboarding Tour and [사용법 보기] buttons across all pages', () => {

  for (const pageInfo of PAGES) {
    test(`[${pageInfo.name}] should show Driver.js popover automatically on first visit`, async ({ page }) => {
      await page.goto(pageInfo.url);
      await page.evaluate(() => localStorage.clear());
      await page.reload();

      // Check popover is displayed
      const popover = page.locator('.driver-popover');
      await expect(popover).toBeVisible({ timeout: 5000 });

      // Check custom skip controls and checkbox
      const skipBtn = page.locator('.qr-tour-skip-btn');
      await expect(skipBtn).toBeVisible();

      const checkbox = page.locator('#qr-tour-dont-show-checkbox');
      await expect(checkbox).toBeVisible();
    });

    test(`[${pageInfo.name}] skip button should close tour`, async ({ page }) => {
      await page.goto(pageInfo.url);
      await page.evaluate(() => localStorage.clear());
      await page.reload();

      const popover = page.locator('.driver-popover');
      await expect(popover).toBeVisible({ timeout: 5000 });

      // Click Skip
      const skipBtn = page.locator('.qr-tour-skip-btn');
      await skipBtn.click();

      // Popover should disappear
      await expect(popover).not.toBeVisible();
    });

    test(`[${pageInfo.name}] 'Don't show again' persists to localStorage & [사용법 보기] button re-triggers tour`, async ({ page }) => {
      await page.goto(pageInfo.url);
      await page.evaluate(() => localStorage.clear());
      await page.reload();

      const popover = page.locator('.driver-popover');
      await expect(popover).toBeVisible({ timeout: 5000 });

      // Check "Don't show again"
      const checkbox = page.locator('#qr-tour-dont-show-checkbox');
      await checkbox.check();

      // Click Skip
      const skipBtn = page.locator('.qr-tour-skip-btn');
      await skipBtn.click();
      await expect(popover).not.toBeVisible();

      // Verify localStorage
      const storageVal = await page.evaluate((k) => localStorage.getItem('qr_tour_dont_show_' + k), pageInfo.key);
      expect(storageVal).toBe('true');

      // Reload page and verify tour does NOT open automatically
      await page.reload();
      await page.waitForTimeout(800);
      await expect(popover).not.toBeVisible();

      // Verify header "사용법 보기" button
      const headerHelpBtn = page.locator('#guide-help-btn');
      await expect(headerHelpBtn).toBeVisible();
      await expect(headerHelpBtn).toContainText('사용법 보기');
      await headerHelpBtn.click();
      await expect(popover).toBeVisible();

      // Close popover
      const closeBtn = page.locator('.driver-popover-close-btn');
      await closeBtn.click();
      await expect(popover).not.toBeVisible();

      // Verify floating "사용법 보기" button (우측 하단 플로팅 버튼)
      const floatingBtn = page.locator('#floating-usage-btn');
      await expect(floatingBtn).toBeVisible();
      await expect(floatingBtn).toContainText('사용법 보기');
      await floatingBtn.click();
      await expect(popover).toBeVisible();
    });
  }

  test('login page does not start Driver.js tour', async ({ page }) => {
    await page.goto('/index.html');
    await page.evaluate(() => localStorage.clear());
    await page.reload();
    await page.waitForTimeout(800);
    await expect(page.locator('.driver-popover')).not.toBeVisible();
    await expect(page.locator('#floating-usage-btn')).toHaveCount(0);
    await expect(page.locator('#guide-help-btn')).toHaveCount(0);
  });

  test('tour configs cover every app page including form and detail views', async ({ page }) => {
    await page.goto('/admin-dashboard.html');
    const keys = await page.evaluate(() => Object.keys(window.QRTourGuide.configs).sort());
    expect(keys).toEqual([...APP_TOUR_KEYS].sort());
  });

  test('authenticated page tours include header Korean search', async ({ page }) => {
    await page.goto('/admin-dashboard.html');
    const missingSearch = await page.evaluate((pageKeys) => {
      const configs = window.QRTourGuide.configs;
      return pageKeys.filter((key) => {
        const steps = configs[key]?.steps || [];
        return !steps.some((step) => step.element === '#global-search');
      });
    }, SEARCH_TOUR_KEYS);
    expect(missingSearch).toEqual([]);
  });

  test('form and detail tours highlight their primary actions', async ({ page }) => {
    await page.goto('/admin-dashboard.html');
    const missing = await page.evaluate(() => {
      const required = {
        'admin-organization-detail': ['#org-profile-form', '#org-user-form', '#org-logo-card'],
        'admin-report-form': ['#report-create-form', '#report-edit-form', '#file-qr-section'],
        'client-report-detail': ['#client-report-summary', '#client-download-actions'],
        'client-dashboard': ['#client-stats-grid', '#client-recent-reports'],
      };
      const gaps = [];
      for (const [key, selectors] of Object.entries(required)) {
        const elements = (window.QRTourGuide.configs[key]?.steps || []).map((step) => step.element);
        for (const selector of selectors) {
          if (!elements.includes(selector)) {
            gaps.push(`${key}:${selector}`);
          }
        }
      }
      return gaps;
    });
    expect(missing).toEqual([]);
  });
});
