"""Cut every separate element out of a ChatGPT asset sheet on chroma green: key the green (with spill
cleanup), label the connected pieces, save each piece trimmed as <outdir>/<prefix>_NN.png, and write a
numbered map (<outdir>/<prefix>_map.jpg) so the pieces can be picked by number.
usage: green_parts.py <sheet.png> <outdir> <prefix> [min area px, default 1500] [join px, default 6]"""
import sys, os
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

src, outdir, prefix = sys.argv[1], sys.argv[2], sys.argv[3]
MIN = int(sys.argv[4]) if len(sys.argv) > 4 else 1500
JOIN = int(sys.argv[5]) if len(sys.argv) > 5 else 6
a = np.asarray(Image.open(src).convert('RGB')).astype(np.float32)
r, g, b = a[..., 0], a[..., 1], a[..., 2]
gd = g - np.maximum(r, b)
alpha = np.clip(1 - (gd - 30) / 80, 0, 1)
rgb = a.copy()
rgb[..., 1] = np.minimum(g, np.maximum(r, b) + 35)
solid = alpha > 0.5
lab, n = ndimage.label(ndimage.binary_dilation(solid, iterations=JOIN))
os.makedirs(outdir, exist_ok=True)
rgba = np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8)
mp = Image.fromarray(a.astype(np.uint8)).convert('RGB')
d = ImageDraw.Draw(mp)
k = 0
for i, sl in enumerate(ndimage.find_objects(lab)):
    m = (lab[sl] == i + 1) & solid[sl]
    if m.sum() < MIN:
        continue
    piece = rgba[sl].copy()
    piece[..., 3] = np.where(lab[sl] == i + 1, piece[..., 3], 0)
    Image.fromarray(piece, 'RGBA').save(f'{outdir}/{prefix}_{k:02d}.png')
    y0, x0 = sl[0].start, sl[1].start
    d.rectangle([x0, y0, sl[1].stop, sl[0].stop], outline=(255, 0, 0), width=3)
    d.rectangle([x0, y0, x0 + 34, y0 + 22], fill=(255, 255, 0))
    d.text((x0 + 3, y0 + 2), str(k), fill=(0, 0, 0))
    k += 1
mp.save(f'{outdir}/{prefix}_map.jpg', quality=80)
print(prefix, k, 'parts')
