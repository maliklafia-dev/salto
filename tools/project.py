"""Portable SALTO build, verification and launch from the repository root."""
from pathlib import Path
import os
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
FRONTEND = ROOT / 'frontend'
JAR = ROOT / 'backend/target/foa-pretrade-copilot-0.1.0-SNAPSHOT.jar'


def executable(name, variable=None):
    command = os.environ.get(variable, '') if variable else ''
    command = command or shutil.which(name + ('.cmd' if os.name == 'nt' and name in ('npm', 'mvn') else ''))
    if not command:
        raise SystemExit(f'{name} is required on PATH' + (f' (or set {variable}).' if variable else '.'))
    return command


def run(command, cwd=ROOT):
    result = subprocess.run(command, cwd=cwd)
    if result.returncode:
        raise SystemExit(result.returncode)


def frontend():
    run([executable('npm'), 'run', 'build'], FRONTEND)


def maven(*args):
    run([executable('mvn', 'MAVEN_CMD'), '-B', '-f', str(ROOT / 'backend/pom.xml'), *args])


def main():
    action = sys.argv[1] if len(sys.argv) == 2 else ''
    if action in ('build', 'verify'):
        frontend()
        if action == 'verify':
            run([executable('node'), '--test', 'tools/tests/frontend-architecture.test.mjs'])
            maven('clean', 'verify', '-Dsurefire.forkedProcessTimeoutInSeconds=90')
            run([executable('npm'), 'run', 'test:browser'], FRONTEND)
        else:
            maven('clean', 'package', '-DskipTests')
    elif action == 'start':
        if not JAR.is_file():
            raise SystemExit('Build SALTO first with npm run build.')
        java_home = os.environ.get('JAVA_HOME')
        java = str(Path(java_home) / 'bin' / ('java.exe' if os.name == 'nt' else 'java')) if java_home else executable('java')
        # Preserve the existing ./data/audit location independently of the caller's directory.
        run([java, '-jar', str(JAR)])
    else:
        raise SystemExit('Usage: python tools/project.py build|verify|start')


if __name__ == '__main__':
    try:
        main()
    except KeyboardInterrupt:
        raise SystemExit(130)
