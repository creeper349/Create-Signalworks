"""Build the portable exhibition and visit a disposable copy using the actual mod jar."""
import argparse
import io
from collections import Counter
import zlib
from datetime import datetime
import re
from zipfile import ZipFile, ZIP_DEFLATED

from duo import ROOT, prepare, start

VERSION = re.search(r"version = '([^']+)'", (ROOT/'build.gradle').read_text(encoding='utf-8')).group(1)
TITLE = 'Signalworks ' + VERSION
BUNDLE = ROOT/'build/distributions'/f'Signalworks-Showcase-{VERSION}.zip'


def exhibit_blocks(save):
    """Count placed blocks from the live chunk palettes, including partially filled sections."""
    import nbtlib
    found = Counter()
    for path in (save/'region').glob('*.mca'):
        region = path.read_bytes()
        for i in range(0, 4096, 4):
            offset = int.from_bytes(region[i:i+3], 'big') * 4096
            if not offset:
                continue
            length = int.from_bytes(region[offset:offset+4], 'big')
            assert region[offset+4] == 2, 'Expected a deflate-compressed Java Edition world'
            blob = zlib.decompress(region[offset+5:offset+4+length])
            chunk = nbtlib.File.parse(io.BytesIO(blob))
            for section in chunk['sections']:
                data = section.get('block_states', {})
                palette = [str(state['Name']) for state in data.get('palette', [])]
                if not any(n.startswith('signalworks:') for n in palette):
                    continue
                if len(palette) == 1:
                    found[palette[0]] += 4096
                    continue
                bits = max(4, (len(palette)-1).bit_length())
                mask = (1 << bits) - 1
                per_word = 64 // bits
                words = [int(w) for w in data['data']]
                for j in range(4096):
                    index = (words[j//per_word] >> (j%per_word*bits)) & mask
                    found[palette[index]] += 1
    return {k.removeprefix('signalworks:'): v for k,v in found.items() if k.startswith('signalworks:')}


def archive(world):
    import nbtlib
    save = ROOT/'run/exhibitionQa/saves'/world
    assert save.parent == ROOT/'run/exhibitionQa/saves'
    level = nbtlib.load(save/'level.dat')['Data']
    present = exhibit_blocks(save)
    legacy = {'fiber', 'wireless_camera', 'wireless_printer', 'wireless_lcd', 'wireless_controller'}
    blocks = {p.stem for p in (ROOT/'src/main/resources/assets/signalworks/blockstates').glob('*.json')}
    assert present.keys() == blocks - legacy, (blocks - legacy) ^ present.keys()
    print('SW_EXHIBITS kinds', len(present), 'placed', sum(present.values()), 'panels', present['lcd'])
    player = level['Player']
    slots = {int(i['Slot']): i for i in player['Inventory']}
    assert [float(v) for v in player['Pos']] == [8.5, -57., 51.5]
    assert not player.get('NoGravity') and not player['abilities']['flying']
    assert [slots[i]['id'] for i in range(5)] == ['signalworks:handset', 'minecraft:written_book',
            'signalworks:access_card', 'create:wrench', 'signalworks:diagnostic_tool']
    assert len(slots[1]['components']['minecraft:written_book_content']['pages']) == 12
    phone = slots[0]['components']['minecraft:custom_data']
    mail = nbtlib.load(save/'data/signalworks_mail.dat')['data']
    terminal = next(a for a in mail['Addresses'] if list(a['Id']) == list(phone['HandsetId']))
    assert len(terminal['Pairs']) >= 31 and terminal['Inbox'] and phone['Joules'] == 600
    network = nbtlib.load(save/'data/signalworks_network.dat')['data']
    assert len(network['Fibers']) >= 85 and len(network['Conduits']) >= 192
    camera = next(p for p in network['Parts'] if p.get('Label') == 'C07 湖畔观测')
    assert camera['Radio'] and camera['Video']
    chunks = save/'data/chunks.dat'
    if chunks.is_file():
        assert not len(nbtlib.load(chunks)['data']['Forced'])
    for name in ['icon.png', 'data/simulated_devices.dat', 'data/electroenergetics_infrastructure.dat']:
        assert (save/name).stat().st_size
    BUNDLE.parent.mkdir(exist_ok=True, parents=True)
    permitted = {'data', 'region', 'entities', 'poi', 'DIM-1', 'DIM1', 'level.dat', 'icon.png'}
    with ZipFile(BUNDLE, 'w', compression=ZIP_DEFLATED, compresslevel=6) as out:
        for path in sorted(save.rglob('*')):
            rel = path.relative_to(save)
            if path.is_file() and rel.parts[0] in permitted and path.suffix in {'.png', '.dat', '.mca', '.mcc'}:
                out.write(path, TITLE+'/'+rel.as_posix())
    print('SW_EXPORT', BUNDLE, 'bytes', BUNDLE.stat().st_size, 'pairs', len(terminal['Pairs']),
          'sources', len(network['Parts']), 'fibres', len(network['Fibers']), 'cables', len(network['Conduits']), flush=True)


def play(mode, mods, plain, journeymap):
    opts = ['--no-watch-fs']
    if mode == 'compact':
        opts += ['-PguestWidth=960', '-PguestHeight=720']
    if mods:
        opts.append('-PreferenceMods='+mods)
    if journeymap:
        opts.append('-PjourneyMapTestJar='+journeymap)
    config = prepare(opts)
    suite = ROOT/'run/visitQa'/(mode+'-'+datetime.now().strftime('%Y%m%d-%H%M%S'))
    print('SW_VISIT visit', suite, flush=True)
    with ZipFile(BUNDLE) as bundle:
        bundle.extractall(suite/'saves')
    log = suite/'client.log'
    props = ['-Dsignalworks.tour='+mode, '-Dsignalworks.gallery='+TITLE]
    if not plain:
        props.append('-Dsignalworks.distribution=true')
    game = start(config, suite, 'guestQa', log, props)
    try:
        game.wait(420)
        lines = log.read_text(encoding='utf-8', errors='replace').splitlines()
        for line in lines:
            if any(s in line for s in ('SW_VISIT', 'SW_PAIR', '/ERROR]', 'Caused by:')) and 'Expected BEGIN_OBJECT' not in line:
                print(line[:320])
        if game.returncode or not any('SW_VISIT complete' in line for line in lines):
            raise SystemExit('Tour incomplete, see '+str(log))
    finally:
        if game.poll() is None:
            game.terminate()
            game.wait()


if __name__ == '__main__':
    args = argparse.ArgumentParser()
    args.add_argument('--pack', help='World name created by runExhibitionQa')
    args.add_argument('--test', help='Run an in-game tour on the extracted release')
    args.add_argument('--mods', help='Directory with dependencies')
    args.add_argument('--journeymap', help='Optional JourneyMap runtime jar')
    args.add_argument('--plain', action='store_true', help='Run with default resource packs')
    opt = args.parse_args()
    if opt.pack:
        archive(opt.pack)
    if opt.test:
        play(opt.test, opt.mods, opt.plain, opt.journeymap)
