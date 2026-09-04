import { expect, test } from '@playwright/test';

function requiredEnvironment(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is required; use npm test for the disposable local harness.`);
  return value;
}

const publicToken = requiredEnvironment('E2E_PUBLIC_TOKEN');
const inactiveToken = requiredEnvironment('E2E_INACTIVE_PUBLIC_TOKEN');
const expectedReportNumber = requiredEnvironment('E2E_PUBLIC_REPORT_NUMBER');
const expectsPdf = requiredEnvironment('E2E_PUBLIC_PDF_ENABLED') === 'true';

test.describe('public QR policy', () => {
  test('shows only the approved public summary and conditionally exposes the PDF link', async ({ page }) => {
    await page.goto(`/q/${publicToken}`);
    await expect(page.getByRole('main')).toBeVisible();
    await page.getByRole('link', { name: '접속하기' }).click();
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expect(page.locator('meta[name="robots"]')).toHaveAttribute('content', 'noindex,nofollow');
    await expect(page.locator('#public-product-info dd').getByText(expectedReportNumber, { exact: true })).toBeVisible();
    const pdfLink = page.getByRole('link', { name: 'PDF 다운로드' });
    if (expectsPdf) {
      await expect(pdfLink).toHaveAttribute('href', /\/q\/[^/]+\/file$/);
    } else {
      await expect(pdfLink).toHaveCount(0);
    }
  });

  test('has no horizontal overflow at 320px', async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 800 });
    await page.goto(`/q/${publicToken}`);
    await page.getByRole('link', { name: '접속하기' }).click();
    await expect(page.getByRole('main')).toBeVisible();
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  });

  test('does not reveal inactive QR tokens', async ({ page }) => {
    const response = await page.goto(`/q/${inactiveToken}`);
    expect(response?.status()).toBe(404);
    await expect(page.getByRole('heading', { name: '이 QR 코드는 현재 확인할 수 없습니다' })).toBeVisible();
  });
});
