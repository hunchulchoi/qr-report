import { expect, test } from '@playwright/test';

test.describe('SweetAlert2 toast and confirm', () => {
  test('page error and alert() use a toast instead of a native dialog', async ({ page }) => {
    const nativeDialogs: string[] = [];
    page.on('dialog', dialog => {
      nativeDialogs.push(dialog.type());
      return dialog.dismiss();
    });

    await page.goto('/tests/fixtures/notify.html');
    await expect(page.locator('.swal2-toast')).toContainText('저장에 실패했습니다.');

    await page.getByRole('button', { name: '알림' }).click();
    await expect(page.getByText('브라우저 알림 대신 토스트')).toBeVisible();
    expect(nativeDialogs).toEqual([]);
  });

  test('data-confirm uses SweetAlert2 and only submits after confirm', async ({ page }) => {
    await page.goto('/tests/fixtures/notify.html');
    await page.evaluate(() => window.Swal?.close());

    await page.getByRole('button', { name: '삭제' }).click();
    const popup = page.locator('.swal2-popup:not(.swal2-toast)');
    await expect(popup).toBeVisible();
    await expect(popup).toContainText('이 작업을 진행할까요?');
    await page.locator('.swal2-cancel').click();
    await expect(page).toHaveURL(/\/notify(?:\.html)?$/);

    await page.getByRole('button', { name: '삭제' }).click();
    await expect(page.locator('.swal2-popup:not(.swal2-toast)')).toBeVisible();
    await page.locator('.swal2-confirm').click();
    await expect(page).toHaveURL(/done=1/);
  });

  test('data-confirm remains actionable while a Driver.js tour is active', async ({ page }) => {
    await page.goto('/tests/fixtures/notify.html');
    await page.evaluate(() => {
      window.Swal?.close();
      (window as any).QRTourGuide.startTour('admin-dashboard', { force: true });
    });
    await expect(page.locator('.driver-popover')).toBeVisible();

    await page.locator('#danger-form').evaluate((form: HTMLFormElement) => form.requestSubmit());
    await expect(page.locator('.swal2-popup:not(.swal2-toast)')).toBeVisible();
    await page.locator('.swal2-confirm').click();

    await expect(page).toHaveURL(/done=1/);
  });

  test('a scheduled tour does not open over an active confirmation dialog', async ({ page }) => {
    await page.goto('/tests/fixtures/notify.html');
    await page.evaluate(() => {
      window.Swal?.close();
      setTimeout(() => (window as any).QRTourGuide.startTour('admin-dashboard', { force: true }), 50);
      document.querySelector<HTMLFormElement>('#danger-form')?.requestSubmit();
    });

    await expect(page.locator('.swal2-popup:not(.swal2-toast)')).toBeVisible();
    await page.waitForTimeout(150);
    await expect(page.locator('.driver-overlay')).toHaveCount(0);
    await page.locator('.swal2-confirm').click();
    await expect(page).toHaveURL(/done=1/);
  });
});
