"""Pack the main rifle's sprite frames (assets/weapon_v10) into green-screen grid sheets for ChatGPT reskinning,
and unpack the edited sheets back into frames that keep the original silhouette (original alpha, same size).
usage: skin_sheets.py pack <outdir> <cols> <rows>
       skin_sheets.py unpack <sheet_dir> <outdir> <cols> <rows>   (sheet files named like the packed ones)"""
import sys, os, json
import numpy as np
import cv2
from PIL import Image

SRC = os.path.join(os.path.dirname(__file__), '../../app/src/main/assets/weapon_v10')
W, H = 1536, 1024
GREEN = (0, 200, 0)

def frames():
    cells = [f"c{c:02d}_r{r}" for r in range(9) for c in range(21)]
    # contiguous blocks: walk rows in pairs so neighbours in a sheet are neighbouring angles
    return cells, [f"reload_{i:02d}" for i in range(13)]

def blocks(names, n):
    return [names[i:i + n] for i in range(0, len(names), n)]

def ordered_cells(cols, rows):
    # tile the 21x9 matrix into cols x rows blocks
    out = []
    for r0 in range(0, 9, rows):
        for c0 in range(0, 21, cols):
            out.append([f"c{c:02d}_r{r}" for r in range(r0, min(9, r0 + rows)) for c in range(c0, min(21, c0 + cols))])
    return out

def pack(outdir, cols, rows):
    os.makedirs(outdir, exist_ok=True)
    cw, ch = W // cols, H // rows
    n = cols * rows
    full, rest = [], []
    for r0 in range(0, 9, rows):
        for c0 in range(0, 21, cols):
            g = [f"c{c:02d}_r{r}" for r in range(r0, min(9, r0 + rows)) for c in range(c0, min(21, c0 + cols))]
            (full if len(g) == n else rest).append(g)
    left = [x for g in rest for x in g] + frames()[1]
    groups = full + blocks(left, n)
    meta = []
    for gi, g in enumerate(groups):
        sheet = Image.new('RGB', (W, H), GREEN)
        ims = [Image.open(f"{SRC}/{name}.webp").convert('RGBA') for name in g]
        bb = [min(i.getbbox()[0] for i in ims), min(i.getbbox()[1] for i in ims), max(i.getbbox()[2] for i in ims), max(i.getbbox()[3] for i in ims)]
        for i, name in enumerate(g):
            im = ims[i].crop(bb)
            s = min((cw - 10) / im.width, (ch - 10) / im.height)
            sm = im.resize((round(im.width * s), round(im.height * s)), Image.LANCZOS)
            x = (i % cols) * cw + (cw - sm.width) // 2
            y = (i // cols) * ch + (ch - sm.height) // 2
            sheet.paste(sm, (x, y), sm)
            meta.append(dict(sheet=gi, name=name, x=x, y=y, w=sm.width, h=sm.height, bb=bb))
        sheet.save(f"{outdir}/sheet_{gi:02d}.png")
    json.dump(meta, open(f"{outdir}/meta.json", 'w'))
    print(len(groups), 'sheets')

def _mask(a):
    """non-background pixels (anything but the green screen)"""
    a = a.astype(int)
    return ~((a[..., 1] > 110) & (a[..., 1] - np.maximum(a[..., 0], a[..., 2]) > 70))

MARGIN = 70


def best_fit(S, m):
    """the edit drifts, rescales and slightly shears each cell: fit an affine warp (ECC on the silhouettes).
    returns (warped cell rgb at the packed size, IoU with the original silhouette)"""
    w, h = m['w'], m['h']
    src = Image.open(f"{SRC}/{m['name']}.webp").convert('RGBA').crop(m['bb']).resize((w, h))
    B = (np.asarray(src)[..., 3] > 128).astype(np.float32)
    x0, y0 = m['x'] - MARGIN, m['y'] - MARGIN
    cx0, cy0 = max(0, x0), max(0, y0)
    reg = np.zeros((h + 2 * MARGIN, w + 2 * MARGIN, 3), np.uint8)
    reg[:] = (0, 200, 0)
    part = S[cy0:y0 + h + 2 * MARGIN, cx0:x0 + w + 2 * MARGIN]
    reg[cy0 - y0:cy0 - y0 + part.shape[0], cx0 - x0:cx0 - x0 + part.shape[1]] = part
    A = _mask(reg).astype(np.float32)
    T = np.zeros_like(A)
    T[MARGIN:MARGIN + h, MARGIN:MARGIN + w] = B
    best = None
    for init in ((0, 0), (-25, 0), (25, 0), (0, -25), (0, 25)):
        warp = np.eye(2, 3, dtype=np.float32)
        warp[0, 2], warp[1, 2] = init
        try:
            _, warp = cv2.findTransformECC(cv2.GaussianBlur(T, (0, 0), 4), cv2.GaussianBlur(A, (0, 0), 4), warp, cv2.MOTION_AFFINE,
                                           (cv2.TERM_CRITERIA_EPS | cv2.TERM_CRITERIA_COUNT, 150, 1e-5), None, 5)
        except cv2.error:
            continue
        Aw = cv2.warpAffine(A, warp, (A.shape[1], A.shape[0]), flags=cv2.INTER_LINEAR + cv2.WARP_INVERSE_MAP) > 0.5
        Tb = T > 0.5
        iou = (Aw & Tb).sum() / max(1, (Aw | Tb).sum())
        if best is None or iou > best[1]:
            best = (warp, iou)
        if iou > 0.93:
            break
    if best is None:
        return reg[MARGIN:MARGIN + h, MARGIN:MARGIN + w], 0.0
    rgb = cv2.warpAffine(reg, best[0], (reg.shape[1], reg.shape[0]), flags=cv2.INTER_LANCZOS4 + cv2.WARP_INVERSE_MAP,
                         borderMode=cv2.BORDER_CONSTANT, borderValue=(0, 200, 0))
    return rgb[MARGIN:MARGIN + h, MARGIN:MARGIN + w], best[1]

def _hsv(rgb):
    r, g, b = [rgb[..., i] / 255 for i in range(3)]
    mx, mn = np.maximum(np.maximum(r, g), b), np.minimum(np.minimum(r, g), b)
    d = mx - mn + 1e-6
    h = np.where(mx == r, ((g - b) / d) % 6, np.where(mx == g, (b - r) / d + 2, (r - g) / d + 4)) * 60
    return h, d / (mx + 1e-6), mx

TARGET = {}
GREEN_SKIN = os.environ.get('GREEN_SKIN') == '1'

def fix_orange(rgb, o):
    """Orange the edit forgot (glove pads, trims): where the original was saturated orange and the result still is,
    repaint with the skin colour the edit used elsewhere on the original orange parts, keeping the shading."""
    ho, so, vo = _hsv(o[..., :3])
    was = (o[..., 3] > 128) & (ho > 10) & (ho < 45) & (so > 0.55) & (vo > 0.3)
    hr, sr, vr = _hsv(rgb)
    still = was & (hr > 10) & (hr < 45) & (sr > 0.45)
    done = was & ~still
    if 'c' not in TARGET and done.sum() > 500:
        TARGET['c'] = np.median(rgb[done], axis=0)
    if still.any() and 'c' in TARGET:
        c = TARGET['c']
        lum = (rgb[still].mean(axis=1, keepdims=True) / max(1.0, c.mean()))
        rgb[still] = np.clip(c[None, :] * lum, 0, 255)
    return rgb

GOOD = 0.8  # silhouette match (IoU) below this: the edit changed the shape, use the colour map instead


def _cut(cell, m, orig):
    bb = m['bb']
    piece = cv2.resize(cell, (bb[2] - bb[0], bb[3] - bb[1]), interpolation=cv2.INTER_LANCZOS4)
    big = np.zeros((max(bb[3], orig.height), max(bb[2], orig.width), 3), np.uint8)
    big[:orig.height, :orig.width] = np.asarray(orig.convert('RGB'))
    big[bb[1]:bb[3], bb[0]:bb[2]] = piece
    return np.ascontiguousarray(big[:orig.height, :orig.width])


def _clean(full, inside):
    """green screen and green spill near the silhouette are painted over from the skin around them"""
    f = full.astype(int)
    gdom = f[..., 1] - np.maximum(f[..., 0], f[..., 2])
    spill = gdom > (70 if GREEN_SKIN else 18)
    band = cv2.dilate(inside.astype(np.uint8), np.ones((25, 25), np.uint8)).astype(bool)
    hole = ((~_mask(full)) | spill) & band
    hole = cv2.dilate(hole.astype(np.uint8), np.ones((3, 3), np.uint8)).astype(bool) & band
    if hole.any():
        full = cv2.inpaint(full, hole.astype(np.uint8) * 255, 7, cv2.INPAINT_TELEA)
    return full


def unpack(sheetdir, outdir, metafile):
    from scipy.spatial import cKDTree
    os.makedirs(outdir, exist_ok=True)
    meta = json.load(open(metafile))
    sheets, fits = {}, []
    for m in meta:
        p = f"{sheetdir}/sheet_{m['sheet']:02d}.png"
        if not os.path.exists(p):
            continue
        if p not in sheets:
            sh = Image.open(p).convert('RGB')
            if sh.size != (W, H):
                sh = sh.resize((W, H), Image.LANCZOS)
            sheets[p] = np.asarray(sh)
        fits.append((m, p) + best_fit(sheets[p], m))
    # colour map learned from the well-matched frames: original colour -> skin colour (16 levels per channel)
    acc = np.zeros((16, 16, 16, 3)); cnt = np.zeros((16, 16, 16))
    for m, p, fit, iou in fits:
        if iou < 0.88:
            continue
        orig = Image.open(f"{SRC}/{m['name']}.webp").convert('RGBA')
        full = _cut(fit, m, orig)
        o = np.asarray(orig)
        ok = (o[..., 3] > 200) & _mask(full)
        q = (o[..., :3][ok] // 16).astype(int)
        np.add.at(acc, (q[:, 0], q[:, 1], q[:, 2]), full[ok].astype(float))
        np.add.at(cnt, (q[:, 0], q[:, 1], q[:, 2]), 1)
    have = np.argwhere(cnt > 3)
    lut = np.zeros((16, 16, 16, 3), np.float32)
    lut[tuple(have.T)] = acc[tuple(have.T)] / cnt[tuple(have.T)][:, None]
    tree = cKDTree(have)
    allc = np.indices((16, 16, 16)).reshape(3, -1).T
    _, nn = tree.query(allc)
    lut = lut[tuple(have[nn].T)].reshape(16, 16, 16, 3)
    bad = []
    for m, p, fit, iou in fits:
        orig = Image.open(f"{SRC}/{m['name']}.webp").convert('RGBA')
        o = np.asarray(orig).astype(np.float32)
        inside = o[..., 3] > 0
        if iou >= GOOD:
            full = _clean(_cut(fit, m, orig), inside)
        else:
            q = (o[..., :3] // 16).astype(int)
            mapped = lut[q[..., 0], q[..., 1], q[..., 2]]
            # keep the original shading: scale the mapped colour by the pixel's brightness inside its bin
            full = np.clip(mapped * ((o[..., :3].mean(-1, keepdims=True) + 8) / (q.mean(-1, keepdims=True) * 16 + 16)), 0, 255).astype(np.uint8)
            bad.append(m['name'])
        rgb = fix_orange(full.astype(np.float32), o)
        Image.fromarray(np.dstack([rgb, o[..., 3]]).clip(0, 255).astype(np.uint8), 'RGBA').save(f"{outdir}/{m['name']}.webp", 'WEBP', quality=86, alpha_quality=90)
    print(len(fits), 'frames;', len(bad), 'from the colour map:', bad[:12])

if __name__ == '__main__':
    if sys.argv[1] == 'pack':
        pack(sys.argv[2], int(sys.argv[3]), int(sys.argv[4]))
    else:
        unpack(sys.argv[2], sys.argv[3], sys.argv[4])
