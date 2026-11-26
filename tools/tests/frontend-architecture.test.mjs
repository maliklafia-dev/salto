import test from 'node:test';
import assert from 'node:assert/strict';
import {existsSync, readFileSync, readdirSync} from 'node:fs';
import {createHash} from 'node:crypto';
import {fileURLToPath} from 'node:url';
import {resolve, relative, dirname, sep} from 'node:path';
import {spawnSync} from 'node:child_process';

const root = fileURLToPath(new URL('../../', import.meta.url));
const features = ['portfolio', 'market', 'cockpit', 'simulator', 'comparator', 'mandate', 'journal', 'settings'];
const absolute = path => resolve(root, path);
function required(path) {
    assert.ok(existsSync(absolute(path)), `Missing maintained project path: ${path}`);
    return absolute(path);
}
function read(path) { return readFileSync(required(path), 'utf8'); }
function files(path) {
    return readdirSync(required(path), {recursive: true, withFileTypes: true})
        .filter(entry => entry.isFile())
        .map(entry => resolve(entry.parentPath, entry.name));
}
const portable = path => path.split(sep).join('/');

test('Application sources have distinct backend frontend tooling and documentation homes', () => {
    for (const path of ['backend/pom.xml', 'backend/src/main/java', 'backend/src/test', 'frontend/angular.json',
        'frontend/src/main.ts', 'frontend/src/app/app.routes.ts', 'frontend/e2e', 'tools', 'docs']) required(path);
    for (const path of ['src', 'tests/browser', 'target', 'node_modules', 'test-results']) {
        assert.equal(existsSync(absolute(path)), false, `Obsolete or generated root path remains visible: ${path}`);
    }
    const manifest = JSON.parse(read('package.json'));
    assert.equal(Object.keys(manifest.dependencies || {}).length, 0, 'Root package contains runtime dependencies');
    assert.equal(Object.keys(manifest.devDependencies || {}).length, 0, 'Frontend tooling dependencies belong to frontend');
});

test('Each view is an Angular component with its own template and no legacy renderer', () => {
    const main = read('frontend/src/main.ts');
    assert.match(main, /bootstrapApplication\s*\(/, 'The application must bootstrap standalone Angular');
    const routes = read('frontend/src/app/app.routes.ts');
    for (const feature of features) {
        const owned = files(`frontend/src/app/features/${feature}`);
        assert.ok(owned.some(path => path.endsWith('.html')), `${feature} needs a colocated template`);
        assert.ok(owned.filter(path => path.endsWith('.ts') && !path.endsWith('.spec.ts')).some(path => {
            const source = readFileSync(path, 'utf8');
            return /@Component\s*\(/.test(source) && /templateUrl\s*:/.test(source) && !/standalone\s*:\s*false/.test(source);
        }), `${feature} must own a standalone Angular component`);
        assert.match(routes, new RegExp(`['"]${feature}['"]`), `${feature} must remain routable`);
    }
    for (const path of files('frontend/src').filter(path => /\.(ts|html)$/.test(path) && !path.endsWith('.spec.ts'))) {
        const source = readFileSync(path, 'utf8');
        assert.doesNotMatch(source, /replaceChildren\s*\(|\[innerHTML\]|<iframe\b|createElement\s*\(/,
            `${relative(root, path)} must use Angular templates instead of the retired DOM renderer`);
        assert.doesNotMatch(source, /(?:from\s*|import\s*\()['"][^'"]*(?:resources\/static|\.workflow|\.tools|archive)/,
            `${relative(root, path)} imports local or retired implementation`);
        assert.doesNotMatch(source, /\b(?:styles|styleUrl|styleUrls)\s*:/,
            `${relative(root, path)} injects component styles instead of using external CSP-compatible CSS`);
    }
});

test('Feature private code is not imported by another feature or the lower layers', () => {
    for (const path of files('frontend/src/app').filter(path => path.endsWith('.ts') && !path.endsWith('.spec.ts'))) {
        const owner = portable(relative(absolute('frontend/src/app'), path));
        const currentFeature = owner.match(/^features\/([^/]+)\//)?.[1];
        const imports = [...readFileSync(path, 'utf8').matchAll(/(?:from\s*|import\s*\()['"]([^'"]+)['"]/g)];
        for (const [, target] of imports) {
            const imported = target.startsWith('.') ? portable(relative(absolute('frontend/src/app'), resolve(dirname(path), target))) : target;
            const importedFeature = imported.match(/(?:^|\/)features\/([^/]+)\//)?.[1];
            if (/^(core|shared)\//.test(owner)) {
                assert.ok(!importedFeature && !/(?:^|\/)layout\//.test(imported), `${owner} reverses the layer dependency through ${target}`);
            }
            if (currentFeature && importedFeature) assert.equal(importedFeature, currentFeature, `${owner} imports another feature's private code`);
        }
    }
});

test('The reproducible Angular toolchain and both original logos are maintained', () => {
    const manifest = JSON.parse(read('frontend/package.json'));
    const dependencies = {...manifest.dependencies, ...manifest.devDependencies};
    for (const dependency of ['@angular/core', '@angular/cli', '@angular/build', 'typescript', '@playwright/test']) {
        assert.match(dependencies[dependency] || '', /^\d+\.\d+\.\d+(?:-[\w.-]+)?$/, `${dependency} must have an exact version`);
    }
    const lock = JSON.parse(read('frontend/package-lock.json'));
    for (const [name, version] of Object.entries(dependencies)) {
        assert.equal(lock.packages?.['']?.dependencies?.[name] || lock.packages?.['']?.devDependencies?.[name], version,
            `${name} differs between manifest and committed lockfile`);
    }
    assert.ok(manifest.scripts?.build, 'The maintained frontend must expose its build command');
    const hashes = new Set(files('frontend/public/brand').map(path => createHash('sha256').update(readFileSync(path)).digest('hex')));
    for (const hash of ['5963bd5aff9e59f5fc5f816e413ac84819320569e0e9e75c2eede0753a31480e',
        '602efc4abd62bc806b879ec3e40c2bdd245fd666a35b3e0fcb9df6fe5b19fd01']) {
        assert.ok(hashes.has(hash), 'A supplied SALTO logo was lost or modified');
    }
});

test('Generated files stay ignored while maintained sources remain visible and committable', () => {
    required('SALTO.code-workspace');
    const ignored = ['frontend/node_modules/example/index.js', 'frontend/dist/index.html', 'backend/target/classes/example.class',
        'frontend/test-results/result.json', 'data/audit.json', '.idea/workspace.xml'];
    const maintained = ['backend/pom.xml', 'backend/src/main/java/Example.java', 'frontend/package.json', 'frontend/package-lock.json',
        'frontend/angular.json', 'frontend/src/main.ts', 'frontend/e2e/salto-migration.spec.mjs', 'tools/tests/frontend-architecture.test.mjs'];
    for (const path of [...ignored, ...maintained]) {
        const result = spawnSync('git', ['check-ignore', '--no-index', '-q', path], {cwd: root, encoding: 'utf8'});
        assert.ok(result.status === 0 || result.status === 1, result.stderr || 'Git ignore check could not execute');
        assert.equal(result.status, ignored.includes(path) ? 0 : 1, `Incorrect Git visibility: ${path}`);
    }
    const index = spawnSync('git', ['ls-files', '-z'], {cwd: root, encoding: 'utf8'});
    assert.equal(index.status, 0, index.stderr);
    const outputs = index.stdout.split('\0').filter(path => /(?:^|\/)(?:node_modules|target|dist|test-results|playwright-report)\//.test(path));
    assert.deepEqual(outputs, [], 'Generated output is tracked even though ignore rules may conceal it');
    const workspace = JSON.parse(read('SALTO.code-workspace'));
    const exclusions = workspace.settings?.['files.exclude'] || {};
    for (const name of ['node_modules', 'target', 'dist', 'test-results', '.workflow', '.idea']) {
        assert.ok(Object.entries(exclusions).some(([pattern, enabled]) => enabled === true && (pattern === name || pattern === `**/${name}`)),
            `${name} must be excluded from the supported project tree`);
    }
    for (const name of ['backend', 'frontend', 'tools', 'docs']) assert.notEqual(exclusions[name], true, `${name} hides maintained source`);
});
