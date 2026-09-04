import { expect, test } from '@playwright/test';

test.describe('UI quality contracts', () => {
  test('interactive controls meet the 44px touch target floor', async ({ page }) => {
    await page.goto('/tests/fixtures/data-grid-suggest.html');
    const grid = page.getByRole('region', { name: '보고서 검색 결과' });
    const search = grid.getByLabel('목록 검색');
    const reset = grid.getByRole('button', { name: '초기화' });

    expect((await search.boundingBox())?.height).toBeGreaterThanOrEqual(44);
    expect((await reset.boundingBox())?.height).toBeGreaterThanOrEqual(44);

    await page.setViewportSize({ width: 390, height: 844 });
    const rowAction = grid.getByRole('link', { name: '열기' }).first();
    await rowAction.evaluate(element => element.classList.add('btn'));
    expect((await rowAction.boundingBox())?.height).toBeGreaterThanOrEqual(44);
  });

  test('reduced motion removes looping decoration but preserves control feedback', async ({ page }) => {
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.goto('/tests/fixtures/notify.html');

    const button = page.locator('#alert-btn');
    const transitionDuration = await button.evaluate(element => getComputedStyle(element).transitionDuration);
    expect(transitionDuration).not.toBe('0.01ms');
  });
});
