import { expect, test, type Page } from '@playwright/test';

function requiredEnvironment(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is required; use npm test for the disposable local harness.`);
  return value;
}

const clientA = {
  email: requiredEnvironment('E2E_CLIENT_A_EMAIL'),
  password: requiredEnvironment('E2E_CLIENT_A_PASSWORD'),
  ownReportNumber: requiredEnvironment('E2E_CLIENT_A_REPORT_NUMBER'),
  otherReportId: requiredEnvironment('E2E_CLIENT_B_REPORT_ID'),
  otherReportNumber: requiredEnvironment('E2E_CLIENT_B_REPORT_NUMBER'),
};
const clientB = {
  email: requiredEnvironment('E2E_CLIENT_B_EMAIL'),
  password: requiredEnvironment('E2E_CLIENT_B_PASSWORD'),
  ownReportNumber: requiredEnvironment('E2E_CLIENT_B_REPORT_NUMBER'),
  otherReportId: requiredEnvironment('E2E_CLIENT_A_REPORT_ID'),
  otherReportNumber: requiredEnvironment('E2E_CLIENT_A_REPORT_NUMBER'),
};

async function signIn(page: Page, email: string, password: string) {
  await page.goto('/login');
  await page.getByLabel('이메일 주소').fill(email);
  await page.getByLabel('비밀번호').fill(password);
  await page.getByRole('button', { name: '로그인' }).click();
  await expect(page).toHaveURL(/\/client$/);
}

test.describe('client tenant isolation', () => {
  test('each client sees only its own report and receives no cross-tenant detail', async ({ page }) => {
    await signIn(page, clientA.email, clientA.password);
    await page.goto('/client/reports');
    await expect(page.getByRole('main')).toBeVisible();
    await expect(page.getByRole('table').getByText(clientA.ownReportNumber)).toBeVisible();
    await expect(page.getByRole('table').getByText(clientA.otherReportNumber)).toHaveCount(0);
    const deniedForA = await page.goto(`/client/reports/${clientA.otherReportId}`);
    expect(deniedForA?.status()).toBe(404);

    await page.goto('/client');
    await page.getByRole('button', { name: '로그아웃' }).click();
    await expect(page.locator('.swal2-popup')).toBeVisible();
    await page.locator('.swal2-confirm').click();
    await expect(page).toHaveURL(/\/login/);
    await signIn(page, clientB.email, clientB.password);
    await page.goto('/client/reports');
    await expect(page.getByRole('table').getByText(clientB.ownReportNumber)).toBeVisible();
    await expect(page.getByRole('table').getByText(clientB.otherReportNumber)).toHaveCount(0);
    const deniedForB = await page.goto(`/client/reports/${clientB.otherReportId}`);
    expect(deniedForB?.status()).toBe(404);
  });

  test('the 320px report list has no horizontal overflow and preserves its semantic table', async ({ page }) => {
    await signIn(page, clientA.email, clientA.password);
    await page.setViewportSize({ width: 320, height: 800 });
    await page.goto('/client/reports');
    await expect(page.getByRole('table')).toBeVisible();
    await expect(page.getByRole('table').getByText('내 보고서 검색 결과')).toBeAttached();
    await expect.poll(() => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  });
});
