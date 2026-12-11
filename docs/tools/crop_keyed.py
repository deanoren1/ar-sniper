"""Cut named pieces out of a chroma-green sheet by boxes, key the green, keep the biggest piece in the box
(drops bits of neighbours), trim, and save as webp.
usage: crop_keyed.py <sheet.png> <outdir> name:x0,y0,x1,y1[:all] ...   (:all keeps every piece in the box)"""
import sys, os
import numpy as np
from PIL import Image
from scipy import ndimage

src, outdir = sys.argv[1], sys.argv[2]
a = np.asarray(Image.open(src).convert('RGB')).astype(np.float32)
for spec in sys.argv[3:]:
    parts = spec.split(':')
    name, box = parts[0], [int(v) for v in parts[1].split(',')]
    keep_all = len(parts) > 2 and parts[2] == 'all'
    x0, y0, x1, y1 = box
    c = a[y0:y1, x0:x1].copy()
    r, g, b = c[..., 0], c[..., 1], c[..., 2]
    gd = g - np.maximum(r, b)
    al = np.clip(1 - (gd - 30) / 80, 0, 1)
    c[..., 1] = np.minimum(g, np.maximum(r, b) + 35)
    if not keep_all:
        m = al > 0.5
        lab, n = ndimage.label(ndimage.binary_dilation(m, iterations=2))
        if n > 1:
            sz = ndimage.sum(m, lab, range(1, n + 1))
            k = int(np.argmax(sz)) + 1
            al = np.where(lab == k, al, 0)
    ys, xs = np.where(al > 0.03)
    if len(ys) == 0:
        print('EMPTY', name); continue
    c = c[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    al = al[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    im = Image.fromarray(np.dstack([c, al * 255]).clip(0, 255).astype(np.uint8), 'RGBA')
    im.save(os.path.join(outdir, name + '.webp'), 'WEBP', quality=90, alpha_quality=100)
    print(name, im.size)
