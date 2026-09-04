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
  'admin-wiki',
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

  // Dashboard page: auto-shows on first visit only
  test('[관리자 대시보드] should show Driver.js popover automatically on first visit only', async ({ page }) => {
    await page.goto('/admin-dashboard.html');
    await page.evaluate(() => localStorage.clear());
    await page.reload();

    // Popover auto-opens on first visit
    const popover = page.locator('.driver-popover');
    await expect(popover).toBeVisible({ timeout: 5000 });

    const skipBtn = page.locator('.qr-tour-skip-btn');
    await expect(skipBtn).toBeVisible();

    const checkbox = page.locator('#qr-tour-dont-show-checkbox');
    await expect(checkbox).toBeVisible();

    // Clicking skip closes it and marks it completed
    await skipBtn.click();
    await expect(popover).not.toBeVisible();

    // Reloading dashboard does NOT auto-open anymore
    await page.reload();
    await page.waitForTimeout(800);
    await expect(popover).not.toBeVisible();

    // Clicking floating "사용법 보기" button re-triggers tour
    const floatingBtn = page.locator('#floating-usage-btn');
    await expect(floatingBtn).toBeVisible();
    await floatingBtn.click();
    await expect(popover).toBeVisible();

    // Close popover
    const closeBtn = page.locator('.driver-popover-close-btn');
    await closeBtn.click();
    await expect(popover).not.toBeVisible();
  });

  // Non-dashboard pages: do NOT auto-show on initial visit; only show when clicking "사용법 보기"
  const NON_DASHBOARD_PAGES = PAGES.filter(p => p.key !== 'admin-dashboard');

  for (const pageInfo of NON_DASHBOARD_PAGES) {
    test(`[${pageInfo.name}] should NOT auto-show tour on first visit, but show when clicking [사용법 보기]`, async ({ page }) => {
      await page.goto(pageInfo.url);
      await page.evaluate(() => localStorage.clear());
      await page.reload();
      await page.waitForTimeout(800);

      // Verify tour popover is NOT visible automatically
      const popover = page.locator('.driver-popover');
      await expect(popover).not.toBeVisible();

      // Header help button removed — floating only
      await expect(page.locator('#guide-help-btn')).toHaveCount(0);

      // Verify floating "사용법 보기" button works
      const floatingBtn = page.locator('#floating-usage-btn');
      await expect(floatingBtn).toBeVisible();
      await floatingBtn.click();
      await expect(popover).toBeVisible({ timeout: 5000 });

      // Click Skip inside popover
      const skipBtn = page.locator('.qr-tour-skip-btn');
      await expect(skipBtn).toBeVisible();
      await skipBtn.click();
      await expect(popover).not.toBeVisible();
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

  // Mobile suppression test: On mobile viewports (< 768px), driver.js MUST NOT auto-open or turn on
  test('[모바일 환경] should NOT auto-show driver.js tour on mobile dashboard and should not show driver popover', async ({ page }) => {
    await page.setViewportSize({ width: 375, height: 667 });
    await page.goto('/admin-dashboard.html');
    await page.evaluate(() => localStorage.clear());
    await page.reload();

    // Verify isMobileDevice is detected as true
    const isMobile = await page.evaluate(() => (window as any).QRTourGuide?.isMobileDevice());
    expect(isMobile).toBe(true);

    // Wait a bit to ensure auto-tour does not trigger
    await page.waitForTimeout(800);
    const popover = page.locator('.driver-popover');
    await expect(popover).not.toBeVisible();

    // Floating button should not be visible on mobile
    const floatingBtn = page.locator('#floating-usage-btn');
    const isFloatingVisible = await floatingBtn.isVisible().catch(() => false);
    expect(isFloatingVisible).toBe(false);

    // Header help button is removed; floating is hidden on mobile, so no tour trigger
    await expect(page.locator('#guide-help-btn')).toHaveCount(0);
    await expect(page.locator('#floating-usage-btn')).toHaveCount(0);
  });
});
