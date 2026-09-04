import { expect, test } from '@playwright/test';

test('tabs use arrow keys with one tab stop and activate the matching panel', async ({ page }) => {
  await page.goto('/tests/fixtures/tabs.html');
  const first = page.getByRole('tab', { name: '보고서 관리' });
  const second = page.getByRole('tab', { name: 'QR 관리' });

  await first.focus();
  await first.press('ArrowRight');

  await expect(second).toBeFocused();
  await expect(second).toHaveAttribute('aria-selected', 'true');
  await expect(first).toHaveAttribute('tabindex', '-1');
  await expect(page.getByRole('tabpanel', { name: 'QR 관리' })).toBeVisible();
});
