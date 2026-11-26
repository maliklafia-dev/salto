import {defineConfig} from '@playwright/test';

const port = Number(process.env.CONSOLE_TEST_PORT || 4179);

export default defineConfig({
    testDir: './e2e',
    testMatch: '**/*.spec.mjs',
    timeout: 20000,
    expect: {timeout: 2000},
    fullyParallel: false,
    workers: 1,
    retries: 0,
    reporter: [['list'], ['json', {outputFile: 'test-results/browser-results.json'}]],
    use: {
        baseURL: `http://127.0.0.1:${port}`,
        channel: process.env.PLAYWRIGHT_CHANNEL || undefined,
        viewport: {width: 1440, height: 1000},
        locale: 'fr-FR',
        colorScheme: 'light',
        actionTimeout: 3000,
        trace: 'retain-on-failure',
        screenshot: 'only-on-failure',
    },
    webServer: {
        command: 'node e2e/server.mjs',
        url: `http://127.0.0.1:${port}/api/copilot/status`,
        timeout: 60000,
        reuseExistingServer: false,
        stdout: 'ignore',
        stderr: 'pipe',
    },
});
