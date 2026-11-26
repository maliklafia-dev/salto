import {expect, test} from '@playwright/test';

test('fresh tablet session leaves the dashboard interactive', async ({page}) => {
    await page.setViewportSize({width: 1024, height: 850});
    await page.goto('/');
    const main = page.locator('main');
    const open = page.getByRole('button', {name: 'Copilote', exact: true});
    await expect(main.locator('h1')).toBeVisible();
    await expect(open).toHaveAttribute('aria-expanded', 'false');
    await open.click();
    await expect(page.getByRole('dialog', {name: 'Copilote'})).toBeVisible();
    await expect(page.locator('#chat-close')).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(open).toBeFocused();
    await expect(open).toHaveAttribute('aria-expanded', 'false');
    await expect(main.locator('h1')).toBeVisible();
});

const views = ['portfolio', 'market', 'cockpit', 'simulator', 'comparator', 'mandate', 'journal', 'settings'];

for (const width of [375, 768, 1024, 1440]) {
    test(`dashboard views fit their viewport and controls stay usable at ${width}px`, async ({page}) => {
        test.setTimeout(45000);
        await page.setViewportSize({width, height: 900});
        for (const view of views) {
            await page.goto(`/#/${view}`);
            await expect(page.locator('main h1').first()).toBeVisible();
            const dimensions = await page.locator('main').evaluate(main => ({
                pageOverflow: document.documentElement.scrollWidth - innerWidth,
                mainOverflow: main.scrollWidth - main.clientWidth,
            }));
            expect(dimensions.pageOverflow, view).toBeLessThanOrEqual(1);
            expect(dimensions.mainOverflow, view).toBeLessThanOrEqual(1);
        }
        if (width <= 860) {
            const sizes = await page.locator('.topbar-actions button, #fund').evaluateAll(
                controls => controls.map(control => control.getBoundingClientRect()),
            );
            for (const size of sizes) {
                expect(size.width).toBeGreaterThanOrEqual(44);
                expect(size.height).toBeGreaterThanOrEqual(44);
            }
        }
    });
}
