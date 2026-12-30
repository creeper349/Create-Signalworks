"""Original item icons on a 16 by 16 pixel grid."""
from PIL import Image, ImageDraw
from pixel_materials import save, BLACK, INK, SLATE, TIN, SNOW, ICE, AQUA, EMERALD, BLUE, NAVY, GOLD, RAW, ROSE


def items():
    for name in ('handset', 'fiber_spool', 'printed_note', 'circuit_board', 'camera_module', 'radio_card',
                 'diagnostic_tool', 'scanner', 'access_card', 'blueprint', 'robot', 'battery_pack', 'data_drive', 'line_builder', 'conduit_reel'):
        image = Image.new('RGBA', (16, 16))
        d = ImageDraw.Draw(image)
        box = d.rectangle
        line = d.line
        dot = d.point
        if name == 'conduit_reel':
            d.ellipse((1,1,13,14),INK,BLACK)
            for x,color in ((2,RAW),(3,GOLD),(4,ROSE),(5,TIN),(6,BLUE),(7,AQUA)):
                d.ellipse((x,3,x+6,12),color,INK)
            d.ellipse((7,2,15,13),TIN,BLACK)
            d.ellipse((8,3,14,12),INK,SNOW)
            d.ellipse((10,6,12,9),BLUE)
            line([(5,12),(4,14),(1,14),(1,11)],GOLD)
            box((0,8,2,10),INK,RAW)
        elif name == 'line_builder':
            box((2,3,13,9), GOLD,INK)
            box((3,4,8,7),NAVY,SLATE)
            line((4,6,6,6),AQUA)
            box((9,1,13,7),INK,BLACK)
            box((10,2,12,5),BLUE)
            dot((10,2),AQUA)
            line((5,10,2,14),INK,2)
            line((10,10,13,14),INK,2)
            line((7,10,7,15),RAW,2)
            line((5,10,2,14),TIN)
            line((10,10,13,14),TIN)
            line((3,8,12,8),RAW)
        elif name == 'handset':
            d.rounded_rectangle((3, 0, 12, 15), 2, INK, BLACK)
            line((3, 2, 3, 12), TIN)
            box((4, 2, 11, 12), NAVY)
            d.polygon([(4, 8), (11, 3), (11, 12), (4, 12)], EMERALD)
            line((6, 1, 8, 1), SLATE)
            dot((10, 1), BLUE)
            line((7, 14, 8, 14), TIN)
            for x, color in [(5, AQUA), (7, ICE), (9, GOLD)]:
                box((x, 10, x + 1, 11), color)
                dot((x + 1, 10), NAVY)
            line((5, 3, 7, 3), ICE)
            dot((10, 3), AQUA)
        elif name == 'fiber_spool':
            box((3, 4, 12, 12), NAVY, BLACK)
            d.ellipse((1, 9, 14, 15), SLATE, BLACK)
            d.ellipse((2, 9, 13, 13), BLUE)
            for y in range(5, 11, 2):
                line([(3, y), (5, y + 1), (10, y + 1), (12, y)], NAVY)
                line((5, y + 2, 10, y + 2), BLUE)
            d.ellipse((1, 0, 14, 6), TIN, INK)
            d.ellipse((5, 2, 10, 4), BLACK, SLATE)
            line([(11, 9), (14, 8), (14, 5)], BLACK)
            box((13, 4, 15, 6), NAVY, BLUE)
            dot((14, 3), GOLD)
        elif name in ('printed_note', 'blueprint'):
            color = '#ffefce' if name == 'printed_note' else NAVY
            d.polygon([(2, 1), (11, 1), (14, 4), (14, 14), (2, 14)], color, RAW if name == 'printed_note' else BLUE)
            d.polygon([(11, 1), (11, 4), (14, 4)], GOLD if name == 'printed_note' else SNOW)
            if name == 'printed_note':
                for y, length in [(4, 4), (6, 7), (8, 6), (10, 4)]:
                    line((4, y, 4 + length, y), RAW)
                dot((11, 12), ROSE)
            else:
                line([(4, 4), (4, 12), (12, 12), (12, 7), (8, 7), (8, 4), (4, 4)], ICE)
                line((8, 9, 8, 12), AQUA)
        elif name in ('circuit_board', 'radio_card', 'camera_module'):
            box((1, 4, 14, 13), EMERALD, INK)
            for x in range(3, 14, 2):
                line((x, 13, x, 14), GOLD)
                line((x, 5, x, 7), AQUA)
            line((2, 11, 11, 11), RAW)
            box((4, 6, 10, 10), INK, BLACK)
            dot((5, 7), TIN)
            box((12, 6, 13, 8), TIN)
            if name == 'radio_card':
                line((1, 0, 1, 11), BLACK, 2)
                line((1, 1, 1, 6), TIN)
                for r in (3, 5):
                    d.arc((8 - r, 5 - r, 8 + r, 5 + r), 208, 332, AQUA)
            elif name == 'camera_module':
                d.ellipse((3, 2, 12, 11), INK, TIN)
                d.ellipse((5, 4, 10, 9), NAVY, BLACK)
                line((6, 6, 7, 5), ICE)
        elif name == 'access_card':
            d.rounded_rectangle((0, 3, 15, 13), 1, ICE, INK)
            box((1, 4, 14, 5), NAVY)
            box((2, 7, 5, 10), GOLD, RAW)
            for y in (8, 10):
                line((8, y, 13, y), TIN)
            line((1, 12, 14, 12), EMERALD)
        elif name in ('scanner', 'diagnostic_tool'):
            if name == 'scanner':
                box((5, 8, 9, 15), INK, BLACK)
                box((2, 2, 13, 9), GOLD, INK)
                box((3, 3, 12, 7), NAVY, BLACK)
                line((4, 5, 11, 5), ROSE)
                line((6, 11, 6, 13), SLATE)
            else:
                box((4, 1, 11, 14), GOLD, BLACK)
                box((5, 3, 10, 8), INK)
                line([(5, 7), (6, 7), (7, 4), (8, 6), (10, 6)], AQUA)
                box((6, 10, 9, 12), SLATE, INK)
                line((6, 0, 9, 0), TIN)
        elif name == 'robot':
            box((5, 0, 10, 4), SNOW, SLATE)
            line((6, 2, 9, 2), INK)
            dot((6, 2), AQUA)
            dot((9, 2), AQUA)
            for x in (4, 9):
                box((x, 9, x + 2, 15), SLATE, BLACK)
                box((x, 11, x + 2, 13), TIN)
            for x in (1, 12):
                box((x, 5, x + 2, 11), TIN, INK)
                box((x, 5, x + 2, 7), GOLD)
            box((4, 5, 11, 10), SNOW, SLATE)
            box((6, 6, 9, 8), INK)
            line((7, 7, 8, 7), AQUA)
        else:
            box((4, 2, 11, 14), SLATE, INK)
            box((5, 0, 10, 2), TIN, BLACK)
            box((5, 4, 10, 12), INK)
            if name == 'battery_pack':
                line([(8, 5), (6, 8), (9, 8), (7, 11)], GOLD)
            else:
                line((6, 5, 9, 5), AQUA)
                box((6, 9, 9, 11), TIN)
        save(image, name, 'item')
