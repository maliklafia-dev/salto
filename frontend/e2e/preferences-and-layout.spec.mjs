import {test, expect} from '@playwright/test';
import axe from 'axe-core';
import {controlledMarket, directCommandStub, openView, preferenceKey} from './helpers.mjs';

test('validated settings survive reload and invalid weights preserve the last valid configuration', async ({page}) => {
    await openView(page, 'settings', 'Réglages');
    await page.getByLabel('Confiance du risque', {exact: true}).selectOption('99');
    await page.getByLabel('Horizon paramétrique', {exact: true}).selectOption('10');
    await page.getByLabel('Mode du second avis', {exact: true}).selectOption('DEEP');
    await page.getByLabel('Actualisation de secours', {exact: true}).selectOption('120');
    await page.getByLabel('Poids risque quantitatif', {exact: true}).fill('40');
    await page.getByLabel('Poids actualités', {exact: true}).fill('20');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await page.reload();
    await expect(page.getByLabel('Confiance du risque', {exact: true})).toHaveValue('99');
    await expect(page.getByLabel('Horizon paramétrique', {exact: true})).toHaveValue('10');
    await expect(page.getByLabel('Mode du second avis', {exact: true})).toHaveValue('DEEP');
    await expect(page.getByLabel('Actualisation de secours', {exact: true})).toHaveValue('120');
    await expect(page.getByLabel('Poids risque quantitatif', {exact: true})).toHaveValue('40');
    const saved = await page.evaluate(key => JSON.parse(localStorage.getItem(key)), preferenceKey);
    expect(saved).toMatchObject({version: 1, risk: {confidence: 99, horizonDays: 10}, opinion: {mode: 'DEEP', weights: {quantRisk: 40, news: 20}}, refreshSeconds: 120});
    expect(JSON.stringify(saved)).not.toMatch(/opinionId|justification|managerId|apiKey|proposedOrders|conversationId/);
    await page.getByLabel('Poids risque quantitatif', {exact: true}).fill('90');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await expect(page.getByRole('alert')).toContainText(/100/);
    await page.reload();
    await expect(page.getByLabel('Poids risque quantitatif', {exact: true})).toHaveValue('40');
    await page.getByRole('button', {name: 'Réinitialiser les réglages', exact: true}).click();
    await expect(page.getByLabel('Poids risque quantitatif', {exact: true})).toHaveValue('35');
    await expect(page.getByLabel('Mode du second avis', {exact: true})).toHaveValue('FAST');
});

test('corrupt obsolete and blocked storage fall back to usable defaults', async ({page}) => {
    await openView(page, 'settings', 'Réglages');
    for (const broken of ['{not-json', JSON.stringify({version: 999, assistant: {width: -100000}, opinion: {mode: 'UNSAFE'}})]) {
        await page.evaluate(({key, value}) => localStorage.setItem(key, value), {key: preferenceKey, value: broken});
        await page.reload();
        await expect(page.getByLabel('Confiance du risque', {exact: true})).toHaveValue('95');
        await expect(page.getByLabel('Poids risque quantitatif', {exact: true})).toHaveValue('35');
    }
    await page.addInitScript(() => {
        Storage.prototype.getItem = () => { throw new DOMException('Storage blocked', 'SecurityError'); };
        Storage.prototype.setItem = () => { throw new DOMException('Storage blocked', 'SecurityError'); };
        Storage.prototype.removeItem = () => { throw new DOMException('Storage blocked', 'SecurityError'); };
    });
    await page.reload();
    await page.getByLabel('Confiance du risque', {exact: true}).selectOption('99');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await expect(page.getByLabel('Confiance du risque', {exact: true})).toHaveValue('99');
    await page.getByRole('link', {name: 'Portefeuille', exact: true}).click();
    await expect(page.getByRole('main')).toContainText('Amundi Actions Europe ISR');
});

test('source detail preferences never promote demonstration evidence to live', async ({page}) => {
    await controlledMarket(page);
    await openView(page, 'settings', 'Réglages');
    await page.getByLabel('Afficher les détails des sources', {exact: true}).uncheck();
    await page.getByLabel('Filtrer les sources', {exact: true}).selectOption('LIVE');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await page.getByRole('link', {name: 'Marchés', exact: true}).click();
    await expect(page.getByRole('main')).toContainText('DEMO');
    await expect(page.getByRole('row').filter({hasText: 'Source témoin'})).toHaveCount(0);
    await page.getByRole('link', {name: 'Réglages', exact: true}).click();
    await page.getByLabel('Filtrer les sources', {exact: true}).selectOption('ALL');
    await page.getByRole('button', {name: 'Enregistrer les réglages', exact: true}).click();
    await page.getByRole('link', {name: 'Marchés', exact: true}).click();
    await expect(page.getByRole('row').filter({hasText: 'Source témoin'})).toContainText('DEMO');
});

test('assistant hiding collapsing and keyboard resizing preserve the conversation', async ({page}) => {
    await directCommandStub(page);
    await page.goto('/');
    const hide = page.getByRole('button', {name: 'Masquer le copilote', exact: true});
    await expect(hide).toBeVisible();
    await page.getByRole('button', {name: /Exposition réelle/}).click();
    await expect(page.getByText('Résultat direct vérifié', {exact: true})).toBeVisible();
    const width = page.getByRole('slider', {name: 'Largeur du copilote', exact: true});
    const before = Number(await width.inputValue());
    await width.focus();
    await page.keyboard.press('ArrowRight');
    expect(Number(await width.inputValue())).toBeGreaterThan(before);
    await page.getByRole('button', {name: 'Réduire le copilote', exact: true}).click();
    await expect(page.getByText('Résultat direct vérifié', {exact: true})).not.toBeVisible();
    await page.getByRole('button', {name: 'Développer le copilote', exact: true}).click();
    await expect(page.getByText('Résultat direct vérifié', {exact: true})).toBeVisible();
    await hide.click();
    const restore = page.getByRole('button', {name: 'Copilote', exact: true});
    await expect(restore).toBeVisible();
    await expect(restore).toBeFocused();
    await expect(page.getByRole('complementary', {name: 'Copilote', exact: true})).not.toBeVisible();
    await restore.click();
    await expect(page.getByText('Résultat direct vérifié', {exact: true})).toBeVisible();
});

test('assistant controls and main views remain within all supported viewport widths', async ({page}) => {
    await page.goto('/');
    await expect(page.getByRole('button', {name: 'Masquer le copilote', exact: true})).toBeVisible();
    for (const width of [375, 768, 1024, 1440]) {
        await page.setViewportSize({width, height: 900});
        const restore = page.getByRole('button', {name: 'Copilote', exact: true});
        if (!await page.getByRole('button', {name: 'Masquer le copilote', exact: true}).isVisible()) await restore.click();
        await page.getByRole('button', {name: 'Masquer le copilote', exact: true}).click();
        await expect(restore).toBeVisible();
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth + 1)).toBe(true);
        await restore.click();
        await expect(page.getByLabel('Message au copilote')).toBeVisible();
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth + 1)).toBe(true);
    }
});

test('console settings and command dialog have no automated accessibility violations', async ({page}) => {
    await controlledMarket(page);
    await openView(page, 'settings', 'Réglages');
    for (const dark of [false, true]) {
        for (const view of ['settings', 'market', 'simulator']) {
            await page.goto(`/#/${view}`);
            const headings = {settings: 'Réglages', market: 'Marchés', simulator: 'Simulateur pré-trade'};
            await expect(page.getByRole('heading', {name: headings[view], exact: true})).toBeVisible();
            if (view === 'market') await expect(page.getByRole('row').filter({hasText: 'Source témoin'})).toBeVisible();
            await page.evaluate(value => document.documentElement.setAttribute('data-theme', value ? 'dark' : 'light'), dark);
            await page.evaluate(axe.source);
            const violations = await page.evaluate(async () => (await axe.run()).violations.map(item => ({id: item.id, targets: item.nodes.map(node => node.target)})));
            expect(violations, `${view}, ${dark ? 'dark' : 'light'}`).toEqual([]);
        }
    }
    await page.keyboard.press('Control+k');
    await expect(page.getByRole('dialog', {name: 'Commandes rapides', exact: true})).toBeVisible();
    await page.evaluate(axe.source);
    expect(await page.evaluate(async () => (await axe.run()).violations.map(item => item.id))).toEqual([]);
    await page.keyboard.press('Tab');
    expect(await page.getByRole('dialog', {name: 'Commandes rapides', exact: true}).evaluate(dialog => dialog.contains(document.activeElement))).toBe(true);
});
