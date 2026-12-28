"""Leftover green screen in the drawings: visible pixels of the pure key colour on the outline of a sprite. usage (repo root): python3 docs/tools/green_check.py"""
import glob, numpy as np, cv2, os
R = []
for f in glob.glob('app/src/main/assets/**/*.webp', recursive=True) + glob.glob('app/src/main/assets/**/*.png', recursive=True) + glob.glob('app/src/main/res/drawable*/*.webp') + glob.glob('app/src/main/res/drawable*/*.png'):
    im = cv2.imread(f, cv2.IMREAD_UNCHANGED)
    if im is None or im.ndim < 3 or im.shape[2] < 4: continue
    b, g, r, a = (im[..., i].astype(int) for i in range(4)); vis = a > 90
    key = vis & (g > 150) & (g - np.maximum(r, b) > 110)
    rim = vis & (cv2.erode((a > 40).astype(np.uint8), np.ones((7, 7), np.uint8)) == 0)
    n = int((key & rim).sum()); share = n / max(1, int(rim.sum())); inside = (key & ~rim).sum() / max(1, int((vis & ~rim).sum()))
    # a green monster is green inside too: only a rim much greener than the inside is a leftover
    if n > 60 and share > .004 and share > 3 * inside: R.append((share, n, round(float(inside), 4), f))
for s, n, i, f in sorted(R, reverse=True)[:40]: print(f'{s:.3f} rim pixels={n} inside={i} {f}')
print(len(R), 'files')
