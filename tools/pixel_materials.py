"""Native-pixel surfaces for Signalworks. Coordinates are physical texels, with no resampling."""

from pathlib import Path
from random import Random
from PIL import Image, ImageDraw, ImageColor

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/signalworks/textures'
BLACK, INK, SLATE, TIN = '#131a21', '#26303a', '#53616c', '#83909a'
SNOW, ICE, WHITE = '#c9cdd0', '#e3e7e5', '#f7fbf9'
AQUA, EMERALD, BLUE, NAVY = '#78fbd8', '#32766d', '#429cbe', '#274b6a'
GOLD, RAW, ROSE = '#f9bd56', '#a76944', '#e3624d'
BASE = {
    'shell': '#444e56', 'steel': '#6e7881', 'polymer': '#ced2d3', 'rubber': '#252932',
    'contact_mount': '#333941', 'turret_barrel': '#4c555b', 'tower': '#797d80',
    'fiber_sheath': '#182131', 'fiber_core': '#4888b7', 'anodized': '#323840',
    'rubber_trim': '#222931', 'ptz_housing': '#303b46', 'terminals': '#565f67',
    'lcd_glass': '#202832', 'aux_emitter': '#fff3bb', 'ivory': '#ede8d9', 'safety': '#d9983b',
    'aluminium': '#a5b1bb', 'slate': '#28343e', 'copper': '#b67851', 'cyan': '#36848d',
    'coal': '#212327', 'glass': '#304659', 'wood': '#916143', 'red': '#b34943'
}
# Texture atlas regions start in the upper left. One model unit is 1/16 block.
DENSITY = {}


def save(image, name, category='block'):
    path = ROOT / category / f'{name}.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path, format='PNG', compress_level=0)


def tint(color, amount):
    return tuple(max(0, min(255, v + amount)) for v in ImageColor.getrgb(color))


def surface(name, base, size=16, grain=5):
    image = Image.new('RGBA', (size, size))
    r = Random('SW.' + name)
    for y in range(size):
        row = r.choice((-4, -2, 0, 0, 2)) if name in ('steel', 'aluminium', 'tower', 'wood') else 0
        for x in range(size):
            delta = r.randrange(-grain, grain + 1)
            if name == 'wood' and y % 5 == 0:
                delta -= 13
            image.putpixel((x, y), tint(base, row + delta))
    return image, ImageDraw.Draw(image)


def panel(name, w, h, color, density=2):
    DENSITY[name] = density
    w, h = int(w * density), int(h * density)
    size = 16 if max(w, h) <= 16 else 32
    assert max(w, h) <= size, name
    image, d = surface(name, color, size)
    bevel(d, 0, 0, w - 1, h - 1, color)
    return image, d, w, h


def bevel(d, x0, y0, x1, y1, color):
    d.line([(x0, y1), (x0, y0), (x1, y0)], tint(color, 21))
    d.line([(x1, y0), (x1, y1), (x0, y1)], tint(color, -28))


def screws(d, w, h):
    for x in (1, w - 2):
        for y in (1, h - 2):
            d.point((x, y), SLATE)


def grille(d, x, y, w, h):
    for j in range(y, y + h - 1, 2):
        d.line((x, j, x + w - 1, j), BLACK)
        d.line((x, j + 1, x + w - 1, j + 1), SLATE)


def socket(d, x, y, lit):
    d.rectangle((x, y, x + 3, y + 3), BLACK, SLATE)
    d.line((x + 1, y + 1, x + 2, y + 1), BLUE if lit else NAVY)
    d.point((x + 1, y + 2), AQUA if lit else INK)


def worker_skins():
    for index, light in enumerate((SLATE, GOLD, AQUA, BLUE)):
        skin = Image.new('RGBA', (64, 32), INK)
        d = ImageDraw.Draw(skin)
        def casing(u, v, w, h, z, color):
            d.rectangle((u, v, u + 2 * (w + z) - 1, v + z + h - 1), color)
            for x, size in ((u, z), (u + z, w), (u + z + w, z), (u + z * 2 + w, w)):
                bevel(d, x, v + z, x + size - 1, v + z + h - 1, color)
        casing(0, 0, 7, 6, 6, SNOW)
        casing(28, 0, 6, 3, 1, BLACK)
        d.rectangle((29, 1, 34, 3), BLACK)
        for x in (30, 33):
            d.line((x, 2, x+1, 2), light)
        for x in (1, 14, 21):
            d.rectangle((x, 8, x + 2, 9), SLATE)
            d.point((x, 8), RAW)
        casing(44, 0, 4, 2, 4, SLATE)
        casing(0, 13, 8, 10, 4, SNOW)
        d.rectangle((0, 24, 23, 26), INK)
        d.line((4, 18, 11, 18), ICE)
        d.rectangle((5, 19, 10, 21), INK)
        d.line((6, 20, 8, 20), light)
        d.line((5, 23, 7, 23), TIN)
        casing(26, 5, 6, 8, 2, SLATE)
        d.rectangle((36, 8, 41, 13), INK)
        for x in (37, 39):
            d.line((x, 9, x, 12), TIN)
        casing(0, 27, 6, 2, 3, SLATE)
        casing(46, 7, 4, 3, 4, '#d9923d')
        d.line((48, 12, 60, 12), RAW)
        for u, h in ((25, 11), (38, 10)):
            casing(u, 16, 3, h, 3, SNOW)
            d.rectangle((u, 22, u + 11, 23), SLATE)
            d.line((u, 22, u + 11, 22), INK)
            d.rectangle((u, 27, u + 11, 18 + h), INK)
            d.line((u + 4, 24, u + 4, 25), TIN)
        casing(48, 25, 4, 2, 4, INK)
        d.line((52, 29, 55, 29), TIN)
        save(skin, 'robot_' + str(index), 'entity')


def materials():
    worker_skins()
    for name, color in BASE.items():
        image, d = surface(name, color, grain=8 if name == 'tower' else 5)
        if name == 'tower':
            for y in (0, 14):
                d.line((0, y, 15, y), TIN)
                for x in range(1, 16, 3):
                    d.point((x, y + 1), SLATE)
        if name == 'terminals':
            grille(d, 5, 6, 6, 4)
        if name == 'lcd_glass':
            d.line((0, 0, 15, 0), INK)
        save(image, name)
    for name in ('contact_pin', 'contact_optic', 'fiber_jack'):
        image, d, _, _ = panel(name, 2, 2, INK)
        if name == 'contact_pin':
            d.rectangle((1, 1, 2, 2), RAW)
            d.point((1, 1), GOLD)
        else:
            socket(d, 0, 0, True)
        save(image, name)
    image, d = surface('vents', SLATE)
    grille(d, 2, 2, 12, 12)
    save(image, 'vents')
    for name, size in (('ptz_lens', 8), ('turret_lens', 4)):
        image = Image.new('RGBA', (16, 16), BLACK)
        art = ImageDraw.Draw(image)
        if size == 8:
            art.ellipse((4, 4, 11, 11), fill=INK, outline=TIN)
            art.ellipse((6, 6, 9, 9), fill=NAVY)
            art.line((6, 7, 7, 6), ICE)
            art.point((9, 8), BLUE)
        else:
            art.rectangle((7, 7, 8, 8), NAVY)
            art.point((7, 7), ICE)
        save(image, name)
    image, d, w, h = panel('keyboard', 11, 4, '#32383f')
    for y in range(1, 7, 2):
        for x in range(1, 21, 2):
            d.line((x, y, x + 1, y), BLACK if x < 17 else SLATE)
            d.point((x, y), TIN if x < 17 else ICE)
    d.line((6, 6, 13, 6), TIN)
    save(image, 'keyboard')
    image, d, w, h = panel('tray', 10, 4, INK)
    d.rectangle((2, 0, 17, 7), SNOW)
    for y in (2, 4):
        d.line((4, y, 13, y), TIN)
    save(image, 'tray')
    image, d, w, h = panel('charge_pad', 10, 10, INK)
    d.ellipse((3, 3, 16, 16), outline=SLATE)
    d.line([(11, 5), (7, 10), (12, 10), (8, 15)], AQUA)
    for x in (8, 11):
        d.point((x, 17), GOLD)
    save(image, 'charge_pad')
    for lit in (False, True):
        indicator = AQUA if lit else '#374147'
        for family, dims, base in (
                ('sensor', (10, 9), '#304151'), ('logic_unit', (14, 12), '#465760'),
                ('card_reader', (10, 11), '#252d36'), ('smart_light', (12, 14), '#979da0'),
                ('data_rack', (14, 16), '#2c3742'),
                ('robot_dock', (12, 12), SNOW),
                ('electric_furnace', (16, 16), '#596572'), ('furnace_array', (16, 16), '#c1c6c6'),
                ('core_switch', (16, 12), '#304251'), ('computer', (14, 9), INK), ('switch', (14, 10), '#354451'), ('relay', (12, 7), SNOW),
                ('camera', (8, 6), '#343d45'), ('printer', (14, 9), SNOW), ('speaker', (10, 10), INK),
                ('charger', (10, 5), SLATE), ('ptz', (12, 5), SNOW), ('turret', (12, 5), SLATE),
                ('station', (6, 11), ICE), ('station_medium', (4, 12), ICE), ('station_long', (4, 12), SNOW),
                ('lcd', (16, 16), BLACK)):
            name = family + ('_on' if lit else '_off')
            image, d, w, h = panel(name, *dims, base, 1 if family == 'lcd' else 2)
            if family in ('lcd', 'computer'):
                d.rectangle((1, 1, w - 2, h - 2), '#18222c' if not lit else '#254354')
                if lit and family == 'computer':
                    d.rectangle((1, 1, w - 2, 2), NAVY)
                    d.rectangle((2, 4, 9, 14), '#1b333d')
                    d.rectangle((11, 4, w - 3, 10), INK)
                    d.line([(12, 8), (14, 7), (15, 8), (17, 5), (21, 9), (24, 6)], AQUA)
                    for y in (5, 8, 11):
                        d.line((3, y, 6, y), ICE)
                        d.point((8, y), GOLD)
                    d.line((11, 12, 17, 12), ICE)
                    d.line((11, 14, 21, 14), BLUE)
                if family == 'computer':
                    d.point((w - 4, h - 1), indicator)
            elif family == 'sensor':
                d.rounded_rectangle((2, 3, 13, 14), 4, BLACK)
                d.ellipse((4, 4, 12, 12), SLATE, TIN)
                d.ellipse((5, 5, 11, 11), ICE)
                d.line((6, 7, 10, 7), SNOW)
                d.line((7, 5, 7, 10), WHITE)
                for yy in (5, 8, 11):
                    d.line((15, yy, 17, yy), indicator if yy == 5 else TIN)
            elif family == 'logic_unit':
                for i in range(4):
                    x = 2 + i * 6
                    d.rectangle((x, 2, x+5, 21), SLATE, INK)
                    d.rectangle((x+1, 3, x+4, 5), TIN)
                    d.rectangle((x+1, 7, x+4, 11), '#2d3943')
                    d.line((x+2, 8, x+3, 8), indicator)
                    d.point((x+2, 10), GOLD if lit and i == 0 else SLATE)
                    d.line((x+1, 14, x+4, 14), ICE)
                    for yy in (17, 19):
                        d.line((x+1, yy, x+4, yy), BLACK)
            elif family == 'card_reader':
                d.line((4, 3, 15, 3), indicator)
                for i in range(3):
                    d.arc((4-i*2, 6-i*2, 9+i*2, 11+i*2), -55, 55, ICE)
                d.rounded_rectangle((4, 12, 12, 17), 1, '#7196a4', ICE)
                d.line((5, 14, 11, 14), NAVY)
                d.line((3, 19, 16, 19), BLACK)
            elif family == 'smart_light':
                d.rectangle((1, 1, 22, 26), INK)
                for i in range(3):
                    x = 3 + i * 6
                    d.rectangle((x, 3, x+5, 24), '#fff4d3' if lit else '#afb9bf', '#ffdb91' if lit else TIN)
                    d.line((x+1, 4, x+1, 23), WHITE if lit else ICE)
                    for yy in (7, 12, 17, 22):
                        d.point((x+3, yy), '#fffdf1' if lit else SNOW)
            elif family == 'data_rack':
                for bank in range(2):
                    for row in range(4):
                        x, y = 2 + bank * 12, 4 + row * 6
                        d.rectangle((x, y, x + 11, y + 5), SLATE, BLACK)
                        d.rectangle((x+1, y+1, x+2, y+4), TIN)
                        for col in (3, 5, 7):
                            d.line((x+col, y+1, x+col, y+3), INK)
                        d.point((x+9, y+2), GOLD if lit and row == 3 else indicator)
                        d.point((x+9, y+3), EMERALD if lit else INK)
                d.line((3, 2, 11, 2), TIN)
                d.line((22, 29, 24, 29), indicator)
            elif family == 'robot_dock':
                d.rectangle((3, 3, 20, 17), INK, SLATE)
                d.rectangle((6, 6, 16, 13), BLACK, ICE)
                d.rectangle((17, 8, 18, 11), ICE)
                for x in (8, 11, 14):
                    d.line((x, 8, x, 11), indicator)
                for x in (3, 6, 9):
                    d.line((x, 20, x + 1, 20), TIN)
                d.line((17, 20, 19, 20), indicator)
            elif family == 'electric_furnace':
                d.rectangle((2, 3, 29, 26), INK, BLACK)
                d.rectangle((4, 4, 27, 24), TIN, SLATE)
                d.rectangle((7, 7, 24, 21), BLACK, INK)
                d.rectangle((9, 9, 22, 19), '#773828' if lit else '#181f25')
                if lit:
                    for y in range(11, 20, 3):
                        d.line((10, y, 21, y), ROSE)
                        d.line((11, y + 1, 20, y + 1), GOLD)
                d.line((5, 25, 14, 25), GOLD)
                for x in range(5, 15, 3):
                    d.point((x, 25), BLACK)
                d.rectangle((21, 27, 26, 28), INK)
                d.line((22, 27, 24, 27), indicator)
            elif family == 'furnace_array':
                d.rectangle((3, 4, 28, 19), BLACK, SLATE)
                d.rectangle((5, 6, 26, 17), NAVY if lit else INK)
                if lit:
                    for y in (7, 11, 15):
                        d.line((6, y, 12, y), ICE)
                        d.line((15, y, 22, y), GOLD if y == 11 else AQUA)
                        d.point((25, y), ICE)
                for x in (4, 10, 16, 22):
                    d.rectangle((x, 22, x + 4, 25), INK, TIN)
                    d.line((x + 1, 23, x + 3, 23), indicator if x < 20 else ROSE)
                grille(d, 3, 27, 26, 2)
            elif family == 'core_switch':
                for y in (4, 9, 14, 19):
                    d.rectangle((3, y - 1, w - 4, y + 3), INK)
                    for x in range(4, 28, 4):
                        d.line((x, y + 3, x + 1, y + 3), indicator)
                screws(d, w, h)
            elif family == 'switch':
                screws(d, w, h)
                for row in (2, 11):
                    d.rectangle((2, row, w - 3, row + 5), BLACK)
                    for x in range(3, 22, 6):
                        d.line((x, row + 6, x + 2, row + 6), indicator)
                        d.point((x + 3, row + 6), GOLD if lit else SLATE)
                d.line((3, 10, w - 4, 10), TIN)
            elif family == 'relay':
                screws(d, w, h)
                d.rectangle((3, 3, 11, 10), SLATE, INK)
                d.rectangle((4, 4, 10, 7), ROSE if lit else RAW)
                for x in (14, 18):
                    d.rectangle((x, 4, x + 2, 8), INK)
                    d.line((x, 8, x + 2, 8), indicator)
                d.line((4, 11, 19, 11), RAW)
            elif family == 'speaker':
                d.ellipse((1, 1, 18, 18), fill=BLACK, outline=TIN)
                d.ellipse((4, 4, 15, 15), fill=INK, outline=SLATE)
                d.ellipse((7, 7, 12, 12), fill=BLACK, outline=SLATE)
                for y in range(2, 18):
                    for x in range(2 + y % 2, 18, 2):
                        if (x - 9.5) ** 2 + (y - 9.5) ** 2 < 64:
                            d.point((x, y), '#404851')
                d.point((17, 18), indicator)
            elif family == 'printer':
                d.rectangle((1, 1, 26, 5), SLATE)
                d.rectangle((3, 2, 11, 4), NAVY if lit else INK)
                d.line((15, 3, 17, 3), indicator)
                d.line((19, 3, 21, 3), ROSE)
                d.rectangle((3, 7, 24, 11), BLACK)
                d.line((3, 14, 23, 14), TIN)
                d.line((10, 15, 17, 15), SLATE)
            elif family.startswith('station'):
                d.line((1, 2, 1, h - 3), WHITE)
                d.line((1, h - 5, w - 2, h - 5), TIN)
                d.line((2, h - 3, 3, h - 3), EMERALD if lit else TIN)
                d.point((w - 3, h - 3), indicator)
            elif family == 'camera':
                for x in (1, w - 3):
                    d.rectangle((x, 3, x + 1, 8), SLATE)
                    d.point((x, 4), indicator)
            else:
                screws(d, w, h)
                grille(d, 3, 2, w - 10, 6)
                d.rectangle((w - 6, 3, w - 4, 5), BLACK)
                d.point((w - 5, 4), indicator)
                if family == 'turret':
                    d.line((2, h - 2, w - 3, h - 2), GOLD)
                    for x in range(4, w - 3, 4):
                        d.line((x, h - 2, x + 1, h - 2), BLACK)
            save(image, name)
