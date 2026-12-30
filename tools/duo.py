"""Exercise the release jar with a second real NeoForge client over local TCP."""
import json
import os
from pathlib import Path
import shutil
import socket
import subprocess
import time
from datetime import datetime

ROOT = Path(__file__).resolve().parents[1]
MD = ROOT/'build/moddev'


def prepare(extra=('--no-watch-fs',)):
    wrapper = ROOT / ('gradlew.bat' if os.name == 'nt' else 'gradlew')
    subprocess.run([wrapper, '-p', ROOT, 'prepareProbes', '--offline', '--console=plain', *extra],
                   cwd=ROOT, check=True)
    return json.loads((MD/'probes.json').read_text(encoding='utf-8'))


def start(config, folder, role, log, props):
    guest = role == 'guestQa'
    folder.mkdir(exist_ok=True, parents=True)
    if guest:
        (folder/'mods').mkdir(exist_ok=True)
        shutil.copy2(config['artifact'], folder/'mods')
    options = ROOT/'run'/role/'options.txt'
    if '-Dsignalworks.distribution=true' in props:
        shutil.copy2(ROOT/'tools/exhibition-options.txt', folder/'options.txt')
    elif options.is_file() and options.parent != folder:
        shutil.copy2(options, folder)
    elif not options.is_file():
        (folder/'options.txt').write_text('lang:zh_cn\nrenderDistance:6\nsimulationDistance:5\n', encoding='utf-8')

    mod, dirs = ('swprobe', config['probe']) if guest else ('signalworks', config['main'])
    locations = os.pathsep.join(mod+'%%'+f for f in dirs)
    cp = os.pathsep.join(([] if guest else dirs[:2]) + config['cp'])
    args = [config['java'], '-Xmx4G', '-XX:ActiveProcessorCount=8', '-Dfml.modFolders='+locations,
            '@'+str(MD/(role+'RunVmArgs.txt')), '-Dfile.encoding=UTF-8', '-Duser.language=zh',
            '-Duser.country=CN', *props, '-cp', cp, 'net.neoforged.devlaunch.Main',
            '@'+str(MD/(role+'RunProgramArgs.txt'))]
    with log.open('wb') as handle:
        return subprocess.Popen(args, cwd=folder, stdout=handle, stderr=subprocess.STDOUT)


def run():
    config = prepare()
    with socket.socket() as test:
        test.bind(('127.0.0.1', 0))
        port = test.getsockname()[1]
    suite = ROOT/'run/duoQa'/datetime.now().strftime('%Y%m%d-%H%M%S')
    print('Local client test', suite, flush=True)
    roles = ['duoQa','guestQa']
    logs = [(ROOT/'build'/(name+'.log')) for name in roles]
    props = ['-Dsignalworks.labPort='+str(port), '-Dsignalworks.barrier='+str(suite)]
    games = []
    try:
        for name,log in zip(roles,logs):
            games.append(start(config, suite/name, name, log, props))
        end = time.monotonic() + 235
        while time.monotonic() < end:
            codes = [game.poll() for game in games]
            if any(code not in (0, None) for code in codes) or all(code is not None for code in codes):
                break
            time.sleep(.5)
        ok = True
        for proc, log in zip(games,logs):
            lines = log.read_text(encoding='utf-8',errors='replace').splitlines()
            for line in lines:
                if 'SW_PAIR' in line or '/ERROR]' in line and 'SoundManager' not in line or 'Caused by' in line and 'Expected BEGIN_OBJECT' not in line:
                    print(line[:280])
            ok &= proc.poll() == 0 and any('SW_PAIR verified' in line for line in lines)
        if not ok:
            raise SystemExit('Client lab incomplete. See build/duoQa.log and build/guestQa.log.')
    finally:
        for child in games:
            if child.poll() is None:
                child.terminate()
                child.wait()


if __name__ == '__main__':
    run()
