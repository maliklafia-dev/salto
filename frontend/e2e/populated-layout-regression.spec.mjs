import {test, expect} from '@playwright/test';

test('a populated assistant keeps the document within the viewport while its conversation scrolls', async ({page}, testInfo) => {
    test.setTimeout(60000);
    await page.setViewportSize({width: 1440, height: 1000});
    await page.goto('/');
    const drawer = page.locator('#demo-drawer');
    const buttons = page.locator('#demo-list').getByRole('button');
    await expect(buttons).toHaveCount(7);
    for (let action = 0; action < 7; action++) {
        if (!await drawer.evaluate(details => details.open)) await drawer.locator('summary').click();
        const responses = [];
        const collect = response => {
            if (response.url().endsWith('/api/chat') && response.request().method() === 'POST') responses.push(response);
        };
        page.on('response', collect);
        try {
            await buttons.nth(action).click();
            await expect.poll(() => responses.length).toBe(action === 1 ? 2 : 1);
            for (const response of responses) {
                expect(response.status()).toBe(200);
                const reply = await response.json();
                expect(reply.trace).toMatchObject({route: 'DIRECT', modelCalls: 0});
                expect(reply.widgets.filter(widget => widget.type === 'error')).toEqual([]);
            }
            await expect(page.locator('#send')).toBeEnabled();
        } finally {
            page.off('response', collect);
        }
    }
    await page.getByRole('link', {name: 'Marchés', exact: true}).click();
    await expect(page.getByRole('heading', {name: 'Marchés', exact: true})).toBeVisible();
    const measurements = [];
    const assertBounds = async state => {
        const dimensions = await page.evaluate(() => ({
            width: innerWidth, height: innerHeight,
            documentWidth: document.documentElement.scrollWidth,
            documentHeight: document.documentElement.scrollHeight,
            threadHeight: document.querySelector('#thread').clientHeight,
            threadScrollHeight: document.querySelector('#thread').scrollHeight,
            threadOverflow: getComputedStyle(document.querySelector('#thread')).overflowY,
        }));
        measurements.push({state, ...dimensions});
        await testInfo.attach(`populated-layout-${dimensions.width}-${state}`, {body: JSON.stringify(dimensions), contentType: 'application/json'});
        expect(dimensions.documentWidth, `${state} document width at ${dimensions.width}px`).toBeLessThanOrEqual(dimensions.width + 1);
        expect(dimensions.documentHeight, `${state} document height at ${dimensions.width}px`).toBeLessThanOrEqual(dimensions.height + 1);
        if (state === 'expanded') {
            expect(dimensions.threadHeight).toBeGreaterThan(0);
            expect(dimensions.threadScrollHeight).toBeGreaterThan(dimensions.threadHeight);
            expect(['auto', 'scroll']).toContain(dimensions.threadOverflow);
        }
    };
    for (const width of [1440, 1024, 768, 375]) {
        await page.setViewportSize({width, height: 1000});
        await expect(page.getByRole('button', {name: 'Réduire le copilote', exact: true})).toBeVisible();
        await assertBounds('expanded');
        await page.getByRole('button', {name: 'Réduire le copilote', exact: true}).click();
        await expect(page.getByRole('button', {name: 'Développer le copilote', exact: true})).toBeFocused();
        await assertBounds('collapsed');
        await page.getByRole('button', {name: 'Développer le copilote', exact: true}).click();
        await expect(page.getByRole('button', {name: 'Réduire le copilote', exact: true})).toBeFocused();
    }
    expect(measurements).toHaveLength(8);
});
