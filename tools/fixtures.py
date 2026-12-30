from pixel_materials import surface, save, panel, bevel, screws, BASE, WHITE, ICE, SNOW, BLACK, INK, SLATE, TIN, AQUA, EMERALD, GOLD, BLUE, NAVY
from PIL import Image, ImageDraw


def surfaces():
    for vent in (False, True):
        name = 'floor_grate' if vent else 'floor_tile'
        image, d = surface(name, '#afbabf' if vent else '#ced1c9', 16, 3)
        bevel(d, 0, 0, 15, 15, '#98a3ab')
        screws(d, 16, 16)
        if vent:
            for i in range(3, 14, 2):
                d.line((2, i, 13, i), INK)
                d.line((7, i, 8, i), SLATE)
        save(image, name)
    image, d, w, h = panel('equipment_face', 16, 16, INK)
    for i in range(5):
        y = 2 + i * 6
        d.rectangle((2, y, 29, y+5), '#455560', BLACK)
        for x in range(5, 23, 3):
            d.rectangle((x, y+1, x+1, y+3), '#263039')
            d.point((x, y+1), TIN)
        d.line((3, y+1, 3, y+4), TIN)
        d.line((28, y+1, 28, y+4), TIN)
        d.line((23, y+2, 24, y+2), BLUE if i == 3 else EMERALD)
        d.point((26, y+2), GOLD if i == 4 else TIN)
    save(image, 'equipment_face')
    image, d, w, h = panel('cooler_face', 16, 16, SNOW)
    for y in range(4, 25, 2):
        d.line((3, y, 28, y), INK)
        d.line((3, y+1, 28, y+1), TIN)
        d.line((15, y, 16, y), SNOW)
    d.rectangle((21, 27, 28, 29), SLATE)
    d.line((22, 28, 24, 28), BLUE)
    d.line((5, 28, 12, 28), TIN)
    save(image, 'cooler_face')
    image = Image.new('RGBA', (16, 16))
    d = ImageDraw.Draw(image)
    for x, y in ((3, 3), (2, 6), (11, 10)):
        d.line((x, y+2, x+2, y), '#bcd5d7')
    d.line((0, 7, 15, 7), '#66919e')
    save(image, 'partition')
    for index in (0, 1):
        name = 'monitor_' + str(index)
        image, d, w, h = panel(name, 8, 6, '#18232f')
        d.rectangle((1, 1, 14, 10), NAVY if index else '#1a3b4e')
        d.line((1, 1, 14, 1), '#42758d')
        d.line((3, 3, 5, 3), ICE)
        if index:
            for x in range(2, 14, 2):
                d.line((x, 9, x, 8 - (x*7%5)), AQUA if x < 10 else GOLD)
        else:
            for y in (5, 7, 9):
                d.line((3, y, 7, y), BLUE)
                d.line((9, y, 12 if y == 7 else 11, y), TIN)
        d.point((13, 11), AQUA)
        save(image, name)


def fixtures(E, model, shaped, write, assets, colors, special):
    surfaces()
    tex = {**{k:k for k in BASE}, 'particle': 'steel', 'vents':'vents', 'keys':'keyboard', 'window':'partition',
           'tile':'floor_tile', 'grate':'floor_grate', 'fan':'cooler_face', 'server':'equipment_face', 'left':'monitor_0', 'right':'monitor_1'}
    colors.update(('tile', 'grate', 'window'))
    desk = [E((0, 14, 0, 16, 16, 16), 'wood'), E((1, 6, 12, 15, 14, 14), 'shell'),
            E((1, 0, 1, 6, 14, 15), 'ivory'), E((14, 0, 1, 15, 14, 15), 'slate')]
    for y in (2, 6, 10):
        desk.extend([E((1,y,.5,6,y+3.75,1), 'polymer'), E((2,y+2,0,5,y+2.5,.5), 'steel')])
    chair = [E((2, 0, 7, 14, 1, 9), 'slate'), E((7, 0, 2, 9, 1, 14), 'slate'), E((7, 1, 7, 9, 6, 9), 'steel'),
             E((3, 6, 3, 13, 8, 13), 'slate'), E((3,8,11,13,16,13), 'cyan'), E((4,9,13,12,16,14), 'slate')]
    for x in (2, 13):
        chair.extend([E((x, 6, 7, x+1, 10, 9), 'steel'), E((x,10,5,x+1,11,12), 'rubber')])
    monitors = [E((3,0,8,13,1,14), 'steel'), E((7,1,10,9,8,12), 'slate'),
                E((1,6,9,15,7,10), 'shell'), E((0,4,8,8,10,9), 'rubber', north='left'),
                E((8,4,8,16,10,9), 'rubber', north='right')]
    keys = [E((1,0,5,12,.8,9), 'rubber', up='keys'), E((13,0,5,15,1,8), 'polymer'),
            E((13.75,1,7,14.25,1.3,7.8), 'steel')]
    tray = [E((x,0,0,x+1,3,16), 'aluminium') for x in (2,13)]
    tray += [E((3, 0, i, 13, 1, i+1), 'steel') for i in (0,4,8,12)]
    screen = [E((0,0,7.5,16,16,8.5), 'window'), E((0,0,7,1,16,9), 'steel'), E((15,0,7,16,16,9), 'steel')]
    post = [E((5,0,5,11,2,11), 'steel'), E((6,2,6,10,10,10), 'shell'), E((6,10,6,10,12,10), 'safety'),
            E((6,12,6,10,14,10), 'ivory'), E((6,14,6,10,15,10), 'slate')]
    wires = [E((6,0,14,10,16,16), 'polymer'), E((6.5,0,13,9.5,16,14), 'ivory')]

    def add(name, pieces, pattern, result):
        model(name, tex, pieces)
        variants = {}
        for direction, turn in zip(('north','east','south','west'), (0,90,180,270)):
            variants['facing=' + direction] = {'model':'signalworks:block/' + name, 'y':turn}
        write(assets / f'blockstates/{name}.json', {'variants':variants})
        write(assets / f'models/item/{name}.json', {'parent':'signalworks:block/' + name})
        keys = {'I':'minecraft:iron_ingot', 'N':'minecraft:iron_nugget', 'W':'minecraft:oak_slab',
                'G':'minecraft:glass_pane', 'S':'minecraft:smooth_stone', 'D':'minecraft:cyan_dye', 'P':'minecraft:paper',
                'Y':'minecraft:yellow_dye', 'A':'minecraft:iron_bars', 'R':'minecraft:redstone', 'C':'minecraft:copper_ingot'}
        shaped(name, pattern, {k:v for k,v in keys.items() if k in ''.join(pattern)}, result)
        special.append(name)

    add('operator_desk', desk, ['WWW', 'I N', 'I N'], 2)
    add('office_chair', chair, [' D ', 'NWN', ' I '], 1)
    add('dual_monitor', monitors, ['GGG', 'CRC', ' I '], 1)
    add('keyboard', keys, ['NNN', 'PRP'], 2)
    add('server_bay', [E((0,0,0,16,16,16), 'slate', north='server', up='vents')], ['ANA','ICI','ANA'], 2)
    add('cooling_unit', [E((0,0,0,16,16,16), 'polymer', north='fan', up='vents')], ['IAI','ACA','IAI'], 2)
    add('floor_panel', [E((0,0,0,16,16,16), 'tile')], ['NIN','SSS'], 6)
    add('vented_floor', [E((0,0,0,16,16,16), 'tile', up='grate')], ['NAN','SSS'], 6)
    add('cable_tray', tray, ['N N','AIA'], 6)
    add('glass_screen', screen, ['NGN','NGN'], 4)
    add('security_post', post, [' Y ', ' I ', 'NNN'], 2)
    add('ceiling_baffle', [E((i,13,0,i+2,16,16),'wood') for i in (0,4,8,12)], ['NNN','WWW'], 4)
    add('wall_conduit', wires, ['NP','NP','NP'], 6)
