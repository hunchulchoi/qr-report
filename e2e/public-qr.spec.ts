import { expect, test } from '@playwright/test';

const publicToken = process.env.E2E_PUBLIC_TOKEN;
const inactiveToken = process.env.E2E_INACTIVE_PUBLIC_TOKEN;
const expectedReportNumber = process.env.E2E_PUBLIC_REPORT_NUMBER;
const expectsPdf = process.env.E2E_PUBLIC_PDF_ENABLED === 'true';

test.describe('public QR policy', () => {
  test.skip(!publicToken, 'Set E2E_PUBLIC_TOKEN for an active, non-sensitive QR fixture.');

  test('shows only the approved public summary and conditionally exposes the PDF link', async ({ page }) => {
    await page.goto(`/q/${publicToken}`);
    await expect(page.getByRole('main')).toBeVisible();
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex,nofollow');
    if (expectedReportNumber) {
      await expect(page.getByText(expectedReportNumber)).toBeVisible();
    }
    const pdfLink = page.getByRole('link', { name: '공인 시험성적서 원본 PDF 확인' });
    if (expectsPdf) {
      await expect(pdfLink).toHaveAttribute('href', /\/q\/[^/]+\/file$/);
    } else {
      await expect(pdfLink).toHaveCount(0);
    }
  });

  test('has no horizontal overflow at 320px', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await page.goto(`/q/${publicToken}`);
    await expect(page.getByRole('main')).toBeVisible();
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  });

  test('does not reveal inactive QR tokens', async ({ page }) => {
    test.skip(!inactiveToken, 'Set E2E_INACTIVE_PUBLIC_TOKEN to verify the inactive public route.');
    const response = await page.goto(`/q/${inactiveToken}`);
    expect(response?.status()).toBe(404);
    await expect(page.getByRole('heading', { name: '이 QR 코드는 현재 확인할 수 없습니다' })).toBeVisible();
  });
});
