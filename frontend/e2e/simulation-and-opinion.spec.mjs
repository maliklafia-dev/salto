import {test, expect} from '@playwright/test';
import {FUND, orders, rangeValue, scenario} from './helpers.mjs';

const endpoint = `/api/portfolios/${FUND}`;
const draftButton = page => page.getByRole('button', {name: 'Préparer le brouillon', exact: true});
const opinionButton = page => page.getByRole('button', {name: 'Demander un second avis', exact: true});

test('rapid order and shock sliders coalesce deterministic requests without requesting an opinion', async ({page}) => {
    const simulations = [];
    const stresses = [];
    const modelActions = [];
    page.on('request', request => {
        if (request.method() !== 'POST') return;
        if (request.url().endsWith('/simulation')) simulations.push(request.postDataJSON());
        if (request.url().endsWith('/stress-test')) stresses.push(request.postDataJSON());
        if (/\/second-opinion$|\/api\/chat$/.test(request.url())) modelActions.push(request.url());
    });
    await scenario(page);
    await expect(draftButton(page)).toBeEnabled();
    simulations.length = 0;
    stresses.length = 0;
    const orderSize = page.getByRole('slider', {name: 'Taille des ordres', exact: true});
    await rangeValue(orderSize, 110);
    await rangeValue(orderSize, 120);
    await rangeValue(orderSize, 130);
    await expect.poll(() => simulations.length).toBe(1);
    await page.waitForTimeout(350);
    expect(simulations).toHaveLength(1);
    expect(simulations[0].orders.map(order => order.amountEur)).toEqual([2600000, 2600000]);
    const shock = page.getByRole('slider', {name: 'Intensité du choc', exact: true});
    stresses.length = 0;
    await rangeValue(shock, 0.5);
    await rangeValue(shock, 1.5);
    await expect.poll(() => stresses.length).toBe(1);
    expect(stresses[0]).toMatchObject({scenario: 'EQUITIES_DOWN_20PCT', scale: 1.5});
    expect(modelActions).toEqual([]);
});

test('a delayed old simulation cannot overwrite the latest scenario result', async ({page, request}) => {
    const response = await request.post(`${endpoint}/simulation`, {data: {orders}});
    expect(response.ok()).toBe(true);
    const base = await response.json();
    let generation = 0;
    let slowStarted = false;
    await page.route('**/api/portfolios/*/simulation', async route => {
        const current = generation;
        if (current === 1) {
            slowStarted = true;
            await new Promise(resolve => setTimeout(resolve, 900));
        }
        await route.fulfill({json: {...base, trackingErrorAfterPct: current === 1 ? 12.34 : current === 2 ? 56.78 : base.trackingErrorAfterPct}}).catch(() => {});
    });
    await scenario(page);
    await expect(draftButton(page)).toBeEnabled();
    generation = 1;
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('2.1');
    await expect.poll(() => slowStarted).toBe(true);
    generation = 2;
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('2.2');
    await expect(page.getByRole('main')).toContainText('56,78');
    await page.waitForTimeout(1000);
    await expect(page.getByRole('main')).not.toContainText('12,34');
    await expect(page.getByRole('main')).toContainText('56,78');
});

test('failed recomputation marks prior results outdated and cannot authorize a draft', async ({page}) => {
    await scenario(page);
    await expect(draftButton(page)).toBeEnabled();
    await page.route('**/api/portfolios/*/simulation', route => route.fulfill({status: 503, json: {error: 'Simulation temporairement indisponible'}}));
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('2.1');
    await expect(draftButton(page)).toBeDisabled();
    await expect(page.getByRole('main')).toContainText('Simulation temporairement indisponible');
    await expect(page.getByRole('main')).toContainText(/périm|obsolèt|à recalculer/i);
});

test('a hypothetical issuer limit never authorizes real drafts or changes opinion inputs', async ({page}) => {
    const checks = [];
    let opinionRequest;
    page.on('request', request => {
        if (request.method() !== 'POST') return;
        if (request.url().endsWith('/compliance-check')) checks.push(request.postDataJSON());
        if (request.url().endsWith('/second-opinion')) opinionRequest = request.postDataJSON();
    });
    await scenario(page);
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('5');
    await page.getByLabel("Montant en millions d'euros").nth(1).fill('5');
    await rangeValue(page.getByRole('slider', {name: 'Limite émetteur hypothétique', exact: true}), 15);
    await expect.poll(() => checks.some(body => body.overrides?.issuerLimit === 15)).toBe(true);
    await expect(draftButton(page)).toBeDisabled();
    await expect(page.getByRole('main')).toContainText(/hypothétique|bac à sable/i);
    await expect(opinionButton(page)).toBeEnabled();
    await opinionButton(page).click();
    await expect.poll(() => opinionRequest).toBeTruthy();
    expect(opinionRequest).not.toHaveProperty('overrides');
    expect(opinionRequest).not.toHaveProperty('limitOverrides');
    await expect(draftButton(page)).toBeDisabled();
});

test('an explicit real opinion displays four layers and records the justified decision once', async ({page}) => {
    await scenario(page);
    await expect(draftButton(page)).toBeEnabled();
    const opinionResponse = page.waitForResponse(response => response.url().endsWith('/second-opinion') && response.request().method() === 'POST');
    await opinionButton(page).click();
    const opinion = await (await opinionResponse).json();
    expect(opinion.layers).toHaveLength(4);
    expect(opinion.trace).toMatchObject({modelCalls: 0, outcome: 'OFFLINE'});
    expect(opinion.divergence).toBe(true);
    await expect(page.getByRole('heading', {name: /Second avis/})).toBeVisible();
    await expect(page.getByRole('main')).toContainText(/Aide à la décision/i);
    await expect(page.getByRole('main')).toContainText('DEMO');
    await expect(page.getByRole('main')).toContainText(/0 appel.*modèle/);
    await page.getByLabel('Identifiant du gérant', {exact: true}).fill('BROWSER-TEST');
    await page.getByLabel('Décision', {exact: true}).selectOption('ABANDON');
    await page.getByLabel('Justification', {exact: true}).fill('Test du parcours complet avec avis sourcé.');
    const decisionResponse = page.waitForResponse(response => response.url().endsWith('/second-opinion/divergence'));
    await page.getByRole('button', {name: 'Enregistrer la décision', exact: true}).click();
    const response = await decisionResponse;
    expect(response.status()).toBe(201);
    const body = response.request().postDataJSON();
    expect(body).toMatchObject({opinionId: opinion.opinionId, managerId: 'BROWSER-TEST', proceed: false});
    expect(Object.keys(body).sort()).toEqual(['justification', 'managerId', 'opinionId', 'proceed']);
    await expect(page.getByRole('main')).toContainText(/décision enregistrée/i);
    await expect(page.getByRole('button', {name: 'Enregistrer la décision', exact: true})).toBeDisabled();
});

test('opinion errors permit retry but changed orders invalidate its decision reference', async ({page}) => {
    await scenario(page);
    await expect(draftButton(page)).toBeEnabled();
    await opinionButton(page).click();
    await expect(page.getByLabel('Identifiant du gérant', {exact: true})).toBeVisible();
    await page.getByLabel('Identifiant du gérant', {exact: true}).fill('BROWSER-RETRY');
    await page.getByLabel('Décision', {exact: true}).selectOption('ABANDON');
    await page.getByLabel('Justification', {exact: true}).fill('Conserver cette justification pendant un échec temporaire.');
    let attempts = 0;
    await page.route('**/second-opinion/divergence', async route => {
        attempts++;
        await route.fulfill({status: 503, json: {error: 'Audit temporairement indisponible'}});
    });
    const submit = page.getByRole('button', {name: 'Enregistrer la décision', exact: true});
    await submit.click();
    await expect(page.getByRole('main')).toContainText('Audit temporairement indisponible');
    await expect(submit).toBeEnabled();
    await expect(page.getByLabel('Justification', {exact: true})).toHaveValue('Conserver cette justification pendant un échec temporaire.');
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('2.1');
    await expect(submit).toBeDisabled();
    expect(attempts).toBe(1);
    await expect(page.getByRole('main')).toContainText(/périm|obsolèt|nouvel avis|scénario.*changé/i);
});
