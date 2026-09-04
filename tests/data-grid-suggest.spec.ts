import { expect, test } from '@playwright/test';

test.describe('data-grid search autocomplete', () => {
  test('lists matching table values and applies the picked suggestion', async ({ page }) => {
    await page.goto('/tests/fixtures/data-grid-suggest.html');

    const grid = page.getByRole('region', { name: '보고서 검색 결과' });
    const search = grid.getByLabel('목록 검색');
    await search.fill('보습');

    const listbox = grid.getByRole('listbox');
    await expect(listbox).toBeVisible();
    await expect(listbox.getByRole('option', { name: '제품 보습 크림' })).toBeVisible();
    await expect(listbox.getByRole('option', { name: '보고서 R-100 · 보습 크림 · 피부 자극' })).toBeVisible();
    await expect(listbox.getByRole('option', { name: /선크림/ })).toHaveCount(0);

    await listbox.getByRole('option', { name: '제품 보습 크림' }).click();
    await expect(search).toHaveValue('보습 크림');
    await expect(grid.getByText('R-100')).toBeVisible();
    await expect(grid.getByText('R-200')).not.toBeVisible();
  });

  test('matches skipped words inside a product name', async ({ page }) => {
    await page.goto('/tests/fixtures/data-grid-suggest.html');

    const grid = page.getByRole('region', { name: '보고서 검색 결과' });
    await grid.getByLabel('목록 검색').fill('라온 수분');

    await expect(grid.getByRole('cell', { name: '라온 히알루론 수분크림' })).toBeVisible();
    await expect(grid.getByRole('cell', { name: 'R-300' })).toBeVisible();
    await expect(grid.getByRole('cell', { name: '보습 크림' })).toHaveCount(0);
    await expect(grid.getByRole('listbox').getByRole('option', { name: '제품 라온 히알루론 수분크림' })).toBeVisible();
    await expect(grid.getByRole('listbox').getByRole('option', { name: '보고서 R-300 · 라온 히알루론 수분크림 · 보습력 평가' })).toBeVisible();
  });

  test('merges Lucene suggestions from the header suggest URL', async ({ page }) => {
    await page.route('**/mock-suggest**', async (route) => {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({
          suggestions: [
            {
              kind: 'PRODUCT',
              kindLabel: '제품',
              text: '보습 에센스',
              highlightedHtml: '<mark>보습</mark> 에센스',
            },
          ],
        }),
      });
    });

    await page.goto('/tests/fixtures/data-grid-suggest.html');
    const grid = page.getByRole('region', { name: '보고서 검색 결과' });
    await grid.getByLabel('목록 검색').fill('보습');

    const listbox = grid.getByRole('listbox');
    await expect(listbox.getByRole('option', { name: '제품 보습 에센스' })).toBeVisible();
    await expect(listbox.getByRole('option', { name: '제품 보습 크림' })).toBeVisible();
    await expect(listbox.getByRole('option', { name: '보고서 R-100 · 보습 크림 · 피부 자극' })).toBeVisible();
  });

  test('supports arrow-key navigation and Enter selection', async ({ page }) => {
    await page.goto('/tests/fixtures/data-grid-suggest.html');

    const grid = page.getByRole('region', { name: '보고서 검색 결과' });
    const search = grid.getByLabel('목록 검색');
    await search.fill('보습');
    await search.press('ArrowDown');

    const activeId = await search.getAttribute('aria-activedescendant');
    expect(activeId).toBeTruthy();
    await expect(page.locator(`#${activeId}`)).toHaveAttribute('aria-selected', 'true');

    await search.press('Enter');
    await expect(search).toHaveValue('보습 크림');
    await expect(grid.getByRole('listbox')).toBeHidden();
  });

  test('loads spreadsheet support only when export is requested', async ({ page }) => {
    let requested = false;
    await page.route('https://cdn.jsdelivr.net/npm/xlsx@0.18.5/dist/xlsx.full.min.js', async route => {
      requested = true;
      await route.fulfill({
        contentType: 'application/javascript',
        body: 'window.XLSX={utils:{aoa_to_sheet:()=>({}),book_new:()=>({}),book_append_sheet:()=>{}},writeFile:()=>{window.__xlsxExported=true}};',
      });
    });
    await page.goto('/tests/fixtures/data-grid-suggest.html');
    expect(requested).toBe(false);

    await page.getByRole('region', { name: '보고서 검색 결과' }).getByRole('button', { name: '엑셀 저장' }).click();
    await expect.poll(() => requested).toBe(true);
    await expect.poll(() => page.evaluate(() => (window as any).__xlsxExported)).toBe(true);
  });
});
