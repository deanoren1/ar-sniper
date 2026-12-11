"""Crystal Hunt sprite strips from the ChatGPT sheets: green screen, rows of frames, each frame with a
small dark number badge under it (1..N) and a dark title pill per row.
The badges give the grid: their x centres are the frame centres, and each row's frames sit between the
previous row's badges and this row's badges. Green is keyed out, dark badges/pills are dropped.
usage: hunt_strip.py <sheet.png> <out.webp> <rows, e.g. 0 or 0+1> [cell height px, default 220]
Every frame is placed in an equal cell, bottom-aligned (the spawn rings stay on the same floor line)."""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage

src, out, rows_arg = sys.argv[1], sys.argv[2], sys.argv[3]
CELL_H = int(sys.argv[4]) if len(sys.argv) > 4 else 220

a = np.asarray(Image.open(src).convert('RGB')).astype(np.float32)
H, W = a.shape[:2]
r, g, b = a[..., 0], a[..., 1], a[..., 2]
gd = g - np.maximum(r, b)
alpha = np.clip(1 - (gd - 25) / 95, 0, 1)
rgb = a.copy()
rgb[..., 1] = np.minimum(g, np.maximum(r, b) + 30)
dark = a.max(2) < 75

# badges: dark blobs, wider than tall, small
lab, n = ndimage.label(dark)
badges = []
for i, sl in enumerate(ndimage.find_objects(lab)):
    h = sl[0].stop - sl[0].start
    w = sl[1].stop - sl[1].start
    area = (lab[sl] == i + 1).sum()
    if 0.012 * H < h < 0.09 * H and 1.0 < w / h < 3.2 and area > 0.5 * w * h and w < 0.08 * W:
        badges.append(((sl[0].start + sl[0].stop) / 2, (sl[1].start + sl[1].stop) / 2, sl[0].start, sl[0].stop))
badges.sort()
# rows of badges
rows = []
for bd in badges:
    if rows and abs(rows[-1][-1][0] - bd[0]) < 0.04 * H:
        rows[-1].append(bd)
    else:
        rows.append([bd])
rows = [sorted(rw, key=lambda x: x[1]) for rw in rows if len(rw) >= 4]
print('badge rows', [len(rw) for rw in rows])

frames = []
for ri in [int(x) for x in rows_arg.split('+')]:
    rw = rows[ri]
    top = 0 if ri == 0 else int(max(x[3] for x in rows[ri - 1])) + 4
    bottom = int(min(x[2] for x in rw)) - 2
    xs = [x[1] for x in rw]
    step = float(np.median(np.diff(xs)))
    for cx in xs:
        x0 = int(max(0, cx - step / 2))
        x1 = int(min(W, cx + step / 2))
        frames.append((top, bottom, x0, x1))

# drop the title pill (dark) and anything dark; trim each frame to its content
rgba = np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8)
rgba[..., 3] = np.where(dark, 0, rgba[..., 3])
# badges and title pills (dark blobs, with their light rims and text): cleared with a margin
for i, sl in enumerate(ndimage.find_objects(lab)):
    h = sl[0].stop - sl[0].start
    w = sl[1].stop - sl[1].start
    area = (lab[sl] == i + 1).sum()
    if h > 0.012 * H and area > 0.45 * w * h and w / max(h, 1) > 1.0 and h < 0.2 * H:
        m = 10
        rgba[max(0, sl[0].start - m):sl[0].stop + m, max(0, sl[1].start - m):sl[1].stop + m, 3] = 0
crops = []
for (y0, y1, x0, x1) in frames:
    c = rgba[y0:y1, x0:x1]
    m = c[..., 3] > 20
    crops.append((c, m))
# common vertical extent (so the floor line stays put) = union over all frames
ys_any = [np.where(m.any(1))[0] for c, m in crops if m.any()]
ytop = min(v.min() for v in ys_any)
ybot = max(v.max() for v in ys_any)
xs_any = [np.where(m.any(0))[0] for c, m in crops if m.any()]
half = max(max(abs(v.min() - c.shape[1] / 2), abs(v.max() - c.shape[1] / 2)) for v, (c, m) in zip(xs_any, [cm for cm in crops if cm[1].any()]))
ch = ybot - ytop + 1
cw = int(2 * half) + 2
s = CELL_H / ch
cell_w = max(1, int(round(cw * s)))
strip = Image.new('RGBA', (cell_w * len(crops), CELL_H), (0, 0, 0, 0))
for i, (c, m) in enumerate(crops):
    mid = c.shape[1] / 2
    xa = int(max(0, mid - cw / 2))
    piece = Image.fromarray(c[ytop:ybot + 1, xa:xa + cw], 'RGBA')
    piece = piece.resize((cell_w, CELL_H), Image.LANCZOS)
    strip.alpha_composite(piece, (i * cell_w, 0))
strip.save(out, 'WEBP', quality=90, alpha_quality=100)
print(out, len(crops), 'frames', strip.size)
