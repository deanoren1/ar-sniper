"""Snaps the hand-marked polygons of official stages to the real edges of the objects in the picture the player sees.
usage: tighten_marks.py [world:stage ...] [--preview dir]      (no list = every docs/stage-lab/marks_*.json)
Each polygon gives a sure inside and a sure outside; GrabCut decides only in the band between them, on the painted world
(or the photo when there is no painting). A result that runs away from the polygon is dropped and the polygon stays.
Writes s<N>_objects.bin (same format as the in-game OBJ tool), with a smooth distance so edges fall between the 256 cells."""
import sys, os, json, glob, numpy as np, cv2
A = 'app/src/main/assets/journey/'; S = 256; WIDE = 1200
def poly_mask(pts, w, h):
    m = np.zeros((h, w), np.uint8); cv2.fillPoly(m, [np.round(np.array([[x * w * 16, y * h * 16] for x, y in pts])).astype(np.int32)], 255, cv2.LINE_8, 4); return m
def tighten(img, pts):
    h, w = img.shape[:2]; p = poly_mask(pts, w, h); ys, xs = np.where(p)
    if len(xs) < 80: return p, 'small'
    x0, x1, y0, y1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
    size = min(x1 - x0, y1 - y0); band = int(np.clip(size * 0.13, 4, 16)); grow = int(np.clip(size * 0.06, 3, 8))
    pad = grow + 26; X0, X1, Y0, Y1 = max(0, x0 - pad), min(w, x1 + pad), max(0, y0 - pad), min(h, y1 + pad)
    q = p[Y0:Y1, X0:X1]; im = img[Y0:Y1, X0:X1]
    # the picture's own border is not an edge of the object
    b = cv2.copyMakeBorder(q, 40, 40, 40, 40, cv2.BORDER_CONSTANT, value=0)
    if X0 == 0: b[:, :40] = b[:, 40:41]
    if X1 == w: b[:, -40:] = b[:, -41:-40]
    if Y1 == h: b[-40:, :] = b[-41:-40, :]
    if Y0 == 0: b[:40, :] = b[40:41, :]
    k = lambda r: cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * r + 1, 2 * r + 1))
    inner = cv2.erode(b, k(band))[40:-40, 40:-40]; outer = cv2.dilate(b, k(grow))[40:-40, 40:-40]
    if inner.sum() == 0: return p, 'thin'
    g = np.where(inner > 0, cv2.GC_FGD, np.where(outer == 0, cv2.GC_BGD, np.where(q > 0, cv2.GC_PR_FGD, cv2.GC_PR_BGD))).astype(np.uint8)
    try: cv2.grabCut(im, g, None, np.zeros((1, 65)), np.zeros((1, 65)), 4, cv2.GC_INIT_WITH_MASK)
    except cv2.error: return p, 'error'
    r = np.where((g == 1) | (g == 3), 255, 0).astype(np.uint8)
    # one solid piece, no pinholes and no hairs
    r = cv2.morphologyEx(r, cv2.MORPH_CLOSE, k(4)); r = cv2.morphologyEx(r, cv2.MORPH_OPEN, k(2))
    n, lab, st, _ = cv2.connectedComponentsWithStats(r)
    if n < 2: return p, 'empty'
    r = np.where(lab == 1 + np.argmax(st[1:, 4]), 255, 0).astype(np.uint8)
    cs, _ = cv2.findContours(r, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE); cv2.drawContours(r, cs, -1, 255, -1)
    r = np.where(cv2.GaussianBlur(r, (0, 0), 1.6) > 127, 255, 0).astype(np.uint8)
    keep = (r > 0).sum() / max(1, (q > 0).sum()); iou = ((r > 0) & (q > 0)).sum() / ((r > 0) | (q > 0)).sum()
    if keep < 0.72 or iou < 0.7: return p, 'kept %.2f' % iou
    out = np.zeros_like(p); out[Y0:Y1, X0:X1] = r; return out, 'ok'
def encode(m):
    """signed distance in cells -> byte (128 = the edge), so bilinear sampling puts the edge at the right place"""
    h, w = m.shape; f = 4; big = cv2.resize(m, (S * f, S * f), interpolation=cv2.INTER_AREA); b = (big > 127).astype(np.uint8)
    e = cv2.copyMakeBorder(b, f * 4, f * 4, f * 4, f * 4, cv2.BORDER_REPLICATE)
    d = cv2.distanceTransform(e, cv2.DIST_L2, 5) - cv2.distanceTransform(1 - e, cv2.DIST_L2, 5); d = d[f * 4:-f * 4, f * 4:-f * 4]
    d = d.reshape(S, f, S, f).mean((1, 3)) / f
    return np.clip(128 + d * 60, 1, 254).astype(np.uint8).tobytes()
def main():
    a = sys.argv[1:]; prev = None
    if '--preview' in a: i = a.index('--preview'); prev = a[i + 1]; del a[i:i + 2]
    todo = a or [os.path.basename(f)[6:-5].replace('_s', ':') for f in sorted(glob.glob('docs/stage-lab/marks_*.json'))]
    for t in todo:
        w, s = t.split(':'); marks = json.load(open(f'docs/stage-lab/marks_{w}_s{s}.json')); f = f'{A}{w}/s{s}_world.jpg'
        img = cv2.imread(f if os.path.exists(f) else f'{A}{w}/s{s}_photo.jpg'); img = cv2.resize(img, (WIDE, round(WIDE * img.shape[0] / img.shape[1])), interpolation=cv2.INTER_AREA)
        # a list of polygons = a frame (phone booth, shelter): only its posts cover a monster, it is seen through the glass
        frame = lambda ps: (np.maximum.reduce([poly_mask(q, img.shape[1], img.shape[0]) for q in ps]), 'ok')
        res = {n: frame(p) if isinstance(p[0][0], list) else tighten(img, p) for n, p in marks.items()}
        open(f'{A}{w}/s{s}_objects.bin', 'wb').write(bytes([len(res)]) + b''.join(encode(m) for m, _ in res.values()))
        print(t, sum(v[1] == 'ok' for v in res.values()), 'of', len(res), {n: v[1] for n, v in res.items() if v[1] != 'ok'})
        if prev:
            for n, (m, st) in res.items():
                if not isinstance(marks[n][0][0], list): cv2.polylines(img, [np.int32([[x * img.shape[1], y * img.shape[0]] for x, y in marks[n]])], True, (0, 0, 255), 1)
                cs, _ = cv2.findContours(m, 0, 1); cv2.drawContours(img, cs, -1, (0, 255, 0), 2)
            cv2.imwrite(f'{prev}/{w}_{s}.jpg', img, [1, 88])
if __name__ == '__main__': main()
