import { expect, test } from '@playwright/test';

function requiredEnvironment(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is required; use npm test for the disposable local harness.`);
  return value;
}

const baseUrl = requiredEnvironment('E2E_BASE_URL');
const adminEmail = requiredEnvironment('E2E_ADMIN_EMAIL');
const adminPassword = requiredEnvironment('E2E_ADMIN_PASSWORD');
const createdClientPassword = requiredEnvironment('E2E_CREATED_CLIENT_PASSWORD');

test.describe('administrator report journey', () => {
  test('creates a customer and report, uploads a PDF, issues a QR, and downloads it', async ({ page }) => {
    test.setTimeout(90_000);
    const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    const organizationName = `E2E customer ${suffix}`;
    const clientEmail = `client-${suffix}@example.test`;
    const reportNumber = `E2E-${suffix}`;

    await page.goto('/login');
    await page.getByLabel('이메일 주소').fill(adminEmail!);
    await page.getByLabel('비밀번호').fill(adminPassword!);
    await page.getByRole('button', { name: '로그인' }).click();
    await expect(page).toHaveURL(/\/admin$/);

    await page.goto('/admin/organizations');
    await page.getByLabel('고객사명').fill(organizationName);
    await page.getByRole('button', { name: '고객사 추가' }).click();
    await expect(page.getByRole('row', { name: new RegExp(organizationName) })).toBeVisible();
    await page.getByRole('row', { name: new RegExp(organizationName) }).getByRole('link', { name: '열기' }).click();
    await page.getByLabel('로고 이미지').setInputFiles({
      name: 'logo.png',
      mimeType: 'image/png',
      buffer: Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=', 'base64'),
    });
    await page.getByRole('button', { name: '로고 업로드' }).click();
    await expect(page.getByRole('img', { name: `${organizationName} 로고` })).toBeVisible();
    await page.getByLabel('이메일').fill(clientEmail);
    await page.getByLabel('이름').fill('E2E client');
    await page.getByLabel('비밀번호').fill(createdClientPassword);
    await page.getByRole('button', { name: '계정 추가' }).click();
    await expect(page.getByText(clientEmail)).toBeVisible();

    await page.goto('/admin/reports/new');
    await page.getByLabel('고객사').selectOption({ label: organizationName });
    await page.getByLabel('보고서 번호').fill(reportNumber);
    await page.getByLabel('제품명').fill('E2E product');
    await page.getByLabel('시험명').fill('E2E safety test');
    await page.getByLabel('시험일').fill('2026-08-28');
    await page.getByLabel('결과 요약').fill('E2E public summary');
    await page.getByLabel('공개 PDF').check();
    await page.getByRole('button', { name: '등록' }).click();
    await expect(page).toHaveURL(/\/admin\/reports\/[0-9a-f-]{36}$/i);
    await page.getByRole('tab', { name: 'QR·열람 관리' }).click();
    await expect(page.getByRole('link', { name: '공개 QR 확인' })).toBeVisible();
    await page.getByRole('tab', { name: '보고서 관리', exact: true }).click();

    await page.getByLabel('PDF 파일').setInputFiles({
      name: 'report.pdf',
      mimeType: 'application/pdf',
      buffer: Buffer.from('%PDF-1.7\nE2E sample PDF'),
    });
    await page.getByRole('button', { name: 'PDF 업로드' }).click();
    await expect(page.getByRole('link', { name: '다운로드', exact: true })).toBeVisible();
    await page.getByRole('tab', { name: 'QR·열람 관리' }).click();
    await page.getByRole('button', { name: /QR (재)?발급/ }).click();
    await page.getByRole('tab', { name: 'QR·열람 관리' }).click();
    const publicQr = page.getByRole('link', { name: '공개 QR 확인' });
    await expect(publicQr).toBeVisible();
    await expect(publicQr).toHaveAttribute('href', /\/q\//);
    const publicQrPath = await publicQr.getAttribute('href');
    expect(new URL(publicQrPath!, baseUrl).origin).toBe(new URL(baseUrl).origin);

    const downloadPromise = page.waitForEvent('download');
    await page.getByRole('link', { name: 'QR PNG 다운로드' }).click();
    expect((await downloadPromise).suggestedFilename()).toBe('report-qr.png');
    await page.reload();
    await page.getByRole('tab', { name: 'QR·열람 관리' }).click();
    await expect(page.getByRole('link', { name: 'QR PNG 다운로드' })).toBeVisible();
    await page.goto(publicQrPath!);
    await page.getByRole('link', { name: '접속하기' }).click();
    await expect(page.getByRole('img', { name: `${organizationName} 로고` })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'E2E product' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'PDF 다운로드' })).toBeVisible();
  });

  test('keeps the authenticated admin workflow usable by keyboard at desktop and 320px', async ({ page }) => {
    await page.goto('/login');
    await page.getByLabel('이메일 주소').fill(adminEmail!);
    await page.getByLabel('비밀번호').fill(adminPassword!);
    await page.getByRole('button', { name: '로그인' }).click();
    await page.goto('/admin/reports');

    await expect(page.getByRole('banner')).toBeVisible();
    await expect(page.getByRole('navigation', { name: '메인 메뉴' })).toBeVisible();
    await expect(page.getByRole('main')).toBeVisible();
    await expect(page.getByRole('table').getByText('보고서 검색 결과')).toBeAttached();
    await expect(page.getByRole('form')).toBeVisible();
    await page.keyboard.press('Tab');
    const skipLink = page.getByRole('link', { name: '본문으로 바로가기' });
    await expect(skipLink).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('main')).toBeFocused();

    await page.setViewportSize({ width: 320, height: 800 });
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
    await expect(page.getByRole('table')).toBeVisible();
    await expect(page.getByRole('form')).toBeVisible();
  });
});
