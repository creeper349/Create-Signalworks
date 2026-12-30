"""Run a local NeoForge test world with isolated CEE settings."""
import argparse
import datetime
import os
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
FLAGS = {
    'rotor': 'profileGrid=true',
    'heater': 'heaters=true',
    'sweep': 'sweep=true',
    'terrain': 'terrain=true',
    'factory': 'factory=true',
    **{kind: 'cabling=' + kind for kind in ('open', 'hidden', 'openbent', 'hiddenbent')},
}


def run(args):
    name = datetime.datetime.now().strftime(f'{args.case}-%Y%m%d-%H%M%S-%f')
    world = ROOT / 'run/gridLab' / name
    config = world / 'config'
    config.mkdir(parents=True)
    (world / 'server.properties').write_text('motd=Signalworks Grid Lab\n', encoding='utf-8')
    (config / 'electroenergetics-server.toml').write_text(
        f'[simulation]\nmicroTicks = {args.samples}\noptimizeGraph = {str(not args.raw).lower()}\n',
        encoding='utf-8')
    (config / 'signalworks-server.toml').write_text(
        f'adaptiveThreePhaseSampling = {str(args.adaptive).lower()}\n', encoding='utf-8')
    wrapper = 'gradlew.bat' if os.name == 'nt' else 'gradlew'
    log = ROOT / 'build' / (name + '.txt')
    log.parent.mkdir(exist_ok=True)
    print(f'{args.case}  {log}', flush=True)
    cmd = [str(ROOT / wrapper), '-p', '.', 'runGridLab', '--offline', '--console=plain',
           '-PgridCase=' + name, '-P' + FLAGS[args.case]]
    with log.open('wb') as out:
        result = subprocess.run(cmd, cwd=ROOT, stdout=out, stderr=subprocess.STDOUT)
    lines = log.read_text(encoding='utf-8', errors='replace').splitlines()
    for line in lines:
        if 'SW_' in line or 'required tests passed' in line or 'failed at' in line:
            print(line.split(']: ', 1)[-1])
    if result.returncode:
        print('\n'.join(lines[-20:]))
        sys.exit(result.returncode)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('case', choices=FLAGS)
    parser.add_argument('-s', '--samples', default=1, type=int, choices=range(1, 33))
    parser.add_argument('--adaptive', action='store_true', help='Enable dynamic three-phase sampling')
    parser.add_argument('--raw', action='store_true', help='Disable CEE graph optimization in this test world')
    parser.add_argument('-n', '--runs', type=int, default=1)
    options = parser.parse_args()
    for _ in range(options.runs):
        run(options)
