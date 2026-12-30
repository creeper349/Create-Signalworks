import json
from pixel_materials import materials, DENSITY, BASE
from pixel_items import items
from fixtures import fixtures
from utility import utility, cee_pack
SPECIAL = []
from pathlib import Path

from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = ROOT / 'assets/signalworks'
DATA = ROOT / 'data/signalworks'
FAMILIES = {
    'data_rack': 'data_rack',
    'sensor': 'sensor', 'logic_unit': 'logic_unit', 'card_reader': 'card_reader', 'smart_light': 'smart_light',
    'robot_dock': 'robot_dock',
    'electric_furnace': 'electric_furnace', 'furnace_array': 'furnace_array',
    'base_station': 'station', 'computer': 'computer', 'charger': 'charger',
    'camera': 'camera', 'wireless_camera': 'camera',
    'redstone_controller': 'relay', 'wireless_controller': 'relay',
    'printer': 'printer', 'wireless_printer': 'printer',
    'fiber_switch': 'switch', 'core_switch': 'core_switch', 'base_station_medium': 'station_medium', 'base_station_long': 'station_long',
    'lcd': 'lcd', 'wireless_lcd': 'lcd', 'ptz_camera': 'ptz', 'turret': 'turret', 'speaker': 'speaker',
}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def png(path, image):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, compress_level=0)


DIRECTIONS = ('north', 'east', 'south', 'west', 'up', 'down')
MATERIAL_SLOTS = {*BASE, 'metal', 'mount', 'strut', 'vents', 'core', 'sheath', 'ports'}
FACE_AXES = ((0, 1), (2, 1), (0, 1), (2, 1), (0, 2), (0, 2))


def element(bounds, surface='shell', **faces):
    dimensions = [bounds[axis + 3] - bounds[axis] for axis in range(3)]
    mapped = {}
    for face, (horizontal, vertical) in zip(DIRECTIONS, FACE_AXES):
        texture = faces.get(face, surface)
        u, v = dimensions[horizontal], dimensions[vertical]
        if texture in MATERIAL_SLOTS:
            u, v = min(16, u), min(16, v)
            left, top = int(8 - u / 2), int(8 - v / 2)
            uv = [left, top, left + u, top + v]
        elif texture == 'lens':
            assert u == v, bounds
            uv = [8-u, 8-v, 8+u, 8+v]
        else:
            uv = [0, 0, u, v]
        mapped[face] = {'texture': '#' + texture, 'uv': uv}
    return {'from': list(bounds[:3]), 'to': list(bounds[3:]), 'faces': mapped}


def model(name, tex, pieces):
    from copy import deepcopy
    pieces = deepcopy(pieces)
    for part in pieces:
        for face in part['faces'].values():
            slot = face['texture'][1:]
            if slot in MATERIAL_SLOTS or slot == 'lens':
                continue
            texture = tex[slot]
            width = Image.open(ASSETS / f'textures/block/{texture}.png').width
            ratio = DENSITY[texture] * 16 / width
            face['uv'] = [round(x * ratio, 5) for x in face['uv']]
            assert max(face['uv']) <= 16, (name, face)
    active = {face['texture'][1:] for part in pieces for face in part['faces'].values()} | {'particle'}
    tex = {k:v for k,v in tex.items() if k in active}
    write(ASSETS / f'models/block/{name}.json', {
        'parent': 'minecraft:block/block', 'ambientocclusion': True,
        **({'render_type':'minecraft:cutout'} if 'window' in active else {}),
        'textures': {key: 'signalworks:block/' + value for key, value in tex.items()}, 'elements': pieces,
    })


def models():
    panel = dict(north='front', up='vents')
    parts = {
        'data_rack': [element((1, 0, 1, 15, 16, 15), 'slate', up='vents', north='front'),
                      element((0, 0, 1, 1, 16, 15), 'steel'), element((15, 0, 1, 16, 16, 15), 'steel'),
                      element((1, 0, 0, 15, 1, 15), 'rubber'), element((1, 15, 0, 15, 16, 15), 'rubber'),
                      element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'sensor': [element((2, 0, 7, 14, 11, 15), 'polymer', up='vents'),
                   element((3, 1, 6, 13, 10, 7), 'slate', north='front'),
                   element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'logic_unit': [element((1, 0, 3, 15, 12, 15), 'shell', north='front', up='vents'),
                       element((0, 1, 4, 1, 11, 14), 'steel'), element((15, 1, 4, 16, 11, 14), 'steel'),
                       element((1, 11, 2, 15, 12, 5), 'steel'),
                       element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'card_reader': [element((2, 0, 9, 14, 13, 15), 'steel'),
                        element((3, 1, 8, 13, 12, 9), 'rubber', north='front'),
                        element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'smart_light': [element((1, 0, 2, 15, 16, 14), 'steel', up='vents'),
                        element((2, 1, 1, 14, 15, 2), 'polymer', north='front'),
                        element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports')],
        'robot_dock': [element((1, 0, 0, 15, 2, 15), 'rubber'),
                       element((2, 2, 9, 14, 14, 15), 'polymer', north='front', up='vents'),
                       element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports'),
                       element((3, 2, 1, 13, 3, 9), 'shell'),
                       element((4, 3, 2, 6, 3.5, 8), 'copper'), element((10, 3, 2, 12, 3.5, 8), 'copper'),
                       element((1, 2, 0, 2, 5, 14), 'safety'), element((14, 2, 0, 15, 5, 14), 'safety')],
        'electric_furnace': [element((0, 0, 1, 16, 16, 15), 'steel', **panel),
                     element((0, 0, 0, 16, 1, 15), 'rubber'), element((0, 15, 0, 16, 16, 15), 'steel', up='vents'),
                     element((2, 3, 0, 3, 6, 1), 'rubber'), element((2, 10, 0, 3, 13, 1), 'rubber'),
                     element((13, 6, 0, 14, 11, 1), 'rubber'), element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'furnace_array': [element((0, 0, 1, 16, 16, 15), 'steel', **panel),
                     element((0, 0, 0, 16, 1, 15), 'rubber'), element((0, 15, 0, 16, 16, 15), 'steel', up='vents'),
                     element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'station': [element((4, 0, 5, 12, 2, 14), 'steel'), element((7, 2, 10, 9, 16, 12), 'steel'),
                    element((5, 4, 6, 11, 15, 10), 'polymer', north='front'), element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports')],
        'station_medium': [element((3, 0, 4, 13, 2, 15), 'steel'), element((7, 2, 10, 9, 16, 12), 'steel'),
                    element((3, 4, 6, 7, 16, 10), 'polymer', north='front'), element((9, 4, 6, 13, 16, 10), 'polymer', north='front'),
                    element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports')],
        'station_long': [element((1, 0, 4, 15, 2, 15), 'steel'), element((7, 2, 9, 9, 16, 12), 'steel'),
                    element((1, 4, 4, 5, 16, 10), 'polymer', north='front'), element((6, 4, 3, 10, 16, 8), 'polymer', north='front'),
                    element((11, 4, 4, 15, 16, 10), 'polymer', north='front'), element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports')],
        'core_switch': [element((0, 0, 2, 16, 2, 15), 'rubber'), element((0, 2, 2, 16, 14, 15), 'steel', **panel),
                     element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'switch': [element((1, 0, 2, 15, 2, 15), 'rubber'), element((1, 2, 2, 15, 12, 15), 'steel', **panel),
                    element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'lcd': [element((0, 0, 14, 16, 16, 16), 'rubber', north='front')],
        'ptz': [element((2, 14, 3, 14, 16, 14), 'polymer'), element((6, 9, 6, 10, 14, 10), 'steel'),
                element((2, 3.5, 12.5, 14, 8.5, 16), 'polymer', north='front')],
        'turret': [element((1, 0, 1, 15, 2, 16), 'rubber'), element((2, 2, 3, 14, 7, 16), 'steel', north='front'),
                   element((5, 7, 5, 11, 10, 11), 'metal')],
        'speaker': [element((2, 0, 3, 14, 2, 15), 'rubber'), element((2, 2, 3, 14, 13, 14), 'polymer', up='vents'),
                    element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports'), element((3, 2.5, 2, 13, 12.5, 3), 'rubber', north='front')],
        'computer': [element((1, 0, 3, 15, 2, 15), 'steel', north='vents'),
                     element((2, 2, 3, 13, 2.5, 7), 'rubber', up='keys'),
                     element((13.5, 2, 4, 15.5, 3, 6.5), 'polymer'),
                     element((4, 2, 8, 12, 3, 13), 'rubber'), element((7, 3, 11, 9, 10, 13), 'steel'),
                     element((1, 5, 9, 15, 14, 10.5), 'rubber', north='front'),
                     element((3, 6, 10.5, 13, 13, 11), 'shell', south='vents'),
                     element((2, 2, 13, 14, 8, 16), 'shell', up='vents')],
        'camera': [element((3, 0, 4, 13, 1.5, 15), 'steel'), element((6, 1.5, 7, 10, 5, 11), 'shell'),
                   element((4, 4.5, 3, 12, 10.5, 14), 'polymer', north='front'),
                   element((5.5, 5, 1.5, 10.5, 10, 3), 'rubber'),
                   element((6, 5.5, 1, 10, 9.5, 1.5), 'rubber', north='lens'),
                   element((3.5, 10.5, .5, 12.5, 11.5, 13), 'polymer'),
                   element((2, 2, 13, 14, 8.5, 16), 'shell', south='ports')],
        'relay': [element((1, 0, 2, 15, 2, 15)), element((2, 2, 3, 14, 9, 14), **panel),
                  element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'printer': [element((1, 0, 2, 15, 9, 15), 'polymer', north='front', south='ports'), element((2, 9, 3, 14, 12, 14), 'polymer', up='vents'),
                    element((3, 3, 0, 13, 5, 4), up='tray'), element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
        'charger': [element((2, 0, 2, 14, 3, 15)), element((3, 3, 4, 13, 8, 14), **(panel | {'up': 'charge'})),
                    element((2, 2, 14, 14, 8.5, 16), 'shell', south='ports')],
    }
    for name, family in FAMILIES.items():
        cases = {}
        for lit in (False, True):
            which = name + ('_on' if lit else '')
            pieces = parts[family].copy() + hardware(family)
            if name.startswith('wireless_') and family != 'lcd':
                y = max(piece['to'][1] for piece in pieces)
                pieces.extend([element((10, y, 11, 13, y + 1, 14), 'ports'),
                               element((11, y + 1, 12, 12, min(y + 4, 16), 13), 'rubber')])
            model(which, {**{k:k for k in BASE}, 'particle': 'shell', 'shell': 'shell', 'front': f'{family}_{"on" if lit else "off"}',
                          'vents': 'vents', 'ports': 'terminals', 'keys': 'keyboard', 'tray': 'tray', 'charge': 'charge_pad', 'rubber': 'rubber', 'steel': 'steel', 'polymer': 'polymer',
                          'metal': 'turret_barrel', 'pin': 'contact_pin', 'optic': 'contact_optic', 'mount': 'contact_mount', 'lens': 'ptz_lens'}, pieces)
            for degrees, direction in enumerate(DIRECTIONS[:4]):
                case = {'model': 'signalworks:block/' + which}
                if degrees:
                    case['y'] = degrees * 90
                cases[f'facing={direction},lit={str(lit).lower()}'] = case
        write(ASSETS / f'blockstates/{name}.json', {'variants': cases})
        if family in ('turret', 'ptz'):
            show = [element((4, 5.5, 3.5, 12, 11.5, 12), 'polymer'),
                    element((5, 5.5, 3, 11, 11.5, 3.5), 'rubber'), element((6, 6.5, 2, 10, 10.5, 3), 'rubber', north='lens')] if family == 'ptz' else [
                element((4.8, 9, 5.5, 11.2, 13.2, 11), 'metal'), element((7.0, 10.1, -1, 9.0, 12.1, 7), 'metal', north='lens')]
            original = json.loads((ASSETS / f'models/block/{name}.json').read_text(encoding='utf-8'))
            original['textures']['lens'] = 'signalworks:block/' + ('ptz_lens' if family == 'ptz' else 'turret_lens')
            original['textures']['rubber'] = 'signalworks:block/rubber'
            original['elements'].extend(show)
            write(ASSETS / f'models/block/{name}_item.json', original)
        write(ASSETS / f'models/item/{name}.json', {'parent': 'signalworks:block/' + name + ('_item' if family in ('ptz', 'turret') else '')})

    auxiliary_models()
    cables = {'particle': 'fiber_sheath', 'sheath': 'fiber_sheath', 'core': 'fiber_core'}
    model('fiber_core', cables, [element((6, 6, 6, 10, 10, 10), 'core')])
    model('fiber_arm', cables, [element((6, 6, 0, 10, 10, 6), 'sheath', north='core'),
                               element((5.5, 5.5, 1, 10.5, 10.5, 2), 'core')])
    model('fiber_item', cables, [element((6, 6, 2, 10, 10, 14), 'sheath', north='core', south='core'),
                                element((5.5, 5.5, 3, 10.5, 10.5, 5), 'core'),
                                element((5.5, 5.5, 11, 10.5, 10.5, 13), 'core')])
    multipart = [{'apply': {'model': 'signalworks:block/fiber_core'}}]
    for face, axis in zip(DIRECTIONS, ({}, {'y': 90}, {'y': 180}, {'y': 270}, {'x': 270}, {'x': 90})):
        multipart.append({'when': {face: 'true'}, 'apply': {'model': 'signalworks:block/fiber_arm'} | axis})
    write(ASSETS / 'blockstates/fiber.json', {'multipart': multipart})
    write(ASSETS / 'models/item/fiber.json', {'parent': 'signalworks:block/fiber_item'})
    for item in ('handset', 'circuit_board', 'radio_card', 'printed_note', 'fiber_spool', 'camera_module', 'scanner', 'diagnostic_tool', 'robot',
                 'battery_pack', 'access_card', 'blueprint', 'data_drive', 'line_builder', 'conduit_reel'):
        write(ASSETS / f'models/item/{item}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'signalworks:item/{item}'}})



def port(x, y, z, face, texture):
    front = face == 'north'
    return [element((x - 1, y - 1, min(z, z + (1.3 if front else -1.3)),
                     x + 1, y + 1, max(z, z + (1.3 if front else -1.3))), 'mount', **{face: texture})]


def hardware(family):
    if family == 'lcd':
        return port(2.5, 2, 13.3, 'north', 'pin') + port(13.5, 2, 13.3, 'north', 'pin') + port(5.3, 2, 13.3, 'north', 'optic')
    pieces = port(4.5, 5, 16.15, 'south', 'pin') + port(11.5, 5, 16.15, 'south', 'pin')
    if family == 'core_switch':
        for i in range(24):
            pieces.extend(port(3 + (i % 6) * 2, 11 - (i // 6) * 2.5, 1.65, 'north', 'optic'))
    elif family == 'switch':
        for i in range(8):
            pieces.extend(port(3.5 + (i % 4) * 3, 10.6 if i < 4 else 5.9, 1.65, 'north', 'optic'))
    elif family != 'charger':
        pieces.extend(port(3, 7.1, 16.15, 'south', 'optic'))
    return pieces


def auxiliary_models():
    tex = {'particle': 'steel', 'mount': 'contact_mount', 'optic': 'contact_optic', 'polymer': 'polymer'}
    variants = []
    for i in range(8):
        x, y = 3.5 + (i % 4) * 3, 10.6 if i < 4 else 5.9
        name = f'fiber_jack_{i + 1}'
        pieces = [element((x - 1.1, y - 1.0, 14.4, x + 1.1, y + 1.0, 16), 'mount'),
                  element((x - 1, y - 1, 10.55, x + 1, y + 1, 14.4), 'polymer', north='optic')]
        model(name, tex, pieces)
        for degrees, direction in enumerate(DIRECTIONS[:4]):
            variants.append({'when': {'facing': direction, f'port_{i + 1}': 'true'},
                             'apply': {'model': 'signalworks:block/' + name, 'y': degrees * 90}})
    write(ASSETS / 'blockstates/fiber_jack.json', {'multipart': variants})
    for kind in ('block', 'item'):
        write(ASSETS / f'models/{kind}/fiber_jack.json', {'parent': 'signalworks:block/fiber_jack_2'})

    pieces = [element((x, 0, z, x + 2, 16, z + 2), 'metal') for x in (1, 13) for z in (1, 13)]
    for y in (0, 14.5):
        for x in (2, 12.5):
            pieces.append(element((x, y, 2, x + 1.5, y + 1.5, 14), 'metal'))
        for z in (2, 12.5):
            pieces.append(element((2, y, z, 14, y + 1.5, z + 1.5), 'metal'))
    for axis in ('x', 'z'):
        for plane in (2.6, 13.4):
            for angle in (-45, 45):
                center = (8, 8, plane) if axis == 'z' else (plane, 8, 8)
                bounds = (7.5, 0, plane - .375, 8.5, 16, plane + .375) if axis == 'z' else (plane - .375, 0, 7.5, plane + .375, 16, 8.5)
                brace = element(bounds, 'metal')
                brace['rotation'] = {'origin': list(center), 'axis': axis, 'angle': angle, 'rescale': False}
                pieces.append(brace)
    model('lattice_tower', {'particle': 'tower', 'metal': 'tower'}, pieces)
    write(ASSETS / 'blockstates/lattice_tower.json', {'variants': {'': {'model': 'signalworks:block/lattice_tower'}}})
    write(ASSETS / 'models/item/lattice_tower.json', {'parent': 'signalworks:block/lattice_tower'})


def item(name):
    return {'item': name}


def shaped(name, pattern, keys, count=1):
    write(DATA / f'recipe/{name}.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'redstone', 'pattern': pattern,
        'key': {symbol: item(value) for symbol, value in keys.items()},
        'result': {'id': 'signalworks:' + name, 'count': count},
    })
    recipe_advancement(name, next(iter(keys.values())))


def recipe_advancement(name, material):
    recipe_id = 'signalworks:' + name
    write(DATA / f'advancement/recipes/{name}.json', {
        'parent': 'minecraft:recipes/root',
        'criteria': {'has_material': {'trigger': 'minecraft:inventory_changed', 'conditions': {'items': [{'items': material}]}},
                     'unlocked': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': recipe_id}}},
        'requirements': [['has_material', 'unlocked']], 'rewards': {'recipes': [recipe_id]},
    })


def data():
    glass, copper, iron, redstone = ('minecraft:' + item_id for item_id in ('glass_pane', 'copper_ingot', 'iron_ingot', 'redstone'))
    circuit, radio, fiber = ('signalworks:' + item_id for item_id in ('circuit_board', 'radio_card', 'fiber_jack'))
    shaped('fiber_jack', ['IGI'], {'I': iron, 'G': glass}, 4)
    shaped('fiber_spool', ['GCG', 'W W', 'GCG'], {'G': glass, 'W': 'minecraft:dried_kelp', 'C': copper})
    shaped('fiber_switch', ['IIB', 'FFF', 'ICI'], {'I': iron, 'B': circuit, 'F': fiber, 'C': copper})
    shaped('electric_furnace', ['ICI', 'BFB', 'IRI'], {'I': iron, 'C': copper, 'B': circuit, 'F': 'minecraft:furnace', 'R': fiber})
    shaped('furnace_array', ['GBG', 'SFS', 'ICI'], {'I': iron, 'B': circuit, 'S': 'minecraft:hopper', 'F': 'signalworks:electric_furnace', 'C': fiber, 'G': glass})
    shaped('core_switch', ['IBI', 'SSS', 'ICI'], {'I': iron, 'B': circuit, 'S': 'signalworks:fiber_switch', 'C': copper})
    shaped('robot_dock', ['CFC', 'IBI', 'IPI'], {'I': iron, 'B': circuit, 'F': fiber, 'C': copper, 'P': 'signalworks:charger'})
    shaped('battery_pack', [' C ', 'IRI', 'ICI'], {'I': iron, 'R': redstone, 'C': copper})
    shaped('scanner', [' G ', 'CBC', ' I '], {'I': iron, 'B': circuit, 'G': 'minecraft:spyglass', 'C': copper})
    shaped('robot', ['RXB', 'IDI', 'PAP'], {'R': radio, 'X': 'signalworks:camera_module', 'B': circuit, 'I': iron, 'D': 'minecraft:diamond', 'P': 'minecraft:piston', 'A': 'signalworks:battery_pack'})
    shaped('sensor', [' G ', 'CBC', 'IFI'], {'G': glass, 'C': copper, 'B': circuit, 'I': iron, 'F': fiber})
    shaped('logic_unit', ['IRI', 'BBB', 'IFI'], {'R': redstone, 'B': circuit, 'I': iron, 'F': fiber})
    shaped('smart_light', ['IGI', 'GLG', 'BFC'], {'G': glass, 'C': copper, 'B': circuit, 'I': iron, 'F': fiber, 'L': 'minecraft:redstone_lamp'})
    shaped('card_reader', ['IGI', 'CBC', 'RFR'], {'G': glass, 'C': copper, 'B': circuit, 'I': iron, 'F': fiber, 'R': redstone})
    shaped('access_card', ['PC', 'PP'], {'P': 'minecraft:paper', 'C': copper})
    shaped('data_rack', ['IBI', 'DCD', 'IFI'], {'I': iron, 'B': circuit, 'D': 'signalworks:data_drive', 'C': copper, 'F': fiber})
    shaped('data_drive', [' C ', 'IBI', ' R '], {'I': iron, 'B': circuit, 'C': copper, 'R': redstone})
    shaped('conduit_reel', ['NCN','WFW','NCN'], {'N':'minecraft:iron_nugget', 'C':copper, 'W':'electroenergetics:insulated_wire','F':fiber})
    shaped('line_builder', ['  G','ICI','AAP'], {'G': glass,'I':iron,'C':circuit,'A':'minecraft:iron_bars','P':'minecraft:paper'})
    shaped('diagnostic_tool', ['GFG', 'IBI', ' R '], {'I': iron, 'B': circuit, 'F': fiber, 'G': glass, 'R': redstone})
    shaped('lattice_tower', ['I I', ' B ', 'I I'], {'I': 'minecraft:iron_bars', 'B': 'create:iron_sheet'}, 8)
    shaped('base_station_medium', [' C ', 'BRB', 'ISI'], {'R': radio, 'B': circuit, 'C': copper, 'I': iron, 'S': 'signalworks:base_station'})
    shaped('base_station_long', ['RCR', 'BSB', 'III'], {'R': radio, 'B': circuit, 'C': copper, 'I': iron, 'S': 'signalworks:base_station_medium'})
    shaped('lcd', ['GGG', 'BCB', 'IFI'], {'I': iron, 'G': 'minecraft:tinted_glass', 'B': circuit, 'C': redstone, 'F': fiber})
    shaped('circuit_board', ['CRC', 'ETE', 'BBB'], {'E': copper, 'C': 'minecraft:gold_nugget', 'R': redstone,
                                                     'T': 'create:electron_tube', 'B': 'create:copper_sheet'}, 3)
    shaped('radio_card', [' C ', 'CBC', ' R '], {'C': copper, 'B': circuit, 'R': redstone}, 2)
    shaped('base_station', [' C ', 'FRF', 'IBI'], {'R': radio, 'B': circuit, 'F': fiber, 'C': copper, 'I': iron})
    shaped('computer', ['GGG', 'ICI', 'BFB'], {'C': circuit, 'G': glass, 'I': iron, 'F': fiber, 'B': 'create:andesite_casing'})
    shaped('handset', ['CGC', 'IRI', 'CBC'], {'R': radio, 'B': circuit, 'G': glass, 'I': 'create:iron_sheet', 'C': copper})
    shaped('charger', [' C ', 'IBI', 'CRC'], {'B': circuit, 'C': copper, 'R': redstone, 'I': iron})
    shaped('camera', ['IGI', 'CBC', ' F '], {'B': circuit, 'C': copper, 'I': iron, 'F': fiber, 'G': 'minecraft:tinted_glass'})
    shaped('redstone_controller', ['RBR', 'IFI'], {'R': redstone, 'B': circuit, 'F': fiber, 'I': iron})
    shaped('printer', ['IPI', 'BCB', 'IFI'], {'B': circuit, 'C': 'create:cogwheel', 'F': fiber, 'P': 'minecraft:piston', 'I': iron})

    shaped('ptz_camera', ['IBI', 'COC', ' G '], {'I': iron, 'B': circuit, 'C': 'create:cogwheel',
                                               'O': 'signalworks:camera', 'G': glass})
    shaped('camera_module', [' G ', 'CBC', ' I '], {'G': 'minecraft:tinted_glass', 'C': copper, 'B': circuit, 'I': iron})
    shaped('turret', ['IRI', 'CBP', 'IFI'], {'I': iron, 'R': redstone, 'C': 'create:cogwheel',
                                            'B': circuit, 'P': 'minecraft:dispenser', 'F': fiber})
    shaped('speaker', ['ISI', 'NCN', 'IFI'], {'I': iron, 'S': 'minecraft:note_block',
                                                'N': 'minecraft:copper_ingot', 'C': circuit, 'F': fiber})
    legacy = {'wireless_camera': 'camera', 'wireless_controller': 'redstone_controller', 'wireless_printer': 'printer', 'wireless_lcd': 'lcd'}
    for old in legacy:
        (DATA / f'recipe/{old}.json').unlink(missing_ok=True)
        (DATA / f'advancement/recipes/{old}.json').unlink(missing_ok=True)
    for name in ['fiber', 'fiber_jack', 'lattice_tower', *FAMILIES, *SPECIAL]:
        write(DATA / f'loot_table/blocks/{name}.json', {
            'type': 'minecraft:block', 'pools': [{'rolls': 1, 'conditions': [{'condition': 'minecraft:survives_explosion'}],
                                                 'entries': [{'type': 'minecraft:item', 'name': 'signalworks:' + legacy.get(name, name)}]}],
        })
    write(ROOT / 'data/minecraft/tags/block/mineable/pickaxe.json',
          {'replace': False, 'values': ['signalworks:' + name for name in ['fiber', 'fiber_jack', 'lattice_tower', *FAMILIES, *SPECIAL]]})


def map_icons():
    for online in (True, False):
        name = 'station' if online else 'station_offline'
        color = '#91f3d9' if online else '#a7b2c2'
        image = Image.new('RGBA', (24, 24))
        art = ImageDraw.Draw(image)
        art.ellipse((1, 1, 22, 22), fill='#172934', outline=color, width=2)
        art.arc((5, 4, 18, 15), 208, 332, fill=color, width=2)
        art.arc((8, 7, 15, 14), 210, 330, fill=color, width=2)
        art.line((12, 11, 12, 17), fill=color, width=2)
        art.line((8, 18, 15, 18), fill=color, width=2)
        png(ASSETS / f'textures/map/{name}.png', image)


if __name__ == '__main__':
    materials()
    items()
    map_icons()
    models()
    fixtures(element, model, shaped, write, ASSETS, MATERIAL_SLOTS, SPECIAL)
    utility(element, model, shaped, write, ASSETS, MATERIAL_SLOTS, SPECIAL)
    cee_pack(ASSETS, write)
    data()
