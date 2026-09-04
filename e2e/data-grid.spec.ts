import { expect, test } from '@playwright/test';

function requiredEnvironment(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is required; use npm test for the disposable local harness.`);
  return value;
}

const adminEmail = requiredEnvironment('E2E_ADMIN_EMAIL');
const adminPassword = requiredEnvironment('E2E_ADMIN_PASSWORD');
const reportA = requiredEnvironment('E2E_CLIENT_A_REPORT_NUMBER');
const reportB = requiredEnvironment('E2E_CLIENT_B_REPORT_NUMBER');

test('table grids support quick search, accessible sorting, reset, and htmx refresh', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('이메일 주소').fill(adminEmail);
  await page.getByLabel('비밀번호').fill(adminPassword);
  await page.getByRole('button', { name: '로그인' }).click();
  await expect(page).toHaveURL(/\/admin$/);
  const dashboardGrid = page.getByRole('region', { name: '최근 등록된 보고서 목록' });
  await expect(dashboardGrid.getByRole('button', { name: '엑셀 저장' })).toHaveCount(0);
  await expect(dashboardGrid.getByRole('button', { name: '초기화' })).toHaveCount(0);
  await page.goto('/admin/reports');

  const grid = page.getByRole('region', { name: '보고서 검색 결과' });
  await expect(grid.getByRole('row', { name: /E2E-INACTIVE/ })).toHaveClass(/is-inactive/);
  await expect.poll(async () => {
    const row = grid.locator('tbody tr:not([hidden])').first();
    return (await row.boundingBox())?.height ?? 999;
  }).toBeLessThanOrEqual(51);
  const quickSearch = grid.getByLabel('목록 검색');
  await expect(quickSearch).toBeVisible();
  await quickSearch.fill(reportB);
  await expect(grid.locator('tbody').getByText(reportB, { exact: true })).toBeVisible();
  await expect(grid.locator('tbody').getByText(reportA, { exact: true })).not.toBeVisible();
  await expect(grid.getByRole('status')).toContainText('1건');
  const downloadPromise = page.waitForEvent('download');
  await grid.getByRole('button', { name: '엑셀 저장' }).click();
  const download = await downloadPromise;
  expect(download.suggestedFilename()).toMatch(/보고서-검색-결과\.xlsx$/);

  await grid.getByRole('button', { name: '초기화' }).click();
  await expect(grid.getByText(reportA)).toBeVisible();
  await expect(grid.locator('tbody tr:not([hidden])').nth(1)).toHaveClass(/is-striped/);
  const numberHeader = grid.getByRole('columnheader', { name: /보고서 번호/ });
  await numberHeader.getByRole('button').click();
  await expect(numberHeader).toHaveAttribute('aria-sort', 'ascending');
  await numberHeader.getByRole('button').click();
  await expect(numberHeader).toHaveAttribute('aria-sort', 'descending');

  await page.getByRole('form', { name: '보고서 검색' }).getByLabel('보고서 번호').fill(reportA);
  await page.getByRole('form', { name: '보고서 검색' }).getByRole('button', { name: '검색' }).click();
  await expect(page.getByLabel('목록 검색')).toHaveCount(1);
  await expect(page.getByRole('region', { name: '보고서 검색 결과' }).getByText(reportA)).toBeVisible();

  await page.goto('/admin/organizations');
  await expect(page.getByRole('region', { name: '고객사 목록' }).getByLabel('목록 검색')).toBeVisible();
});
