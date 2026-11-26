import {test, expect} from '@playwright/test';
import {createHash} from 'node:crypto';

const suppliedLogos = new Set([
    '5963bd5aff9e59f5fc5f816e413ac84819320569e0e9e75c2eede0753a31480e',
    '602efc4abd62bc806b879ec3e40c2bdd245fd666a35b3e0fcb9df6fe5b19fd01',
]);

for (const width of [375, 1440]) {
    test(`SALTO presents an accessible supplied logo at ${width} pixels`, async ({page, request}) => {
        await page.setViewportSize({width, height: 1000});
        await page.goto('/');
        await expect(page).toHaveTitle(/SALTO/);
        const logo = page.locator('header img[alt*="SALTO"]:visible').first();
        await expect(logo).toBeVisible();
        await expect.poll(() => logo.evaluate(img => img.complete && img.naturalWidth > 0)).toBe(true);
        const source = await logo.evaluate(img => img.currentSrc);
        expect(new URL(source).origin).toBe(new URL(page.url()).origin);
        const asset = await request.get(source);
        expect(asset.ok()).toBe(true);
        expect(suppliedLogos.has(createHash('sha256').update(await asset.body()).digest('hex'))).toBe(true);
        await expect(page.locator('header')).not.toContainText(/FOA|Pre-Trade Copilot/);
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1)).toBe(true);
    });
}

test('Angular owns navigation across the eight existing views', async ({page}) => {
    await page.goto('/');
    await expect(page.locator('[ng-version]')).toHaveAttribute('ng-version', /^22\./);
    await expect(page.locator('iframe')).toHaveCount(0);
    const routes = [
        ['market', 'Marchés'], ['cockpit', 'Cockpit du mandat'],
        ['simulator', 'Simulateur pré-trade'], ['comparator', 'Comparateur de scénarios'],
        ['mandate', 'Mandat et bac à sable'], ['journal', "Journal d'audit"],
        ['settings', 'Réglages'], ['portfolio', null],
    ];
    for (const [route, heading] of routes) {
        await page.locator(`nav a[href$="#/${route}"]`).click();
        await expect(page).toHaveURL(new RegExp(`#/${route}$`));
        await expect(page.locator('[ng-version] #main h1')).toBeVisible();
        if (heading) await expect(page.getByRole('heading', {name: heading, exact: true})).toBeVisible();
    }
    await expect(page.locator('script[src*="js/main.js"]')).toHaveCount(0);
});

test('Packaged Angular views render under the restrictive same-origin policy', async ({page}) => {
    await page.addInitScript(() => {
        window.__saltoPolicyViolations = [];
        document.addEventListener('securitypolicyviolation', event => {
            window.__saltoPolicyViolations.push(`${event.violatedDirective}: ${event.blockedURI}`);
        });
    });
    const response = await page.goto('/');
    const policy = response.headers()['content-security-policy'];
    expect(policy).toBeTruthy();
    expect(policy).not.toMatch(/unsafe-inline|unsafe-eval/);
    await expect(page.locator('[ng-version]')).toBeVisible();
    for (const route of ['market', 'cockpit', 'simulator', 'comparator', 'mandate', 'journal', 'settings', 'portfolio']) {
        await page.locator(`nav a[href$="#/${route}"]`).click();
        await expect(page.locator('#main h1')).toBeVisible();
    }
    expect(await page.evaluate(() => window.__saltoPolicyViolations)).toEqual([]);
    const externalAssets = await page.evaluate(() => [...document.querySelectorAll('script[src],link[rel="stylesheet"],img[src]')]
        .map(element => element.src || element.href)
        .filter(url => new URL(url, location.href).origin !== location.origin));
    expect(externalAssets).toEqual([]);
});
