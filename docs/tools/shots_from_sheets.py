"""Projectile sprites from the monster sheets: frame 5 of the bottom row of sheet4 is the projectile alone.
Writes shot_<kind>_<world>_big (256) / _small (128) into OUT (default: /home/claude/shots)."""
import sys, os, re
import numpy as np
from PIL import Image
from scipy import ndimage
sys.path.insert(0, '/home/claude/ar-sniper/docs/tools')
from rig2build import key
sys.path.insert(0, '/home/claude/rigbuild')
import importlib.util
spec = importlib.util.spec_from_file_location('ba', '/home/claude/ar-sniper/docs/tools/rig2_build_all.py')
src = open('/home/claude/ar-sniper/docs/tools/rig2_build_all.py').read().split('def keyof')[0]
ns = {}; exec(src, ns)
M, SRC, srcworld = ns['M'], ns['SRC'], ns['srcworld']
KIND_ROW = {'rock': 0, 'orb': 1, 'spike': 2, 'bomb': 3, 'gas': 4}
OUT = sys.argv[1] if len(sys.argv) > 1 else '/home/claude/shots'
worlds = sys.argv[2:] or list(M)

def keyof(a):
    c = np.concatenate([a[:8, :8].reshape(-1, 3), a[:8, -8:].reshape(-1, 3), a[-8:, :8].reshape(-1, 3)]).mean(0)
    return 'green' if c[1] > c[2] else 'blue'

for w in worlds:
    for kind, row in KIND_ROW.items():
        cands = [(n, o) for n, o in M[w] if re.search(rf'_{w}_{row}_\d$', o)]
        cands.sort(key=lambda t: (t[1].startswith('rig2f'), t[1]))
        if not cands:
            print(w, kind, 'no monster'); continue
        name, o = cands[0]
        im = Image.open(f'{SRC}/{srcworld[w]}/{name}/sheet4.webp').convert('RGB')
        a = np.asarray(im).astype(np.float32) / 255
        H, W = a.shape[:2]
        cell = a[H // 2:, int(W * 4 / 6):int(W * 5 / 6)]
        rgba = key(cell, keyof((a * 255).astype(int)))
        A = rgba[..., 3] > 0.05
        lab, n = ndimage.label(A, structure=np.ones((3, 3)))
        if n == 0:
            print(w, kind, name, 'EMPTY'); continue
        sizes = ndimage.sum(A, lab, range(1, n + 1))
        big = sizes.max()
        keep = np.zeros(n + 1, bool)
        keep[1:] = sizes >= big * 0.04
        m = keep[lab]
        ys, xs = np.where(m)
        y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
        ch, cw = A.shape
        edge = (y0 == 0) or (x0 == 0) or (y1 == ch) or (x1 == cw)
        crop = rgba[y0:y1, x0:x1].copy(); crop[..., 3] *= m[y0:y1, x0:x1]
        s = int(max(x1 - x0, y1 - y0) * 1.06)
        sq = np.zeros((s, s, 4), np.float32)
        oy, ox = (s - (y1 - y0)) // 2, (s - (x1 - x0)) // 2
        sq[oy:oy + y1 - y0, ox:ox + x1 - x0] = crop
        pil = Image.fromarray((np.clip(sq, 0, 1) * 255).astype('uint8'), 'RGBA').convert('RGBa')
        for tag, size in (('big', 256), ('small', 128)):
            pil.resize((size, size), Image.LANCZOS).convert('RGBA').save(f'{OUT}/shot_{kind}_{w}_{tag}.webp', 'WEBP', quality=90, method=6)
        print(w, kind, name, f'{x1-x0}x{y1-y0}', 'parts', int(keep.sum()), 'EDGE!' if edge else '')
