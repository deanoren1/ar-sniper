# menu art painted with ChatGPT (31 Dec 2026): backgrounds are stitched from screen captures, sprites are keyed (green / magenta) and trimmed
import cv2, numpy as np, glob, sys
D, R = sys.argv[1], sys.argv[2]
def rd(h): return cv2.imread(glob.glob(f'{D}/*{h}.png')[0])[..., :3]
def v(a, b, off=510):  # b starts at row [off] of the picture
    a, b = rd(a), rd(b); o = np.zeros((1024, 1536, 3), np.uint8); o[off:off + b.shape[0]] = b[:1024 - off]; o[:a.shape[0] - 2] = a[:-2]; return o
def h(a, b, w, H, off):
    a, b = rd(a), rd(b); o = np.zeros((H, w, 3), np.uint8); o[:, off:] = b[:H, :w - off]; o[:, :a.shape[1] - 2] = a[:H, :-2]; return o
def key(a, k, hi=244, lo=24):
    a = a.astype(np.float32); b, g, r = a[..., 0], a[..., 1], a[..., 2]
    m = (g - np.maximum(r, b)) if k == 'g' else (np.minimum(r, b) - g); m = np.clip((m - 25) / 170, 0, 1)
    # only the pure key colour counts (the green check and the purple chip are not background)
    pure = (g > hi) & (np.maximum(r, b) < lo) if k == 'g' else (np.minimum(r, b) > hi) & (g < lo)
    n, l, st, _ = cv2.connectedComponentsWithStats(pure.astype(np.uint8)); ok = np.isin(l, [i for i in range(1, n) if st[i, 4] > (60 if hi > 240 else 12)]).astype(np.uint8)
    near = cv2.dilate(ok, np.ones((7, 7), np.uint8)) > 0; al = np.where(near, 1 - m, 1.)
    if k == 'g': a[..., 1] = np.where(near, np.minimum(g, np.maximum(r, b)), g)
    else:
        e = np.where(near, np.clip(np.minimum(r, b) - g, 0, None), 0); a[..., 0] -= e; a[..., 2] -= e
    return np.dstack([a, al * 255]).clip(0, 255).astype(np.uint8)
def save(o, name, size=None):
    n, l, st, _ = cv2.connectedComponentsWithStats((o[..., 3] > 60).astype(np.uint8))
    keep = cv2.dilate(np.isin(l, [i for i in range(1, n) if st[i, 4] > 150]).astype(np.uint8), np.ones((5, 5), np.uint8)); o[..., 3] *= keep
    ys, xs = np.nonzero(o[..., 3] > 20); o = o[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    if size:
        pm = o.astype(np.float32); pm[..., :3] *= pm[..., 3:] / 255; s = size / max(o.shape[:2]); pm = cv2.resize(pm, None, fx=s, fy=s, interpolation=cv2.INTER_AREA); pm[..., :3] /= np.maximum(pm[..., 3:], 1) / 255; o = pm.clip(0, 255).astype(np.uint8)
        c = np.zeros((size, size, 4), np.uint8); y, x = (size - o.shape[0]) // 2, (size - o.shape[1]) // 2; c[y:y + o.shape[0], x:x + o.shape[1]] = o; o = c
    cv2.imwrite(f'{R}/{name}.webp', o, [cv2.IMWRITE_WEBP_QUALITY, 92]); print(name, o.shape)
for n, a, b in [('hub_bg', '45b18837', 'a56e706c'), ('hub_road_bg', '894bc95f', 'e3f9b040'), ('hub_soft_bg', '5a5c9806', 'e2d08682')]:
    cv2.imwrite(f'{R}/{n}.webp', h(a, b, 1842, 852, 921), [cv2.IMWRITE_WEBP_QUALITY, 90])
cv2.imwrite(f'{R}/hub_banner.webp', h('5d466981', 'a1ba3dba', 2172, 723, 1083)[60:], [cv2.IMWRITE_WEBP_QUALITY, 90])
for a, b, n in (('cecbea92', 'bf18f7e2', 'hub_monsters'), ('bfe206e0', 'd27caeac', 'hub_road_title')):
    q = key(v(a, b), 'g', 215, 70); q[1016:] = 0; save(q, n)
A = key(v('2563f590', '1e2c4860'), 'm'); B = key(v('807a45f8', '25d9c649'), 'g')
for S, names in ((A, 'target monster boss hourglass map photo chip flame laurel shirt person shield'), (B, 'mail megaphone gift chest calendar gear blaster friends cards bars lock island')):
    S[1016:] = 0
    n, l, st, c = cv2.connectedComponentsWithStats((S[..., 3] > 60).astype(np.uint8))
    for i, nm in enumerate(names.split()):  # every piece belongs to the cell its centre is in, so an icon may cross its cell
        ids = [j for j in range(1, n) if st[j, 4] > 150 and int(c[j][1] * 3 // 1024) * 4 + int(c[j][0] // 384) == i]
        mk = cv2.dilate(np.isin(l, ids).astype(np.uint8), np.ones((5, 5), np.uint8)); o = S.copy(); o[..., 3] *= mk; save(o, 'hi_' + nm, 256)

# frame variants: only the purple ring changes its hue, the gold stays
f = cv2.imread(f'{R}/ds_frame.webp', -1); hsv = cv2.cvtColor(f[..., :3], cv2.COLOR_BGR2HSV).astype(np.int32)
for n, hue in (('ice', 98), ('jungle', 58), ('fire', 2)):
    q = hsv.copy(); mk = (hsv[..., 0] > 118) & (hsv[..., 0] < 172); q[..., 0] = np.where(mk, hue + (hsv[..., 0] - 145) // 6, hsv[..., 0]) % 180
    cv2.imwrite(f'{R}/ds_frame_{n}.webp', np.dstack([cv2.cvtColor(q.astype(np.uint8), cv2.COLOR_HSV2BGR), f[..., 3]]), [cv2.IMWRITE_WEBP_QUALITY, 92])
