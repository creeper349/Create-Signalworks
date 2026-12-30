"""Check the shipped generated assets without having to regenerate them."""
from collections import Counter
import gzip
import json
import math
from pathlib import Path
import re
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
DATA = ROOT / 'data/signalworks'
A = ROOT / 'assets/signalworks'


def obj(path):
    return json.loads(path.read_text(encoding='utf-8'))


def local(name, kind):
    if name.startswith('signalworks:'):
        path = A / kind / (name[12:] + ('.json' if kind == 'models' else '.png'))
        assert path.is_file(), path


def visit(obj):
    if isinstance(obj, dict):
        if 'model' in obj:
            local(obj['model'], 'models')
        for child in obj.values():
            visit(child)
    elif isinstance(obj, list):
        for child in obj:
            visit(child)


def check_model(path):
    model = obj(path)
    local(model.get('parent', ''), 'models')
    textures = model.get('textures', {})
    for name in textures.values():
        local(name, 'textures')
    axes = {'up': (0, 2), 'down': (0, 2), 'north': (0, 1),
            'south': (0, 1), 'east': (2, 1), 'west': (2, 1)}
    count = 0
    for part in model.get('elements', []):
        dimensions = [b-a for a, b in zip(part['from'], part['to'])]
        for side, face in part['faces'].items():
            w, h = [dimensions[i] for i in axes[side]]
            assert face['texture'][1:] in textures, (path, side)
            u1, v1, u2, v2 = face['uv']
            assert all(0 <= uv <= 16 for uv in face['uv']), (path, side)
            du, dv = abs(u1-u2), abs(v1-v2)
            if face.get('rotation', 0) % 180:
                du, dv = dv, du
            assert du * dv * w * h > 0 and math.isclose(du*h, dv*w, rel_tol=0.0001), (path, side, w, h, du, dv)
            count += 1
    return count


def main():
    for path in ROOT.rglob('*.json'):
        obj(path)
    en, zh = [obj(A / f'lang/{lang}.json') for lang in ('en_us', 'zh_cn')]
    assert en.keys() == zh.keys(), en.keys() ^ zh.keys()
    for key in en:
        assert en[key] and zh[key], key
        fmt = r'%(?:\d+\$)?[sd]'
        assert len(re.findall(fmt, en[key])) == len(re.findall(fmt, zh[key])), key
    scripts = ROOT.parent / 'java/com/mcdev/signalworks'
    for source in scripts.glob('*Python*.java'):
        for code in re.findall(r'throw (?:problem\(|error\([^,]+, )"([a-z0-9_]+)', source.read_text(encoding='utf-8')):
            assert 'signalworks.python.' + code in en, (source.name, code)
    states = sorted((A / 'blockstates').glob('*.json'))
    for state in states:
        visit(obj(state))
        assert (DATA / 'loot_table/blocks' / state.name).exists(), state
    items = {p.stem for p in (A / 'models/item').glob('*.json')}
    for name in items:
        assert f'item.signalworks.{name}' in zh or f'block.signalworks.{name}' in zh, name
    crafted = {obj(p)['result']['id'].split(':')[-1] for p in (DATA / 'recipe').glob('*.json')}
    legacy = {'fiber', 'wireless_lcd', 'wireless_camera', 'wireless_printer', 'wireless_controller'}
    assert items - crafted == legacy | {'printed_note', 'blueprint'}, items - crafted
    faces = sum(check_model(p) for p in (A / 'models').rglob('*.json'))
    dimensions = Counter()
    for p in (A / 'textures').rglob('*.png'):
        with Image.open(p) as image:
            if p.parent.name in ('block', 'item'):
                w, h = image.size
                assert w == h and w in (16, 32), p
                dimensions[w] += 1
            image.verify()
    scenes = list((A / 'ponder').rglob('*.nbt'))
    for scene in scenes:
        assert gzip.decompress(scene.read_bytes()).startswith(b'\x0a'), scene
    print(f'{len(states)} blocks, {len(items)} items, {len(crafted)} recipe outputs, {len(zh)} locale keys, {len(scenes)} Ponder structures')
    print(f'{faces} faces with proportional UVs; block/item PNG sizes: {dict(sorted(dimensions.items()))}')


if __name__ == '__main__':
    main()
