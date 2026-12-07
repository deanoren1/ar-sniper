"""מצבי בלונים לכל מפלצת בלונים (גרסה כללית, לפי מיקום ולא לפי צבע):
בכל תא מוצאים את "הצוואר" (השורה הצרה ביותר בין אשכול הבלונים לגוף), מחלקים את האשכול לבלונים בודדים
ב-watershed על מפת המרחקים, ומוחקים: b2 = הבלון השמאלי, b1 = גם הימני (נשאר האמצעי), b0 = הכל כולל החוטים.
חוטים שהולכים לבלון שנמחק נמחקים גם הם (מה שמחוץ לרצועה האמצעית באזור החוטים).
פריימי מוות נשארים כמו במקור.
שימוש: balloon_split.py <sheet.webp> <out_base>"""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage as ndi
from skimage.segmentation import watershed
from skimage.feature import peak_local_max

ROWS, COLS = 9, 6
DEATH = {(5, c) for c in range(6)} | {(6, 3), (6, 4), (6, 5)}


def split_cell(cell):
    a = cell[..., 3] > 40
    if a.sum() < 200:
        return None
    ys = np.where(a.any(1))[0]
    top, bot = ys[0], ys[-1]
    h = bot - top
    widths = a.sum(1)
    lo, hi = top + int(h * 0.28), top + int(h * 0.62)
    seg = widths[lo:hi]
    if len(seg) == 0:
        return None
    neck = lo + int(np.argmin(seg))
    cluster = a.copy()
    cluster[neck:] = False
    # האשכול עצמו (בלי החוטים): opening מסיר חוטים דקים
    thick = ndi.binary_opening(cluster, iterations=4)
    lab, n = ndi.label(thick)
    if n == 0:
        return None
    sizes = ndi.sum(thick, lab, range(1, n + 1))
    big = np.isin(lab, [i + 1 for i, s in enumerate(sizes) if s > sizes.max() * 0.08])
    dist = ndi.distance_transform_edt(big)
    peaks = peak_local_max(dist, min_distance=max(6, int(h * 0.07)), num_peaks=3, labels=big.astype(int))
    markers = np.zeros(a.shape, int)
    for i, (y, x) in enumerate(peaks):
        markers[y, x] = i + 1
    parts = watershed(-dist, markers, mask=big)
    # סידור משמאל לימין לפי מרכז
    cents = []
    for i in range(1, len(peaks) + 1):
        yy, xx = np.where(parts == i)
        if len(xx):
            cents.append((xx.mean(), i))
    cents.sort()
    return dict(top=top, neck=neck, cluster=cluster, big=big, parts=parts, order=[i for _, i in cents])


def apply(cell, info, keep_ids):
    out = cell.copy()
    a = out[..., 3]
    cl = info['cluster']
    parts = info['parts']
    keep = np.isin(parts, keep_ids) & (parts > 0)
    keep = ndi.binary_dilation(keep, iterations=3) & cl
    if keep_ids:
        # החוט של הבלון שנשאר: רצועה צרה מתחת לבלון עד הצוואר
        yy, xx = np.where(np.isin(parts, keep_ids))
        cx = xx.mean()
        band = np.zeros_like(cl)
        x0 = int(cx - 0.06 * cl.shape[1]); x1 = int(cx + 0.06 * cl.shape[1])
        band[int(yy.max()) - 2:info['neck'] + 1, max(0, x0):x1] = True
        keep |= band & cl
    remove = cl & ~keep
    a[remove] = 0
    out[..., 3] = a
    return out


def main():
    src, outb = sys.argv[1], sys.argv[2]
    im = np.asarray(Image.open(src).convert('RGBA')).copy()
    H, W = im.shape[:2]
    cw, ch = W // COLS, H // ROWS
    outs = {k: im.copy() for k in ('b2', 'b1', 'b0')}
    for r in range(ROWS):
        for c in range(COLS):
            if (r, c) in DEATH:
                continue
            cell = im[r * ch:(r + 1) * ch, c * cw:(c + 1) * cw]
            info = split_cell(cell)
            if info is None:
                continue
            o = info['order']
            mid = o[len(o) // 2] if o else None
            for k, keep_ids in (('b2', [i for i in o if i != o[0]] if len(o) >= 2 else o),
                                ('b1', [mid] if mid else []),
                                ('b0', [])):
                outs[k][r * ch:(r + 1) * ch, c * cw:(c + 1) * cw] = apply(cell, info, keep_ids)
    for k, arr in outs.items():
        Image.fromarray(arr).save(f'{outb}_{k}.webp', 'WEBP', quality=90)


if __name__ == '__main__':
    main()
