import {expect} from '@playwright/test';

export const FUND = 'AMUNDI-EUR-ISR';
export const WORLD = 'AMUNDI-WLD-CLIMATE';
export const preferenceKey = 'foa-console-preferences-v1';
export const orders = [
    {side: 'SELL', instrument: 'TotalEnergies', amountEur: 2000000},
    {side: 'BUY', instrument: 'ASML.AS', amountEur: 2000000},
];

export async function openView(page, view, heading) {
    await page.goto(`/#/${view}`);
    await expect(page.getByRole('heading', {name: heading, exact: true})).toBeVisible();
}

export async function rangeValue(locator, value) {
    await locator.evaluate((input, next) => {
        input.value = String(next);
        input.dispatchEvent(new Event('input', {bubbles: true}));
        input.dispatchEvent(new Event('change', {bubbles: true}));
    }, value);
}

export async function scenario(page) {
    await openView(page, 'simulator', 'Simulateur pré-trade');
    await expect(page.getByRole('slider', {name: 'Taille des ordres', exact: true})).toBeVisible();
    await page.getByRole('button', {name: 'TotalEnergies → ASML, 5 M€', exact: true}).click();
    await page.getByLabel("Montant en millions d'euros").nth(0).fill('2');
    await page.getByLabel("Montant en millions d'euros").nth(1).fill('2');
}

export function board({portfolioId = FUND, price = 111.25, provider = 'demo-source', freshness = 'DEMO', name = 'Source témoin', second = 0} = {}) {
    const asOf = new Date(Date.UTC(2026, 10, 2, 10, 0, second)).toISOString();
    return {portfolioId, refreshedAt: asOf, lines: [{instrumentId: 'ASML.AS', name, price, currency: 'EUR', provider, freshness, asOf, changePct: 0.25}]};
}

export async function controlledMarket(page, initial = board()) {
    await page.route('**/api/market/quotes?*', route => route.fulfill({json: initial}));
    await page.addInitScript(() => {
        window.__marketStreams = [];
        class TestEventSource extends EventTarget {
            static CONNECTING = 0;
            static OPEN = 1;
            static CLOSED = 2;
            constructor(url) {
                super();
                this.url = url;
                this.readyState = 0;
                window.__marketStreams.push(this);
                queueMicrotask(() => this.emit('open'));
            }
            close() { this.readyState = 2; }
            emit(type, data) {
                if (this.readyState === 2) return;
                if (type === 'open') this.readyState = 1;
                if (type === 'error') this.readyState = 0;
                const event = type === 'quotes' ? new MessageEvent(type, {data: JSON.stringify(data)}) : new Event(type);
                this.dispatchEvent(event);
                this[`on${type}`]?.(event);
            }
        }
        window.EventSource = TestEventSource;
        window.__emitQuotes = value => window.__marketStreams.filter(stream => stream.readyState !== 2).forEach(stream => stream.emit('quotes', value));
        window.__disconnectMarket = () => window.__marketStreams.filter(stream => stream.readyState !== 2).forEach(stream => stream.emit('error'));
    });
}

export async function directCommandStub(page) {
    const sent = [];
    await page.route('**/api/copilot/status', route => route.fulfill({json: {llmEnabled: true, defaultPortfolioId: FUND}}));
    await page.route('**/api/chat', async route => {
        sent.push(route.request().postDataJSON());
        await route.fulfill({json: {reply: 'Résultat direct vérifié', widgets: [], trace: {
            route: 'DIRECT', modelCalls: 0, tokens: {input: 0, output: 0}, durationMillis: 5,
            capabilitiesCalled: [sent.at(-1).command?.capability], outcome: 'COMPLETED',
        }}});
    });
    return sent;
}
