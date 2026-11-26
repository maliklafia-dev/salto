import {spawn} from 'node:child_process';
import {existsSync} from 'node:fs';
import {join, resolve} from 'node:path';
import {fileURLToPath} from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const jar = resolve(root, 'backend/target/foa-pretrade-copilot-0.1.0-SNAPSHOT.jar');
if (!existsSync(jar)) throw new Error('Package the Java application before running browser tests.');
const java = process.env.JAVA_HOME
    ? join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java')
    : 'java';
const server = spawn(java, [
    '-jar', jar,
    `--server.port=${process.env.CONSOLE_TEST_PORT || 4179}`,
    '--server.address=127.0.0.1',
    '--market.live-enabled=false',
    '--spring.ai.anthropic.api-key=not-configured',
    '--spring.ai.mcp.server.enabled=false',
    '--copilot.audit.url=jdbc:h2:mem:console-browser-tests;DB_CLOSE_DELAY=-1',
], {stdio: 'inherit', windowsHide: true, cwd: root});
server.on('error', error => { console.error(error.message); process.exitCode = 1; });
server.on('exit', code => { process.exitCode = code || 0; });
const stop = () => { if (!server.killed) server.kill(); };
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
process.on('exit', stop);
