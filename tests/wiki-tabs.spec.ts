import { expect, test } from '@playwright/test';

test.beforeEach(async ({ page }) => {
  await page.goto('/tests/fixtures/wiki-tabs.html');
});

test('tree selections open at most five unique document tabs and activate existing tabs', async ({ page }) => {
  await page.getByRole('button', { name: 'QR 발급 전 체크리스트', exact: true }).click();
  await page.getByRole('button', { name: '고객사 문의 대응 가이드', exact: true }).click();
  await page.getByRole('button', { name: '개인정보 처리 수칙', exact: true }).click();
  await page.getByRole('button', { name: '보고서 수정·재발급 기준', exact: true }).click();

  await expect(page.getByRole('tab')).toHaveCount(5);
  await expect(page.getByRole('tabpanel', { name: '보고서 수정·재발급 기준' })).toBeVisible();

  await page.getByRole('button', { name: 'QR 발급 전 체크리스트', exact: true }).click();
  await expect(page.getByRole('tab')).toHaveCount(5);
  await expect(page.getByRole('tab', { name: 'QR 발급 전 체크리스트' })).toHaveAttribute('aria-selected', 'true');

  await page.getByRole('button', { name: '장애 발생 시 대응 절차', exact: true }).click();
  await expect(page.getByRole('tab')).toHaveCount(5);
  await expect(page.locator('#wiki-tab-status')).toContainText('최대 5개');
});

test('closing the active tab activates a neighboring document and keeps one tab open', async ({ page }) => {
  await page.getByRole('button', { name: 'QR 발급 전 체크리스트', exact: true }).click();
  await page.getByRole('button', { name: 'QR 발급 전 체크리스트 닫기' }).click();

  await expect(page.getByRole('tab', { name: '신규 보고서 등록 절차' })).toHaveAttribute('aria-selected', 'true');
  await expect(page.getByRole('tabpanel', { name: '신규 보고서 등록 절차' })).toBeVisible();

  await page.getByRole('button', { name: '신규 보고서 등록 절차 닫기' }).click();
  await expect(page.getByRole('tab')).toHaveCount(1);
  await expect(page.locator('#wiki-tab-status')).toContainText('하나 이상');
});

test('closing a background tab returns keyboard focus to the active tab', async ({ page }) => {
  await page.getByRole('button', { name: 'QR 발급 전 체크리스트', exact: true }).click();
  const backgroundClose = page.getByRole('button', { name: '신규 보고서 등록 절차 닫기' });
  await backgroundClose.focus();
  await backgroundClose.press('Enter');

  await expect(page.getByRole('tab', { name: 'QR 발급 전 체크리스트' })).toBeFocused();
  await expect(page.getByRole('tabpanel', { name: 'QR 발급 전 체크리스트' })).toBeVisible();
});

test('open tabs support Arrow, Home, and End keyboard navigation', async ({ page }) => {
  await page.getByRole('button', { name: 'QR 발급 전 체크리스트', exact: true }).click();
  await page.getByRole('button', { name: '고객사 문의 대응 가이드', exact: true }).click();

  const last = page.getByRole('tab', { name: '고객사 문의 대응 가이드' });
  await last.press('Home');
  await expect(page.getByRole('tab', { name: '신규 보고서 등록 절차' })).toBeFocused();

  await page.keyboard.press('End');
  await expect(last).toBeFocused();
  await page.keyboard.press('ArrowLeft');
  await expect(page.getByRole('tab', { name: 'QR 발급 전 체크리스트' })).toBeFocused();
  await expect(page.getByRole('tabpanel', { name: 'QR 발급 전 체크리스트' })).toBeVisible();
});
