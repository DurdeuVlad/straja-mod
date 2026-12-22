#!/usr/bin/env python3
"""Draws the 64x64 player skins of the Straja officials, one per role.

Run from the repository root: python3 tools/gen_npc_skins.py [preview.png]
"""
import random
import sys
from pathlib import Path

from PIL import Image

OUT = Path("src/main/resources/assets/straja/textures/entity/npc")

# Texture origin and size (width, height, depth) of each body part in the player skin layout.
PARTS = {
    "head": ((0, 0), (8, 8, 8)),
    "hat": ((32, 0), (8, 8, 8)),
    "body": ((16, 16), (8, 12, 4)),
    "coat": ((16, 32), (8, 12, 4)),
    "arm_r": ((40, 16), (4, 12, 4)),
    "arm_l": ((32, 48), (4, 12, 4)),
    "leg_r": ((0, 16), (4, 12, 4)),
    "leg_l": ((16, 48), (4, 12, 4)),
}


def shade(color, factor):
    return tuple(max(0, min(255, round(c * factor))) for c in color)


class Skin:
    def __init__(self, seed):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.rng = random.Random(seed)

    def faces(self, part):
        (u, v), (w, h, d) = PARTS[part]
        return {
            "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
            "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
        }

    def dot(self, part, face, x, y, color, noise=0.0):
        fx, fy, w, h = self.faces(part)[face]
        if 0 <= x < w and 0 <= y < h:
            factor = 1 + self.rng.uniform(-noise, noise)
            self.img.putpixel((fx + x, fy + y), shade(color, factor) + (255,))

    def fill(self, part, face, color, rows=None, cols=None, noise=0.05):
        _, _, w, h = self.faces(part)[face]
        for y in rows if rows is not None else range(h):
            for x in cols if cols is not None else range(w):
                self.dot(part, face, x, y, color, noise)

    def around(self, part, color, rows=None, noise=0.05):
        for face in ("right", "front", "left", "back"):
            self.fill(part, face, color, rows, noise=noise)

    def box(self, part, color, noise=0.05):
        self.around(part, color, noise=noise)
        self.fill(part, "top", shade(color, 1.08), noise=noise)
        self.fill(part, "bottom", shade(color, 0.8), noise=noise)


def draw(seed, *, skin=(214, 168, 132), hair=(74, 50, 34), eyes=(66, 92, 60), coat=(58, 78, 52),
         trim=(196, 160, 72), trousers=(52, 54, 58), boots=(38, 30, 26), shirt=None, long_hair=False,
         bald=False, moustache=False, beard=False, glasses=False, cap=None, brim=None, epaulettes=False,
         apron=None, rolled=False, sash=None, keys=False, whistle=False, open_coat=False):
    s = Skin(seed)
    # head
    s.box("head", skin, 0.03)
    s.fill("head", "bottom", shade(skin, 0.82), noise=0.03)
    if not bald:
        s.fill("head", "top", hair, noise=0.1)
        s.fill("head", "back", hair, range(8 if long_hair else 6), noise=0.1)
        for face, front in (("right", 7), ("left", 0)):
            s.fill("head", face, hair, range(3), noise=0.1)
            behind = range(0, 5) if face == "right" else range(3, 8)
            s.fill("head", face, hair, range(3, 8 if long_hair else 5), behind, noise=0.1)
            s.dot("head", face, front, 3, hair, 0.1)
        s.fill("head", "front", hair, range(2), noise=0.1)
        for x in (0, 7):
            s.dot("head", "front", x, 2, hair, 0.1)
            if long_hair:
                s.fill("head", "front", hair, range(3, 7), [x], noise=0.1)
    else:
        s.around("head", shade(skin, 0.9), [3], 0.02)
        s.fill("head", "front", skin, [3], noise=0.03)
    brow = shade(hair, 0.8)
    for x in (1, 2, 5, 6):
        s.dot("head", "front", x, 3, brow)
    for x, white in ((1, True), (2, False), (5, False), (6, True)):
        s.dot("head", "front", x, 4, (238, 236, 230) if white else eyes)
    s.dot("head", "front", 3, 5, shade(skin, 0.88))
    s.dot("head", "front", 4, 5, shade(skin, 0.82))
    for x in (3, 4):
        s.dot("head", "front", x, 6, (150, 88, 76))
    if moustache:
        for x in (2, 3, 4, 5):
            s.dot("head", "front", x, 5 if x in (3, 4) else 6, hair, 0.1)
        s.dot("head", "front", 3, 5, hair, 0.1)
    if beard:
        s.fill("head", "front", hair, [6, 7], noise=0.1)
        s.dot("head", "front", 3, 6, (140, 84, 72))
        s.dot("head", "front", 4, 6, (140, 84, 72))
        s.fill("head", "front", hair, [5], [0, 1, 6, 7], noise=0.1)
        s.fill("head", "right", hair, range(5, 8), range(4, 8), noise=0.1)
        s.fill("head", "left", hair, range(5, 8), range(0, 4), noise=0.1)
    if glasses:
        frame = (190, 160, 92)
        for x in (0, 3, 4, 7):
            s.dot("hat", "front", x, 4, frame)
        for x in (1, 2, 5, 6):
            s.dot("hat", "front", x, 5, frame)
        s.dot("hat", "right", 7, 4, frame)
        s.dot("hat", "left", 0, 4, frame)
    if cap:
        s.fill("hat", "top", shade(cap, 1.08))
        s.around("hat", cap, range(2))
        s.around("hat", brim or shade(cap, 0.6), [2])
        s.dot("hat", "front", 3, 1, trim)
        s.dot("hat", "front", 4, 1, trim)

    # body
    s.box("body", coat)
    s.fill("body", "top", shade(coat, 1.05))
    if shirt:
        s.fill("body", "front", shirt, range(6), [3, 4], noise=0.02)
        for y in range(3):
            s.dot("body", "front", 2, y, shade(coat, 1.25))
            s.dot("body", "front", 5, y, shade(coat, 1.25))
    else:
        s.around("body", shade(coat, 0.75), [0])
        for y in range(1, 11):
            s.dot("body", "front", 4, y, shade(coat, 0.82))
        for y in (2, 4, 6):
            s.dot("body", "front", 3, y, trim)
    if open_coat:
        for y in range(6, 12):
            s.dot("body", "front", 3, y, shade(trousers, 1.1))
            s.dot("body", "front", 4, y, shade(trousers, 1.0))
    s.around("body", (62, 42, 28), [9])
    s.dot("body", "front", 3, 9, trim)
    s.dot("body", "front", 4, 9, trim)
    if sash:
        for y in range(9):
            s.dot("body", "front", min(7, y), y, sash)
            s.dot("body", "front", min(7, y + 1), y, shade(sash, 0.85))
            s.dot("body", "back", max(0, 7 - y), y, sash)
    if apron:
        s.fill("coat", "front", apron, range(3, 12), range(1, 7))
        s.fill("coat", "front", shade(apron, 0.75), [8], range(2, 6))
        s.fill("coat", "front", shade(apron, 0.7), range(0, 3), [1, 6])
    if keys:
        for x, y in ((6, 10), (6, 11), (7, 10)):
            s.dot("coat", "front", x, y, (208, 190, 120), 0.1)
    if whistle:
        for y in range(1, 4):
            s.dot("coat", "front", 5, y, (180, 40, 36))
        s.dot("coat", "front", 5, 4, (226, 226, 220))

    # arms and legs
    for arm in ("arm_r", "arm_l"):
        s.box(arm, coat)
        s.around(arm, shade(coat, 0.8), [8])
        if rolled:
            s.around(arm, skin, range(6, 12), 0.03)
            s.around(arm, shade(coat, 1.2), [5])
        s.around(arm, skin, range(9, 12), 0.03)
        s.fill(arm, "bottom", shade(skin, 0.9), noise=0.03)
        if epaulettes:
            s.fill(arm, "top", trim, noise=0.08)
            s.around(arm, trim, [0], 0.08)
            s.around(arm, trim, [8], 0.08)
    for leg in ("leg_r", "leg_l"):
        s.box(leg, trousers)
        s.around(leg, boots, range(8, 12))
        s.around(leg, shade(boots, 1.35), [8])
        s.fill(leg, "bottom", shade(boots, 0.7))
    return s.img


CREAM = (232, 226, 208)
GREEN = (62, 84, 56)
SKINS = {
    "default": dict(coat=GREEN),
    "receptionist": dict(hair=(122, 70, 38), long_hair=True, eyes=(70, 104, 130), coat=(126, 52, 48),
                         shirt=CREAM, trousers=(66, 52, 48)),
    "trainer": dict(skin=(196, 146, 108), hair=(48, 36, 30), coat=(96, 98, 58), moustache=True,
                    cap=(80, 84, 48), whistle=True, trousers=(74, 72, 50)),
    "secretary": dict(hair=(38, 32, 36), long_hair=True, eyes=(84, 62, 44), coat=(46, 66, 108),
                      shirt=CREAM, glasses=True, trousers=(40, 46, 66)),
    "armorer": dict(skin=(200, 150, 114), hair=(134, 74, 36), beard=True, coat=(110, 104, 96),
                    apron=(112, 72, 42), rolled=True, trousers=(62, 56, 50)),
    "comandant": dict(hair=(168, 166, 160), moustache=True, eyes=(72, 92, 116), coat=(40, 56, 42),
                      trim=(222, 184, 74), cap=(36, 50, 38), brim=(26, 24, 24), epaulettes=True,
                      sash=(170, 44, 40), trousers=(44, 46, 50), boots=(26, 22, 22)),
    "jailer": dict(skin=(206, 158, 126), bald=True, hair=(64, 52, 44), beard=True, coat=(66, 66, 74),
                   trim=(164, 164, 170), keys=True, trousers=(44, 44, 50), boots=(28, 26, 28)),
    "archivist": dict(hair=(196, 192, 184), eyes=(80, 98, 92), coat=(134, 104, 56), shirt=CREAM,
                      glasses=True, moustache=True, trousers=(84, 70, 54)),
    "patrulier": dict(skin=(208, 160, 124), hair=(58, 42, 30), coat=GREEN, cap=(52, 70, 48),
                      brim=(30, 30, 28), trousers=(48, 58, 46), sash=(94, 66, 40)),
    "inspector": dict(hair=(52, 40, 34), coat=(150, 126, 88), shirt=CREAM, open_coat=True,
                      cap=(92, 74, 52), brim=(66, 50, 36), trousers=(60, 54, 50)),
}


def preview(images, path):
    """Front view of every skin, twelve times enlarged."""
    sheet = Image.new("RGBA", (18 * len(images), 34), (120, 128, 136, 255))
    for i, img in enumerate(images):
        x = 18 * i + 1

        def put(box, at):
            part = img.crop(box)
            sheet.alpha_composite(part, (x + at[0], 1 + at[1]))

        put((8, 8, 16, 16), (4, 0))
        put((40, 8, 48, 16), (4, 0))
        put((20, 20, 28, 32), (4, 8))
        put((20, 36, 28, 48), (4, 8))
        put((44, 20, 48, 32), (0, 8))
        put((36, 52, 40, 64), (12, 8))
        put((4, 20, 8, 32), (4, 20))
        put((20, 52, 24, 64), (8, 20))
    sheet.resize((sheet.width * 9, sheet.height * 9), Image.NEAREST).save(path)


if __name__ == "__main__":
    drawn = []
    for role, look in SKINS.items():
        image = draw(role, **look)
        image.save(OUT / f"{role}.png")
        drawn.append(image)
    if len(sys.argv) > 1:
        preview(drawn, sys.argv[1])
