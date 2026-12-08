"""Builds boss_anim_<world>.webp (6x5 cells: idle 6, prepare 5, fire 2, hit 4, death 6; 6x6 with a walk row) from the ChatGPT
boss sheets in docs/sprites_src/chatgpt/bosses/<boss>/<boss>_{idle,prepare,attack1,attack2,hit,death}.webp
(3x2 frames each on a flat key colour). Cells are 480x480 (sharper than the old 400x300 sheets).
usage: boss_anim_build.py <boss> <world> [green|blue]
"""
import os, sys
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(__file__))
from rig2build import key

boss, world = sys.argv[1], sys.argv[2]
kind = sys.argv[3] if len(sys.argv) > 3 else 'green'
D = f'{os.path.dirname(__file__)}/../sprites_src/chatgpt/bosses/{boss}/{boss}_'
OUT = f'{os.path.dirname(__file__)}/../../app/src/main/res/drawable-nodpi/boss_anim_{world}.webp'

def cells(k):
    im = np.asarray(Image.open(D + k + '.webp').convert('RGB')).astype(np.float32) / 255
    h, w = im.shape[:2]
    # each sheet keyed by its own background (the walk sheets are green even where the others are blue)
    c = im[4, 4]
    kind_here = 'blue' if c[2] > c[1] else 'green'

    out = []
    for r in range(2):
        for c in range(3):
            a = key(im[r * h // 2:(r + 1) * h // 2, c * w // 3:(c + 1) * w // 3], kind_here)
            out.append(Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8), 'RGBA'))
    return out

idle, prep, a1, a2, hit, death = [cells(k) for k in ['idle', 'prepare', 'attack1', 'attack2', 'hit', 'death']]
# prepare: skip the 2nd (near-idle) frame; fire: the release frames of attack2; hit: the 4 reactions
rows = [idle, [prep[i] for i in (0, 2, 3, 4, 5)], [a2[3], a2[4]], [hit[i] for i in (1, 2, 3, 4)], death]
# optional 6th row: walk cycle to the right (6 frames), from <boss>_walk.webp. Feet kept on one ground line.
if os.path.exists(D + 'walk.webp'):
    rows.append(cells('walk'))
C = 480
sheet = Image.new('RGBA', (C * 6, C * len(rows)), (0, 0, 0, 0))
for r, row in enumerate(rows):
    for c, cell in enumerate(row):
        sheet.paste(cell.resize((C, C), Image.LANCZOS), (c * C, r * C))
sheet.save(OUT, 'WEBP', quality=88)
print(OUT, os.path.getsize(OUT) // 1024, 'KB')
