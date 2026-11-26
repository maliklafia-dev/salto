import {test, expect} from '@playwright/test';
import {FUND, WORLD, board, controlledMarket, directCommandStub, openView} from './helpers.mjs';

test('quotes retain exact source quality through disconnect and new streamed prices', async ({page}) => {
    await controlledMarket(page);
    await openView(page, 'market', 'Marchés');
    const row = page.getByRole('row').filter({hasText: 'Source témoin'});
    await expect(row).toContainText('demo-source');
    await expect(row).toContainText('DEMO');
    await expect(row).toContainText('111,25');
    await page.evaluate(value => window.__emitQuotes(value), board({price: 222.5, provider: 'stale-source', freshness: 'STALE', second: 1}));
    await expect(row).toContainText('222,50');
    await expect(row).toContainText('stale-source');
    await expect(row).toContainText('STALE');
    await expect(row).toContainText(/02\/11\/2026|2026-11-02/);
    await page.evaluate(() => window.__disconnectMarket());
    await expect(page.getByText(/déconnect|interromp|connexion.*indisponible/i).first()).toBeVisible();
    await expect(row).toContainText('STALE');
    await expect.poll(() => page.evaluate(() => window.__marketStreams.filter(stream => stream.readyState !== 2).length)).toBe(1);
});

test('market alerts are deduplicated bounded and obsolete subscriptions are closed', async ({page}) => {
    await controlledMarket(page);
    await openView(page, 'market', 'Marchés');
    const feed = page.getByRole('region', {name: 'Alertes de session', exact: true});
    await expect(feed).toBeVisible();
    await page.evaluate(value => { window.__emitQuotes(value); window.__emitQuotes(value); }, board({freshness: 'STALE', second: 1}));
    const firstCount = await feed.getByRole('listitem').count();
    await page.evaluate(value => window.__emitQuotes(value), board({freshness: 'STALE', second: 1}));
    await expect(feed.getByRole('listitem')).toHaveCount(firstCount);
    for (let index = 2; index < 112; index++) {
        await page.evaluate(value => window.__emitQuotes(value), board({freshness: index % 2 ? 'STALE' : 'DEMO', second: index}));
    }
    await expect.poll(() => feed.getByRole('listitem').count()).toBeLessThanOrEqual(100);
    expect(await feed.getByRole('listitem').count()).toBeGreaterThan(1);
    await page.getByRole('link', {name: 'Portefeuille', exact: true}).click();
    await expect.poll(() => page.evaluate(() => window.__marketStreams.filter(stream => stream.readyState !== 2).length)).toBe(0);
    await page.getByRole('link', {name: 'Marchés', exact: true}).click();
    await expect.poll(() => page.evaluate(() => window.__marketStreams.filter(stream => stream.readyState !== 2).length)).toBe(1);
    await page.getByLabel('Fonds', {exact: true}).selectOption(WORLD);
    await page.evaluate(value => window.__emitQuotes(value), board({name: 'Obsolete fund evidence'}));
    await expect(page.getByRole('row').filter({hasText: 'Obsolete fund evidence'})).toHaveCount(0);
    await expect.poll(() => page.evaluate(() => window.__marketStreams.filter(stream => stream.readyState !== 2).length)).toBe(1);
});

test('quick buttons send explicit commands even when a model is available', async ({page}) => {
    const sent = await directCommandStub(page);
    await page.goto('/');
    await page.getByRole('button', {name: /Exposition réelle/}).click();
    await expect.poll(() => sent.length).toBe(1);
    expect(sent[0].command).toMatchObject({capability: 'look_through_exposure', arguments: {portfolioId: FUND}});
    await expect(page.getByText(/0 appel.*modèle/)).toBeVisible();
    expect(sent.every(body => body.command?.capability)).toBe(true);
});

test('palette and number shortcuts preserve focus and ignore editable controls', async ({page}) => {
    const sent = await directCommandStub(page);
    await page.goto('/');
    const trigger = page.getByRole('button', {name: /Commandes rapides/});
    await expect(trigger).toBeVisible();
    await trigger.focus();
    await page.keyboard.press('Control+k');
    const palette = page.getByRole('dialog', {name: 'Commandes rapides', exact: true});
    await expect(palette).toBeVisible();
    await page.getByLabel('Rechercher une commande', {exact: true}).fill('Cockpit');
    await page.keyboard.press('ArrowDown');
    await page.keyboard.press('Enter');
    await expect.poll(() => sent.length).toBe(1);
    expect(sent[0].command.capability).toBe('get_mandate_cockpit');
    await expect(palette).not.toBeVisible();
    await expect(trigger).toBeFocused();
    await page.getByLabel('Message au copilote').fill('123');
    await page.keyboard.press('1');
    await expect.poll(() => sent.length).toBe(1);
    await trigger.focus();
    await page.keyboard.press('1');
    await expect.poll(() => sent.length).toBe(2);
    expect(sent[1].command.capability).toBe('look_through_exposure');
    await page.keyboard.press('Control+k');
    await page.keyboard.press('Escape');
    await expect(palette).not.toBeVisible();
    await expect(trigger).toBeFocused();
});
