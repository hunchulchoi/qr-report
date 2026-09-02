import { test, expect } from '@playwright/test';

const PAGES = [
  { url: '/index.html', key: 'login', name: '로그인' },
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
});
