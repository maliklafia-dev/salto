import {test, expect} from '@playwright/test';
import {FUND, board, controlledMarket, openView, orders, scenario} from './helpers.mjs';

async function delayedOpinion(page, request) {
    const response = await request.post(`/api/portfolios/${FUND}/second-opinion`, {data: {orders}});
    expect(response.ok()).toBe(true);
    const payload = await response.json();
    let release;
    let calls = 0;
    const barrier = new Promise(resolve => { release = resolve; });
    await page.route('**/api/portfolios/*/second-opinion', async route => {
        calls++;
        await barrier;
        await route.fulfill({json: payload}).catch(() => {});
    });
    return {release, calls: () => calls};
}

test('finishing deterministic analysis cannot enable another opinion while one is pending', async ({page, request}) => {
    const delayed = await delayedOpinion(page, request);
    try {
        await scenario(page);
        const draft = page.getByRole('button', {name: 'Préparer le brouillon', exact: true});
        const opinion = page.getByRole('button', {name: 'Demander un second avis', exact: true});
        await expect(draft).toBeEnabled();
        await opinion.click();
        await expect.poll(delayed.calls).toBe(1);
        await expect(opinion).toBeDisabled();
        const analysisResponse = page.waitForResponse(response => response.url().endsWith('/risk-lens'));
        await page.getByRole('button', {name: 'Analyser', exact: true}).click();
        expect((await analysisResponse).ok()).toBe(true);
        await expect(draft).toBeEnabled();
        await expect(opinion).toBeDisabled();
        expect(delayed.calls()).toBe(1);
        delayed.release();
        await expect(page.getByRole('heading', {name: /Second avis/})).toBeVisible();
        await expect(opinion).toBeEnabled();
    } finally {
        delayed.release();
    }
});

test('changing orders cancels a pending opinion without leaving its loading state visible', async ({page, request}) => {
    const delayed = await delayedOpinion(page, request);
    try {
        await scenario(page);
        await expect(page.getByRole('button', {name: 'Préparer le brouillon', exact: true})).toBeEnabled();
        const opinion = page.getByRole('button', {name: 'Demander un second avis', exact: true});
        await opinion.click();
        await expect.poll(delayed.calls).toBe(1);
        await expect(page.getByText('Second avis en cours…', {exact: true})).toBeVisible();
        await page.getByLabel("Montant en millions d'euros").nth(0).fill('2.1');
        await expect(page.getByText('Second avis en cours…', {exact: true})).not.toBeVisible();
        await expect(opinion).toBeEnabled();
        delayed.release();
        await expect(page.getByRole('main')).toContainText(/périm|obsolèt|nouvel avis|scénario.*changé/i);
        await expect(page.getByLabel('Identifiant du gérant', {exact: true})).toHaveCount(0);
        expect(delayed.calls()).toBe(1);
    } finally {
        delayed.release();
    }
});

test('a malformed stream update cannot discard the valid initial quote response', async ({page}) => {
    const initial = board();
    await controlledMarket(page, initial);
    let release;
    let started = false;
    const barrier = new Promise(resolve => { release = resolve; });
    await page.route('**/api/market/quotes?*', async route => {
        started = true;
        await barrier;
        await route.fulfill({json: initial}).catch(() => {});
    });
    try {
        await openView(page, 'market', 'Marchés');
        await expect.poll(() => started).toBe(true);
        await page.evaluate(value => window.__emitQuotes(value), {...initial, lines: [null]});
        await expect(page.getByRole('main')).toContainText(/mise à jour.*illisible/i);
        release();
        const row = page.getByRole('row').filter({hasText: 'Source témoin'});
        await expect(row).toBeVisible();
        await expect(row).toContainText('111,25');
        await expect(row).toContainText('DEMO');
        await expect(page.getByText('Chargement des cours…', {exact: true})).not.toBeVisible();
    } finally {
        release();
    }
});
