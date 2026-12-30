"""Pole fittings use one texel per model unit. Contacts match UtilityBlock and FiberSpoolItem."""
from pixel_materials import surface, save, panel, bevel, screws, BASE, WHITE, ICE, SNOW, BLACK, INK, SLATE, TIN, AQUA, EMERALD, GOLD, BLUE, NAVY, ROSE
from PIL import Image, ImageDraw

PALETTE = {
    'cement': '#b4b1a6', 'zinc': '#8e9b9d', 'deep_zinc': '#616b70', 'porcelain': '#c6d9d4',
    'celadon': '#67b5a5', 'emerald_rim': '#328d7d', 'phase_a': '#e5b929',
    'phase_b': '#3b9063', 'phase_c': '#ce483c', 'neutral': '#4a7db5', 'brass': '#c29658'
}


def surfaces():
    for key, tone in PALETTE.items():
        image, d = surface(key, tone, 16, 11 if key == 'cement' else 5)
        if key == 'cement':
            for x, y in ((5, 2), (10, 7), (6, 9), (8, 14), (3, 5), (11, 12)):
                d.point((x, y), '#948f87')
                d.point((x, y+1), '#c9c4bb')
        if key == 'zinc':
            for y in [2, 10]:
                d.line((2, y, 4, y), '#9fabb0')
                d.line((10, y+2, 13, y+2), '#74828a')
        if key == 'celadon':
            for x in (4, 6, 10):
                d.line((x, 0, x, 15), '#98dbca')
        save(image, key)
    image, d, w, h = panel('line_warning', 12, 8, '#dbc553')
    d.rectangle((1,1,22,14), outline=INK)
    d.polygon([(7,2),(2,13),(12,13)], INK)
    d.polygon([(7,4),(4,12),(10,12)], GOLD)
    d.line([(8,6),(6,9),(8,9),(6,12)], BLACK)
    for y, stop in ((4,20),(6,19),(9,20),(11,18)):
        d.line((14,y,stop,y), INK)
    save(image, 'line_warning')
    image, d, w, h = panel('box_label', 12, 8, '#a8b0af')
    screws(d,w,h)
    d.rectangle((4,3,14,9), INK)
    for x in range(5,14,3):
        d.rectangle((x,4,x+1,7), EMERALD)
        d.point((x,5), AQUA)
    d.line((3,12,16,12), ICE)
    d.rectangle((18,4,20,10), SLATE)
    d.line((18,5,20,5), GOLD)
    save(image, 'box_label')


def utility(E, model, shaped, write, assets, colors, special):
    surfaces()
    colors.update(PALETTE)
    tex = {k:k for k in (*BASE, *PALETTE)}
    tex.update(particle='zinc', warning='line_warning', cover='box_label')
    ingredients = {'I':'minecraft:iron_ingot', 'N':'minecraft:iron_nugget', 'A':'minecraft:iron_bars',
                   'G':'minecraft:glass', 'C':'minecraft:copper_ingot', 'S':'minecraft:smooth_stone',
                   'F':'signalworks:fiber_jack', 'B':'minecraft:brick', 'P':'signalworks:pin_insulator',
                   'T':'create:iron_sheet', 'D':'minecraft:cyan_dye', 'Y':'minecraft:yellow_dye',
                   'R':'minecraft:redstone','L':'signalworks:concrete_shaft'}

    def add(name, pieces, recipe, count=1):
        model(name, tex, pieces)
        variants = {'facing=' + d:{'model':'signalworks:block/' + name, 'y':turn}
                    for d,turn in zip(('north','east','south','west'),(0,90,180,270))}
        write(assets / f'blockstates/{name}.json', {'variants':variants})
        write(assets / f'models/item/{name}.json', {'parent':'signalworks:block/' + name})
        shaped(name, recipe, {k:ingredients[k] for k in set(''.join(recipe)) if k!=' '}, count)
        special.append(name)

    def bar(bounds, color, axis, origin, degrees):
        e = E(bounds, color)
        e['rotation'] = {'origin':origin, 'axis':axis, 'angle':degrees}
        return e

    def collar(y, depth=1):
        return [E((4.8,y,4.8,11.2,y+depth,11.2), 'deep_zinc'),
                E((4,y,4,12,y+depth,5), 'zinc'),
                E((4.5,y+.2,3.55,5.25,y+depth-.2,4), 'steel'),
                E((10.75,y+.2,3.55,11.5,y+depth-.2,4), 'steel')]

    shaft = [E((5.5,0,5,10.5,16,11), 'cement'), E((5,0,5.5,11,16,10.5), 'cement')]
    add('concrete_shaft', shaft, ['SAS','SAS','SAS'], 10)
    foot = [E((4,0,4,12,4,12),'cement'), E((4.5,4,4.5,11.5,16,11.5),'cement')]
    for y in (5,9):
        foot += [E((4.4,y,4.4,11.6,y+2,11.6),'phase_a'), E((4.4,y+2,4.4,11.6,y+4,11.6),'coal')]
    add('pole_foot', foot, [' L ','AYA','SSS'], 2)
    add('band_clamp', shaft + collar(4,1.5) + collar(11,1.5) + [E((7,4,3,9,12.5,4),'steel')],
        [' N ','TLT',' N '], 1)
    arm = shaft + collar(5) + collar(10) + [E((0,6,4,16,8,5),'zinc'), E((7.5,5,3.75,8.5,11,4.25),'steel')]
    for x in (2,14):
        arm.extend([E((x-1.6,5.5,3.5,x+1.6,8.5,5),'shell'),
                    E((x-1.1,6,3,x+1.1,8,3.5),'fiber_core'), E((x-.6,6.45,2.95,x+.6,7.55,3),'rubber')])
    add('fiber_crossarm', arm, ['FIF','NLN'], 1)

    pin = [E((5,0,5,11,1,11),'zinc'), E((7,1,7,9,11,9),'deep_zinc'), E((6.5,2,6.5,9.5,9.5,9.5),'porcelain')]
    for y in (3,5.5,8):
        pin += [E((5,y,5,11,y+1,11),'porcelain'), E((5.5,y+1,5.5,10.5,y+1.5,10.5),'ivory')]
    pin.append(E((6.5,10,7,9.5,11,9),'brass'))
    add('pin_insulator', pin, [' B ','BCB',' N '], 4)
    for vertical in (True, False):
        def part(v, material):
            x,y,z,x2,y2,z2 = v
            return E(v if vertical else (x,z,y,x2,z2,y2), material)
        string = [part((7.3,1,7.3,8.7,16,8.7),'deep_zinc'),
                  part((6,15,6,10,16,10),'zinc'), part((6.5,.4,7,9.5,1.6,9),'brass')]
        for y in (2.5,5,7.5,10,12.5):
            string += [part((5.5,y,5.5,10.5,y+.6,10.5),'emerald_rim'),
                       part((5.9,y+.6,5.9,10.1,y+1.25,10.1),'celadon'),
                       part((6.8,y+1.25,6.8,9.2,y+1.9,9.2),'zinc')]
        if vertical:
            add('suspension_string', string, [' N ','GDG',' C '], 3)
        else:
            add('tension_string', string, [' G ','CDN',' G '], 3)

    a, b, c, n = 'phase_a','phase_b','phase_c','neutral'
    for triple in (True,False):
        body = [E((5.5,0,5.55,10.5,9 if triple else 7,10.45),'cement'),
                E((0,5.25,6,16,6.75,10),'zinc'), E((0,4.75,5.5,16,5.5,6.75),'deep_zinc')] + collar(2,1.25)
        for x, angle in ((4,45),(12,-45)):
            body.append(bar((x-.4,1,7.5,x+.4,7,8.5),'steel','z',[x,4,8],angle))
        if not triple:
            body.append(E((6.1,6.75,6.1,9.9,16,9.9),'cement'))
        contacts = [(2,13,8,a),(8,14.5,8,b),(14,13,8,c)] if triple else [(1.6,12,8,a),(4.65,12,8,b),(11.35,12,8,n),(14.4,12,8,c)]
        for x,y,z,color in contacts:
            body.extend([E((x-.6,6.5,z-.6,x+.6,y+.5,z+.6),'deep_zinc'),
                         E((x-.9,y-4,z-.9,x+.9,y-1,z+.9),'porcelain'),
                         E((x-1.35,y-4.3,z-1.35,x+1.35,y-3.5,z+1.35),'porcelain'),
                         E((x-1.5,y-2.7,z-1.5,x+1.5,y-1.9,z+1.5),'ivory'),
                         E((x-1,y-1.6,z-1,x+1,y-.75,z+1),color),
                         E((x-.9,y-.5,z-.8,x+.9,y+.5,z+.8),'brass')])
        if triple:
            add('three_phase_arm', body, ['PPP','TIT',' A '])
        else:
            add('four_wire_arm', body, ['PPP','TPT',' L '])

    bracket = [E((1,2,15,15,14,16),'zinc'), E((1,6,6,15,7,15),'deep_zinc')]
    for x,color in ((4,c),(12,n)):
        bracket.extend([bar((x-.5,1.5,11,x+.5,9,12),'zinc','x',[x,5,11.5],-45),
                        E((x-.8,7,6,x+.8,12.5,8),'steel'), E((x-2,8,5,x+2,9,9),'porcelain'),
                        E((x-1.6,10,5.4,x+1.6,11,8.6),color), E((x-.8,11.5,6.1,x+.8,12.5,7.9),'brass')])
    add('service_bracket',bracket,['P P','TAT',' N '],2)
    box = [E((2,2,14,14,14,16),'polymer'), E((2.5,2.5,13,13.5,13.5,14),'ivory'),
           E((6.5,4,12,9.5,6,13),'fiber_core'), E((7.25,4.5,11.95,8.75,5.5,12),'slate')]
    for x,color in ((5,c),(11,n)):
        box += [E((x-1.35,8.15,12,x+1.35,10.85,13),color), E((x-.7,8.8,11.9,x+.7,10.2,12),'steel')]
    add('service_box',box,['CTC','NFN'])
    box = [E((1,0,10,15,16,16),'zinc'), E((2,6,9,14,14,10),'deep_zinc',north='cover'),
           E((1,15,8,15,16,10),'deep_zinc'), E((2,1.5,9,14,4.5,10),'slate')]
    for x,color in ((3.5,a),(6.5,b),(9.5,c),(12.5,n)):
        box += [E((x-1.1,1.9,8,x+1.1,4.1,9),color), E((x-.55,2.45,7.9,x+.55,3.55,8),'steel')]
    add('distribution_box',box,['TNT','TGT','CCC'])
    foot = [E((0,0,0,16,7,16),'cement'), E((2,7,2,14,11,14),'cement'),
            E((3,11,3,13,12,13),'deep_zinc'), E((5,12,5,11,16,11),'zinc')]
    for x in (4,12):
        for z in (4,12):
            foot.append(E((x-.45,12,z-.45,x+.45,13,z+.45),'steel'))
    add('tower_foot',foot,[' A ','SIS','SSS'],4)
    truss = [E((0,0,5,16,1,11),'deep_zinc'),E((0,15,5,16,16,11),'zinc'),
             E((7.5,1,5,8.5,15,6),'zinc'), E((7.5,1,10,8.5,15,11),'zinc')]
    for angle,z in ((45,5.25),(-45,9.75)):
        for y in (-2.5,8):
            truss.append(bar((7.5,y,z,8.5,y+10.5,z+1),'zinc','z',[8,8,8],angle))
    add('steel_truss',truss,['TTT','A A','NNN'],6)
    column = [E((5,0,5,11,16,6.25),'zinc'), E((5,0,6.25,6.25,16,11),'zinc'),
              E((4.8,7,4.8,11.2,9,6.4),'deep_zinc'), E((4.8,7,6,6.4,9,11.2),'deep_zinc')]
    for y in (0,15):
        column += [E((0,y,6,11,y+1,10),'deep_zinc'), E((6,y,0,10,y+1,6),'deep_zinc')]
    add('angle_column',column,['TI','TA','TN'],6)
    def diagonal(angle, z):
        return [bar((7.3,y,z,8.7,y+11.25,z+.8),'zinc','z',[8,8,8],angle) for y in (-3.25,8)]
    brace = diagonal(-45,7.6)
    add('diagonal_brace',brace,['  N',' A ','N  '],6)
    add('cross_brace',diagonal(-45,7.1)+diagonal(45,8.1)+[E((6.7,6.7,6.95,9.3,9.3,9.05),'deep_zinc')],['N N',' A ','N N'],4)
    bracket = [E((6,3,14,10,15,16),'zinc'),E((7,13,0,9,15,14),'deep_zinc'),
               bar((7.4,2,8,8.6,16,9),'zinc','x',[8,9,8.5],-45)]
    add('cantilever',bracket,['TTI',' AI','  I'],4)
    add('line_sign',[E((2,4,15,14,12,16),'deep_zinc',north='warning')],['YNY','NTN'],4)


def cee_pack(assets, write):
    folder = assets.parents[1] / 'resourcepacks/distribution'
    textures = folder / 'assets/electroenergetics/textures/block'
    (textures/'hanging_insulator').mkdir(parents=True, exist_ok=True)
    write(folder/'pack.mcmeta', {'pack':{'pack_format':34, 'description':'Signalworks · 城乡配电设施 / CEE 1.1.1'}})
    def finish(image, name):
        image.save(textures/(name+'.png'), compress_level=0)
    cement, d = surface('distribution_pole', '#bbb7a9', 32, 12)
    for x in range(0,32,8):
        d.line((x,0,x,31),'#99988f')
        d.line((x+7,0,x+7,31),'#c9c4b8')
    for y in (18,24):
        d.rectangle((0,y,7,y+2),'#dbad37')
        d.rectangle((0,y+3,7,y+5),'#373a3a')
    d.rectangle((0,1,7,2),'#797e7e')
    d.line((0,1,7,1),'#a2aab2')
    d.rectangle((2,6,5,10),'#235985')
    d.line((3,7,4,7),ICE)
    d.line((3,9,4,9),ICE)
    finish(cement, 'concrete_pole')
    steel,d = surface('steel','#8d999a',32,11)
    d.rectangle((0,2,12,9),(0,0,0,0))
    d.line((0,2,12,9),'#849298',2)
    d.line((0,2,12,9),'#697987')
    d.rectangle((26,0,31,2),'#6b7779')
    d.point((27,1),ICE)
    d.point((30,1),ICE)
    finish(steel,'pole_mount')
    connector,d = surface('contact','#b48557',16,8)
    d.rectangle((0,2,3,5),'#986043')
    d.line((0,3,3,3),'#d5a35b')
    d.line((0,5,3,5),'#6e4a3b')
    d.rectangle((0,6,11,15),'#b2c8c4')
    d.line((0,6,5,6),ICE)
    d.line((0,7,5,7),'#9cb1b0')
    d.rectangle((14,0,15,7),'#636d70')
    finish(connector,'connector')
    glass,d = surface('jade_string','#5eaf9f',16)
    d.rectangle((0,0,7,1),'#868e8a')
    d.rectangle((0,2,7,9),'#368374')
    d.rectangle((1,3,6,8),'#68c1ac')
    d.rectangle((2,4,5,7),'#397c71')
    d.rectangle((3,5,4,6),'#b2beb4')
    d.line((1,3,4,3),'#a6ebce')
    d.rectangle((0,10,15,11),'#4c9188')
    for x in (2,3,10,11):
        d.point((x,10),'#aae1cc')
    d.rectangle((0,12,15,15),(0,0,0,0))
    d.rectangle((0,13,7,14),'#727e7d')
    finish(glass,'hanging_insulator/base')
