"""Boss projectiles from the ChatGPT images (green screen, LEFT = small/far, RIGHT = big/close):
key the green out, split the halves, crop each projectile tightly with a small margin and save
app/src/main/res/drawable-nodpi/shot_boss_<world>_small.webp / _big.webp.
usage: boss_shot_build.py <image.png> <world> [out_prefix, default shot_boss_<world>]"""
import os, sys
import numpy as np
from PIL import Image
from scipy import ndimage
sys.path.insert(0, os.path.dirname(__file__))

src, world = sys.argv[1], sys.argv[2]
prefix = sys.argv[3] if len(sys.argv) > 3 else f'shot_boss_{world}'
OUT = os.path.join(os.path.dirname(__file__), '../../app/src/main/res/drawable-nodpi')
# רק הירוק של הרקע (מחובר לשוליים) וחורים ירוקים "טהורים" יוצאים; עלים ירוקים בקליע (היער) נשארים
im = np.asarray(Image.open(src).convert('RGB')).astype(np.float32)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
gd = g - np.maximum(r, b)
green = gd > 70
lab0, n0 = ndimage.label(green)
border = set(np.unique(np.concatenate([lab0[0], lab0[-1], lab0[:, 0], lab0[:, -1]]))) - {0}
med = ndimage.median(gd, lab0, range(1, n0 + 1)) if n0 else []
pure = [i + 1 for i, m in enumerate(med) if m > 190]
remove = np.isin(lab0, list(border) + pure)
near = ndimage.binary_dilation(remove, iterations=3) & ~remove
alpha = np.ones(green.shape, np.float32)
alpha[remove] = 0
soft = np.clip(1 - (gd - 10) / 90, 0, 1)
alpha[near] = np.minimum(alpha[near], soft[near])
g2 = np.where(near | remove, np.minimum(g, np.maximum(r, b)), g)
rgba = np.dstack([r, g2, b, alpha * 255]).astype(np.uint8)
h, w = rgba.shape[:2]
for name, (x0, x1), size in (('small', (0, w // 2), 192), ('big', (w // 2, w), 384)):
    part = rgba[:, x0:x1].copy()
    solid = part[..., 3] > 60
    lab, n = ndimage.label(ndimage.binary_dilation(solid, iterations=6))
    if n == 0:
        raise SystemExit(f'nothing in {name}')
    sizes = ndimage.sum(solid, lab, range(1, n + 1))
    keep = lab == (int(np.argmax(sizes)) + 1)
    part[..., 3] = np.where(ndimage.binary_dilation(keep, iterations=4), part[..., 3], 0)
    ys, xs = np.where(part[..., 3] > 10)
    cy, cx = (ys.min() + ys.max()) / 2, (xs.min() + xs.max()) / 2
    half = max(ys.max() - ys.min(), xs.max() - xs.min()) / 2 * 1.08 + 4
    box = (int(cx - half), int(cy - half), int(cx + half), int(cy + half))
    img = Image.fromarray(part, 'RGBA').crop(box).resize((size, size), Image.LANCZOS)
    out = f'{OUT}/{prefix}_{name}.webp'
    img.save(out, 'WEBP', quality=92)
    print(out, img.size)
