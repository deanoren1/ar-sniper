"""מצבי בלונים לפי צבע: מוחק את ה"בלונים" (פרחים/בלונים צבעוניים) מעל הגוף לפי גוון.
b2 = בלי הגוון הראשון, b1 = בלי שני הראשונים, b0 = בלי כל השלושה (וגם הגבעולים שמעל הגוף).
שימוש: flower_states.py sheet.webp out_base hueA hueB hueC   (גוונים: red, yellow, purple, orange, blue, pink)"""
import sys, numpy as np
from PIL import Image
from scipy import ndimage as ndi
ROWS_DEATH = None
HUES = {'red': [(345, 360), (0, 18)], 'orange': [(18, 40)], 'yellow': [(40, 70)], 'purple': [(265, 330)], 'pink': [(300, 345)], 'blue': [(190, 250)], 'redorange': [(345, 360), (0, 40)], 'gold': [(15, 72)]}

def hue_mask(rgb, name):
    f = rgb.astype(float) / 255
    mx = f.max(-1); mn = f.min(-1); d = mx - mn + 1e-6
    r, g, b = f[..., 0], f[..., 1], f[..., 2]
    h = np.where(mx == r, (g - b) / d % 6, np.where(mx == g, (b - r) / d + 2, (r - g) / d + 4)) * 60
    sat = d / np.maximum(mx, 1e-6)
    m = np.zeros(h.shape, bool)
    for lo, hi in HUES[name]: m |= (h >= lo) & (h < hi)
    return m & (sat > 0.35) & (mx > 0.25)

def main():
    src, out, *names = sys.argv[1:]
    im = np.asarray(Image.open(src).convert('RGBA')).copy()
    H, W = im.shape[:2]; rows = 9 if abs(H / W - 9 / 6 * 1.0) < 0.3 or H % 9 == 0 else H // (W // 6)
    cw = W // 6; ch = H // rows
    for k in range(1, len(names) + 1):
        res = im.copy()
        for rr in range(rows):
            for cc in range(6):
                cell = res[rr * ch:(rr + 1) * ch, cc * cw:(cc + 1) * cw]
                a = cell[..., 3] > 40
                if a.sum() < 50: continue
                ys = np.where(a.any(1))[0]; top, bot = ys[0], ys[-1]
                upper = np.zeros_like(a); upper[:top + int((bot - top) * 0.62)] = True
                lim = top + (bot - top) * 0.42
                keep = np.zeros_like(a)
                for n in names[:k]:
                    hm = hue_mask(cell[..., :3], n) & a
                    lab0, n0 = ndi.label(ndi.binary_dilation(hm, iterations=2))
                    for i in range(1, n0 + 1):
                        yy = np.where(lab0 == i)[0]
                        if yy.mean() < lim and yy.size > 30: keep |= (lab0 == i) & hm
                kill = keep
                kill = ndi.binary_dilation(kill, iterations=3) & a & upper
                # הגוף (בלי שום כתם צבע של פרחים), עם החורים שלו (עין, פה): לא נוגעים בו
                allk = np.zeros_like(a)
                for n in names: allk |= hue_mask(cell[..., :3], n)
                base = ndi.binary_opening(a & ~allk, structure=np.ones((9, 9)))
                lb, nb = ndi.label(base)
                if nb:
                    sz = ndi.sum(base, lb, range(1, nb + 1)); body = lb == (np.argmax(sz) + 1)
                    yb = np.where(body.any(1))[0]
                    body = ndi.binary_fill_holes(body)
                    # מתחת לחלק העליון של הגוף: מוגן
                    prot = body
                    kill &= ~ndi.binary_dilation(prot, iterations=2)
                # קטעים קטנים שנשארו מבודדים אחרי המחיקה (עלי כותרת) נמחקים גם הם
                cell[kill, 3] = 0
                rest = cell[..., 3] > 40
                lab, n = ndi.label(rest)
                if n > 1:
                    sizes = ndi.sum(rest, lab, range(1, n + 1)); big = np.argmax(sizes) + 1
                    for i in range(1, n + 1):
                        if i != big and sizes[i - 1] < sizes.max() * 0.15: cell[lab == i, 3] = 0
        suffix = {len(names): 'b0', len(names) - 1: 'b1', len(names) - 2: 'b2'}[k]
        Image.fromarray(res).save(f'{out}_{suffix}.webp', 'WEBP', quality=90, method=4)
main()
