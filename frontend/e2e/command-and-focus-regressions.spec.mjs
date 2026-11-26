import {test, expect} from '@playwright/test';

test('every real quick action reaches its declared capabilities with a zero-model trace', async ({page}) => {
    test.setTimeout(60000);
    const expected = [
        ['look_through_exposure'],
        ['simulate_portfolio_impact', 'check_pretrade_compliance'],
        ['find_max_compliant_size'],
        ['get_mandate_cockpit'],
        ['compare_scenarios'],
        ['check_pretrade_compliance'],
        ['prepare_order_draft'],
    ];
    for (let action = 0; action < expected.length; action++) {
        await page.goto('/');
        const buttons = page.locator('#demo-list').getByRole('button');
        await expect(buttons).toHaveCount(expected.length);
        const responses = [];
        const collect = response => {
            if (response.url().endsWith('/api/chat') && response.request().method() === 'POST') responses.push(response);
        };
        page.on('response', collect);
        try {
            await buttons.nth(action).click();
            await expect.poll(() => responses.length).toBe(expected[action].length);
            const called = [];
            for (const response of responses) {
                expect(response.status(), `Quick action ${action + 1}`).toBe(200);
                const body = response.request().postDataJSON();
                expect(typeof body.message).toBe('string');
                expect(body.message.trim().length).toBeGreaterThan(0);
                called.push(body.command?.capability);
                const reply = await response.json();
                expect(reply.trace).toMatchObject({route: 'DIRECT', modelCalls: 0});
                expect(reply.widgets.filter(widget => widget.type === 'error')).toEqual([]);
            }
            expect(called).toEqual(expected[action]);
            await expect(page.locator('#send')).toBeEnabled();
            await expect(page.locator('#thread')).toContainText(/0 appel.*modèle/);
        } finally {
            page.off('response', collect);
        }
    }
});

test('mobile keyboard navigation never lands on controls obscured by the assistant', async ({page}) => {
    await page.setViewportSize({width: 375, height: 900});
    await page.goto('/');
    const panel = page.locator('#copilot');
    if (!await panel.isVisible()) await page.getByRole('button', {name: 'Copilote', exact: true}).click();
    await expect(panel).toBeVisible();
    await page.getByRole('button', {name: 'Envoyer', exact: true}).focus();
    let checked = 0;
    for (let step = 0; step < 14; step++) {
        await page.keyboard.press('Tab');
        const focused = await page.evaluate(() => {
            const active = document.activeElement;
            if (!active || active === document.body || active === document.documentElement) return null;
            const box = active.getBoundingClientRect();
            const x = box.left + box.width / 2;
            const y = box.top + box.height / 2;
            const topmost = document.elementFromPoint(x, y);
            return {
                label: active.id || active.getAttribute('aria-label') || active.textContent.trim().slice(0, 70),
                visible: box.width > 0 && box.height > 0 && x >= 0 && y >= 0 && x <= innerWidth && y <= innerHeight
                    && Boolean(topmost && (active === topmost || active.contains(topmost))),
            };
        });
        if (!focused) continue;
        checked++;
        expect(focused.visible, `Keyboard focus must be visible on ${focused.label}`).toBe(true);
    }
    expect(checked).toBeGreaterThan(5);
    await page.keyboard.press('Escape');
    await expect(panel).not.toBeVisible();
    await expect(page.getByRole('button', {name: 'Copilote', exact: true})).toBeFocused();
});
