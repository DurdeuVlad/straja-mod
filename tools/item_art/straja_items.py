"""Straja item textures (original pixel art). Regenerate with:
    python3 tools/item_art/straja_items.py
Writes 16x16 PNGs to src/main/resources/assets/straja/textures/item/.
"""
import os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from px import S, sheet, hotbar, hexrgb, RAMPS

SPR = {}
def spr(f): SPR[f.__name__] = f; return f

def R(s, x, y, rows, key): s.rows(x, y, rows, key)

@spr
def baton():
    s = S()
    s.diag(4, 11, 13, 'black', w=4)          # shaft
    s.diag(1, 14, 4, 'black', w=4)           # grip
    s.diag(12, 3, 13, 'steel', w=4)          # end cap
    s.rows(4, 11, ['TT.', 'TTT', '.TT'], {'T': 'black'})
    s.rows(5, 12, ['..', '.TT', '.TT'], {'T': 'black'})   # tonfa side handle
    for i in range(1, 5):                     # grip ridges
        s.c(i + 1, 15 - i, ('black', 4)) if i % 2 else None
    img = s.render(); px = img.load()
    for y in range(16):
        for x in range(16):
            if px[x, y][3] and px[x, y][:3] == hexrgb(RAMPS['black'][3])[:3]: px[x, y] = hexrgb(RAMPS['black'][4])
    return img

@spr
def crowbar():
    s = S()
    s.diag(3, 12, 10, 'red', w=3)
    s.rows(9, 1, [
        '..RRR.',
        '.RRRRR',
        'RRR.RR',
        'RR...R',
        'R.....',
    ], {'R': 'red'})
    s.rows(1, 13, ['SS.', 'SSS', '.SS'], {'S': 'steel'})
    s.p(14, 4, 'steel'); s.p(14, 3, 'steel')
    s.c(11, 2, ('red', 4)); s.c(6, 8, ('red', 4)); s.c(8, 6, ('red', 4)); s.c(4, 10, ('red', 4))
    return s.render()

@spr
def cuffs():
    s = S()
    s.disc(5.0, 5.0, 4.2, 'steel', ring=1.6)
    s.disc(11.0, 11.0, 4.2, 'steel', ring=1.6)
    s.p(8, 8, 'dsteel'); s.p(7, 8, 'dsteel'); s.p(8, 7, 'dsteel')
    s.c(3, 2, ('steel', 4)); s.c(2, 3, ('steel', 4)); s.c(9, 8, ('steel', 4)); s.c(8, 9, ('steel', 4))
    return s.render()

@spr
def cuff_key():
    s = S()
    s.disc(4.5, 4.5, 3.6, 'brass', ring=1.2)
    s.rows(6, 6, [
        'BB.......',
        'BBB......',
        '.BBB.....',
        '..BBB....',
        '...BBB...',
        '....BBB..',
        '.....BBB.',
        '....BBBB.',
        '....BB.B.',
    ], {'B': 'brass'})
    s.c(2, 2, ('brass', 4)); s.c(3, 1, ('brass', 4))
    return s.render()

@spr
def bolt_cutters():
    s = S()
    s.line(9, 5, 13, 1, 'steel', w=2)       # upper jaw
    s.line(10, 6, 14, 2, 'steel', w=2)      # lower jaw
    s.disc(9.5, 6.5, 1.8, 'dsteel')         # pivot
    s.line(8, 6, 5, 8, 'steel', w=2)
    s.line(5, 8, 0, 11, 'red', w=2)
    s.line(9, 8, 7, 11, 'steel', w=2)
    s.line(7, 11, 5, 14, 'red', w=2)
    s.c(9, 6, ('steel', 4)); s.c(13, 1, ('steel', 3))
    return s.render()
@spr
def keychain():
    s = S()
    s.disc(5.0, 4.5, 3.8, 'steel', ring=2.3)
    s.rows(2, 8, [
        '.GGG.',
        'GG.GG',
        '.GGG.',
        '..GG.',
        '..GGG',
        '..GG.',
        '..GGG',
        '..GG.',
    ], {'G': 'brass'})
    s.rows(8, 6, [
        'SSS....',
        'S.SS...',
        'SSSS...',
        '..SSS..',
        '...SSS.',
        '....SSS',
        '...SSSS',
        '....S.S',
    ], {'S': 'steel'})
    s.c(3, 1, ('steel', 4)); s.c(2, 2, ('steel', 4))
    return s.render()
@spr
def archive_document():
    s = S()
    s.rect(3, 1, 12, 14, 'white')
    s.p(12, 1, None); s.p(11, 1, None); s.p(12, 2, None)
    s.p(11, 2, 'white')
    for y in (4, 6, 8):
        for x in range(5, 11): s.c(x, y, ('steel', 2))
    for x in range(5, 9): s.c(x, 10, ('steel', 2))
    s.disc(9.5, 11.5, 1.8, 'blueink', ring=1.0)
    s.c(11, 2, ('white', 1))
    return s.render()

@spr
def archive_folder():
    s = S()
    s.rect(1, 4, 14, 13, 'manila')
    s.rect(1, 3, 6, 3, 'manila')
    s.rect(3, 2, 13, 4, 'white')             # papers peeking
    s.rect(1, 6, 14, 13, 'manila')
    for x in range(5, 11): s.c(x, 9, ('manila', 1))
    s.rect(6, 8, 9, 10, 'red')               # label strip / tie
    s.c(7, 9, ('red', 4))
    return s.render()

@spr
def archive_stamp():
    s = S()
    s.disc(7.5, 3.5, 2.6, 'wood')            # knob
    s.rect(6, 5, 9, 8, 'wood')               # neck
    s.rect(3, 9, 12, 11, 'steel')            # base plate
    s.rect(3, 12, 12, 13, 'blueink')         # inked rubber
    s.c(6, 2, ('wood', 4))
    return s.render()

@spr
def carbon_paper():
    s = S()
    s.rect(5, 1, 14, 12, 'white')            # copy sheet behind
    s.rect(1, 3, 11, 14, 'navy')             # carbon sheet in front
    for y in (6, 8, 10):
        for x in range(3, 9): s.c(x, y, ('navy', 3))
    s.c(2, 4, ('navy', 4)); s.c(3, 4, ('navy', 4))
    return s.render()

def book(cover, emblem):
    s = S()
    s.rect(3, 1, 13, 14, 'white')            # pages block
    s.rect(2, 1, 12, 14, cover)              # cover
    s.rect(2, 1, 3, 14, cover)
    for y in range(2, 14): s.c(13, y, ('white', 2) if y % 2 else ('white', 3))
    for y in range(1, 15): s.c(3, y, (cover, 1))
    emblem(s)
    return s

@spr
def fine_book():
    def e(s):
        s.disc(8, 7.5, 2.6, 'gold')
        s.c(8, 7, ('gold', 1)); s.c(8, 8, ('gold', 1)); s.c(7, 6, ('gold', 4))
        for x in range(5, 11): s.c(x, 12, ('gold', 3))
    return book('red', e).render()

@spr
def order_book():
    def e(s):
        s.rows(6, 4, ['..G..', '.GGG.', 'GGGGG', '.GGG.', 'G...G'], {'G': 'gold'})
        for x in range(5, 11): s.c(x, 11, ('gold', 3))
    return book('navy', e).render()

@spr
def mission_carnet():
    s = S()
    s.rect(4, 2, 12, 14, 'white')
    s.rect(3, 2, 11, 14, 'green')
    for y in range(3, 14): s.c(12, y, ('white', 3))
    s.rect(3, 9, 11, 10, 'gold')             # elastic band
    s.rect(5, 4, 9, 6, 'paper')              # label
    s.c(6, 5, ('paper', 0)); s.c(7, 5, ('paper', 0)); s.c(8, 5, ('paper', 0))
    return s.render()

@spr
def fine_notice():
    s = S()
    s.rect(2, 1, 13, 14, 'white')
    s.rect(2, 1, 13, 4, 'red')
    for x in range(3, 13): s.c(x, 2, ('red', 3))
    for y in (6, 8):
        for x in range(4, 12): s.c(x, y, ('steel', 2))
    s.disc(10, 11.5, 1.6, 'gold')
    for x in range(4, 8): s.c(x, 11, ('steel', 2))
    for x in range(2, 14, 2): s.c(x, 14, None)      # perforated bottom
    return s.render()

@spr
def head_sack():
    s = S()
    s.rows(0, 0, [
        '................',
        '.....BBBBBB.....',
        '....BBBBBBBB....',
        '...BBBBBBBBBB...',
        '..BBBBBBBBBBBB..',
        '..BBBBBBBBBBBB..',
        '..BBBBBBBBBBBB..',
        '..BBBBBBBBBBBB..',
        '...BBBBBBBBBB...',
        '....BBBBBBBB....',
        '.....BBBBBB.....',
        '.....rrrrrrr....',
        '....BBBBBBBBr...',
        '...BBBBBBBBBBr..',
        '...BBB.BB.BBBr..',
        '..............r.',
    ], {'B': 'burlap', 'r': 'rope'})
    for y in range(3, 10):
        s.c(6, y, ('burlap', 1)) if y % 2 else s.c(9, y, ('burlap', 1))
    s.c(5, 3, ('burlap', 4)); s.c(4, 4, ('burlap', 4)); s.c(6, 2, ('burlap', 4))
    return s.render()
@spr
def official_envelope():
    s = S()
    s.rect(1, 3, 14, 12, 'paper')
    for i in range(7):
        s.c(1 + i, 4 + i // 1 if i < 5 else 8, ('paper', 1))
    pts = [(2, 4), (3, 5), (4, 6), (5, 7), (6, 8), (7, 8), (8, 8), (9, 8), (10, 7), (11, 6), (12, 5), (13, 4)]
    for x, y in pts: s.c(x, y, ('paper', 1))
    s.disc(7.5, 8.5, 2.0, 'red')
    s.c(7, 8, ('red', 4))
    return s.render()

@spr
def rope():
    s = S()
    s.disc(7.5, 8.5, 6.2, 'rope', ring=3.6)
    s.disc(7.5, 8.5, 2.6, 'rope', ring=0.9)
    s.line(12, 3, 14, 1, 'rope', w=2)
    img = s.render()
    px = img.load()
    from px import hexrgb, RAMPS
    for y in range(16):
        for x in range(16):
            if px[x, y][3] and px[x, y][:3] == hexrgb(RAMPS['rope'][2])[:3] and (x + 2 * y) % 4 == 0:
                px[x, y] = hexrgb(RAMPS['rope'][4])
            elif px[x, y][3] and px[x, y][:3] == hexrgb(RAMPS['rope'][3])[:3] and (x + 2 * y) % 4 == 2:
                px[x, y] = hexrgb(RAMPS['rope'][1])
    return img
@spr
def alarm_whistle():
    s = S()
    s.rows(2, 5, [
        'BBBBBBBB....',
        'BBBBBBBBBB..',
        'BBBBBBBBBBB.',
        'BBBBB.BBBBB.',
        '.BBBBBBBBBB.',
        '..BBBBBBBB..',
        '...BBBBBB...',
    ], {'B': 'brass'})
    s.rect(0, 5, 2, 7, 'brass')
    s.c(7, 8, None)
    s.line(12, 5, 14, 2, 'red', w=1)         # lanyard
    s.line(14, 2, 11, 1, 'red', w=1)
    return s.render()

def coin(metal, mark):
    """A struck coin: rim, sunken field and the tier's mark."""
    def draw():
        s = S()
        s.disc(7.5, 7.5, 6.2, metal)
        for y in range(16):
            for x in range(16):
                d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5
                if 4.0 < d <= 5.0: s.c(x, y, (metal, 1 if x + y < 15 else 3))
        for j, row in enumerate(mark):
            for i, ch in enumerate(row):
                if ch == '#': s.c(5 + i, 5 + j, (metal, 4))
                elif ch == '-': s.c(5 + i, 5 + j, (metal, 1))
        return s.render()
    return draw

SPR['bronze_coin'] = coin('bronze', ['......', '..##..', '.####-', '.####-', '..##--', '...--.'])
SPR['brass_coin'] = coin('brass', ['.####.', '.#--#-', '.#..#-', '.####-', '..##--', '...--.'])
SPR['silver_coin'] = coin('silver', ['..##..', '..##--', '######', '.-##--', '..##-.', '..##-.'])
SPR['gold_coin'] = coin('coingold', ['......', '#.##.#', '######', '######', '######', '------'])

# whip.png is Vlad's own 32x256 animated texture (8 crack frames, see
# whip.png.mcmeta and WhipAssetTest); it is not generated here.

if __name__ == '__main__':
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
    out = os.path.join(root, 'src/main/resources/assets/straja/textures/item')
    items = [(n, f()) for n, f in SPR.items()]
    for n, img in items:
        img.save(os.path.join(out, n + '.png'))
    if '--preview' in sys.argv:
        sheet(items, 'straja-items-sheet.png', cols=7)
        hotbar(items, 'straja-items-hotbar.png', 2)
    print('wrote', len(items), 'textures to', os.path.normpath(out))
