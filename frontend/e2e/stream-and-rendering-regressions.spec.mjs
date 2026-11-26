import {test, expect} from '@playwright/test';
import {FUND, board, controlledMarket, openView, orders, scenario} from './helpers.mjs';

test('repeated stream errors cannot postpone fallback refresh or overlap a pending request', async ({page}) => {
    await page.clock.install({time: new Date('2026-11-02T10:00:00Z')});
    await controlledMarket(page);
    let requests = 0;
    let active = 0;
    let maximumActive = 0;
    let release;
    const barrier = new Promise(resolve => { release = resolve; });
    await page.route('**/api/market/quotes?*', async route => {
        const sequence = ++requests;
        active++;
        maximumActive = Math.max(maximumActive, active);
        try {
            if (sequence === 2) await barrier;
            await route.fulfill({json: board({price: sequence === 1 ? 111.25 : 222.5, second: sequence})}).catch(() => {});
        } finally {
            active--;
        }
    });
    const errorStorm = async () => {
        for (let step = 0; step < 6; step++) {
            await page.clock.runFor(5000);
            await page.evaluate(() => window.__disconnectMarket());
        }
    };
    try {
        await openView(page, 'market', 'Marchés');
        const row = page.getByRole('row').filter({hasText: 'Source témoin'});
        await expect(row).toContainText('111,25');
        expect(requests).toBe(1);
        await page.clock.pauseAt(new Date('2026-11-02T10:05:00Z'));
        await page.evaluate(() => window.__disconnectMarket());
        await errorStorm();
        await expect.poll(() => requests).toBe(2);
        expect(active).toBe(1);
        await errorStorm();
        expect(requests).toBe(2);
        expect(maximumActive).toBe(1);
        release();
        await expect(row).toContainText('222,50');
        await expect(page.getByRole('button', {name: 'Actualiser les cours', exact: true})).toBeEnabled();
        await errorStorm();
        await expect.poll(() => requests).toBe(3);
        expect(maximumActive).toBe(1);
        await expect(row).toContainText('DEMO');
    } finally {
        release();
    }
});

async function browserSecurityMonitor(page) {
    const pageErrors = [];
    const consoleErrors = [];
    page.on('pageerror', error => pageErrors.push(error.message));
    page.on('console', message => {
        if (message.type() === 'error') consoleErrors.push({text: message.text(), url: message.location().url});
    });
    await page.route('**/favicon.ico', route => route.fulfill({status: 204, body: ''}));
    await page.addInitScript(() => {
        window.__payloadExecuted = 0;
        window.__securityViolations = [];
        document.addEventListener('securitypolicyviolation', event => window.__securityViolations.push({
            directive: event.effectiveDirective, blocked: event.blockedURI, disposition: event.disposition,
        }));
    });
    return async () => {
        expect(await page.evaluate(() => window.__payloadExecuted)).toBe(0);
        expect(await page.evaluate(() => window.__securityViolations)).toEqual([]);
        expect(pageErrors).toEqual([]);
        expect(consoleErrors).toEqual([]);
        await expect(page.locator('[id^="payload-"]')).toHaveCount(0);
    };
}

test('global quote quality renders actual badges even when the row filter hides every quote', async ({page}) => {
    await controlledMarket(page);
    await openView(page, 'market', 'Marchés');
    const quality = page.getByText('Qualité des sources :', {exact: true}).locator('..');
    await expect(quality.getByText('DEMO', {exact: true})).toBeVisible();
    await expect(page.getByRole('main')).not.toContainText('[object HTMLSpanElement]');
    await page.getByRole('link', {name: 'Réglages', exact: true}).click();
    await page.getByLabel('Filtrer les sources', {exact: true}).selectOption('LIVE');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await page.getByRole('link', {name: 'Marchés', exact: true}).click();
    await expect(page.getByRole('row').filter({hasText: 'Source témoin'})).toHaveCount(0);
    await expect(quality.getByText('DEMO', {exact: true})).toBeVisible();
    await expect(page.getByRole('main')).not.toContainText('[object HTMLSpanElement]');
});

test('quote names and providers render markup literally without script or CSP errors', async ({page}) => {
    const checkSecurity = await browserSecurityMonitor(page);
    const name = '<img id="payload-name" src="/unexpected-image" onerror="window.__payloadExecuted++">';
    const provider = '<script id="payload-provider">window.__payloadExecuted++</script>';
    await controlledMarket(page, board({name, provider}));
    const response = await page.goto('/#/market');
    const policy = response.headers()['content-security-policy'];
    expect(policy).toBeTruthy();
    const scripts = policy.split(';').find(directive => directive.trim().startsWith('script-src '));
    expect(scripts).toContain("'self'");
    expect(scripts).not.toContain("'unsafe-inline'");
    await expect(page.getByRole('heading', {name: 'Marchés', exact: true})).toBeVisible();
    const row = page.getByRole('row').filter({hasText: name});
    await expect(row).toContainText(name);
    await expect(row).toContainText(provider);
    await expect(row).toContainText('DEMO');
    await checkSecurity();
});

test('opinion rationale and layer summaries render markup as text without execution', async ({page, request}) => {
    const checkSecurity = await browserSecurityMonitor(page);
    const response = await request.post(`/api/portfolios/${FUND}/second-opinion`, {data: {orders}});
    expect(response.ok()).toBe(true);
    const opinion = await response.json();
    const rationale = '<img id="payload-rationale" src="/unexpected-opinion-image" onerror="window.__payloadExecuted++">';
    const summary = '<script id="payload-summary">window.__payloadExecuted++</script>';
    opinion.rationale = rationale;
    opinion.layers[0].summary = summary;
    await page.route('**/api/portfolios/*/second-opinion', route => route.fulfill({json: opinion}));
    await scenario(page);
    await expect(page.getByRole('button', {name: 'Préparer le brouillon', exact: true})).toBeEnabled();
    await page.getByRole('button', {name: 'Demander un second avis', exact: true}).click();
    await expect(page.getByText(rationale, {exact: true})).toBeVisible();
    await expect(page.getByText(summary, {exact: true})).toBeVisible();
    await checkSecurity();
});
