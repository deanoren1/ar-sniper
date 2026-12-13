"""Cut the 6 gun icons out of Dean's 3x2 green-screen sheet, key the green, despill, tight-crop.
usage: python3 -I cut_weapons.py SHEET OUTDIR"""
import sys
import numpy as np
import cv2

sheet, out = sys.argv[1], sys.argv[2]
NAMES = [["assault_rifle", "smg", "shotgun"], ["frost_cannon", "pulse_rifle", "bio_rifle"]]

img = cv2.imread(sheet, cv2.IMREAD_COLOR)  # BGR
h, w = img.shape[:2]
f = img.astype(np.float32)
b, g, r = f[..., 0], f[..., 1], f[..., 2]
# green dominance: 0 on the art, large on the screen
dom = g - np.maximum(r, b)
# the screen is ~245; the lime bio rifle reaches ~180, so only near-pure screen green is keyed
alpha = np.clip(1.0 - (dom - 185.0) / 45.0, 0.0, 1.0)  # dom<=185 opaque, dom>=230 transparent
# despill: never let green exceed the brighter of red/blue on semi-/opaque pixels
g2 = np.minimum(g, np.maximum(r, b) + 6.0)
f[..., 1] = np.where(alpha < 0.98, g2, g)  # despill only the soft edge, never the lime art
a8 = (alpha * 255).astype(np.uint8)
# the bio rifle's glowing slots are almost screen-green: small holes fully enclosed by its body are glow, not gaps
# (real gaps such as the stock triangle are much bigger, and they stay transparent)
orig = img.astype(np.float32)
holes = (a8 < 128).astype(np.uint8)
nh, labh, sth, cenh = cv2.connectedComponentsWithStats(holes, 4)
bg = 1 + int(np.argmax(sth[1:, cv2.CC_STAT_AREA]))
for k in range(1, nh):
    if k == bg or sth[k, cv2.CC_STAT_AREA] > 700:
        continue
    cx, cy = cenh[k]
    if int(cx * 3 // w) == 2 and int(cy * 2 // h) == 1:  # bio rifle cell
        m = labh == k
        a8[m] = 255
        f[m] = orig[m]
# drop specks: keep only big blobs
n, lab, stats, _ = cv2.connectedComponentsWithStats((a8 > 40).astype(np.uint8), 8)
keep = np.zeros(n, bool)
keep[1:] = stats[1:, cv2.CC_STAT_AREA] > 4000
mask = keep[lab]
a8 = np.where(mask | (cv2.dilate(mask.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0), a8, 0).astype(np.uint8)
rgba = np.dstack([np.clip(f, 0, 255).astype(np.uint8), a8])

# each kept blob goes to the weapon whose cell holds its centroid (art crosses the grid lines)
# label on the solid core (soft edges of neighbouring guns touch); the soft edge is added back per gun below
core = (a8 > 200).astype(np.uint8)
_, lab2, st2, cen = cv2.connectedComponentsWithStats(core, 8)
# a blob wider than ~1.3 cells is two guns touching (frost cannon muzzle on the pulse rifle stock):
# split it with a watershed seeded away from the cell line, so the cut follows the dark outline between them
cell_w = w / 3
nxt = lab2.max() + 1
for k in range(1, len(st2)):
    if st2[k, cv2.CC_STAT_WIDTH] <= cell_w * 1.3:
        continue
    blob = lab2 == k
    xs_ = np.arange(w)[None, :].repeat(h, 0)
    # shrink the blob until the two guns come apart (the contact is thin), then give every pixel to the nearest body:
    # the touching outline goes back to the gun it belongs to, whatever the direction of the contact
    bm = blob.astype(np.uint8)
    dist = cv2.distanceTransform(bm, cv2.DIST_L2, 5)
    for thr in (6, 9, 12, 16, 20, 26):
        nseed, seedlab, sst, _ = cv2.connectedComponentsWithStats((dist > thr).astype(np.uint8), 8)
        big = [q for q in range(1, nseed) if sst[q, cv2.CC_STAT_AREA] > 2000]
        if len(big) >= 2:
            break
    big = sorted(big, key=lambda q: -sst[q, cv2.CC_STAT_AREA])[:2]
    seeds = np.isin(seedlab, big)
    _, near = cv2.distanceTransformWithLabels((~seeds).astype(np.uint8), cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_CCOMP)
    # map the nearest-seed label to "left" / "right" body by the bodies' x centre
    lab_of = {q: near[seedlab == q][0] for q in big}
    right_q = max(big, key=lambda q: np.where(seedlab == q)[1].mean())
    lab2[blob & (near == lab_of[right_q])] = nxt
    nxt += 1
n2 = lab2.max() + 1
st2 = np.zeros((n2, 5), np.int64); cen = np.zeros((n2, 2))
for k in range(1, n2):
    ys_, xs__ = np.where(lab2 == k)
    if len(xs__):
        st2[k, cv2.CC_STAT_AREA] = len(xs__); cen[k] = (xs__.mean(), ys_.mean())
for ri, row in enumerate(NAMES):
    for ci, name in enumerate(row):
        sel = np.zeros_like(a8, bool)
        for k in range(1, len(st2)):
            if st2[k, cv2.CC_STAT_AREA] < 300:
                continue
            cx, cy = cen[k]
            if int(cx * 3 // w) == ci and int(cy * 2 // h) == ri:
                sel |= lab2 == k
        others = (lab2 > 0) & ~sel
        sel = (cv2.dilate(sel.astype(np.uint8), np.ones((7, 7), np.uint8)) > 0) & (a8 > 0) & ~others
        ys, xs = np.where(sel)
        y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
        crop = rgba[y0:y1, x0:x1].copy()
        crop[..., 3] = np.where(sel[y0:y1, x0:x1], crop[..., 3], 0)
        cv2.imwrite(f"{out}/arm_w_{name}.webp", crop, [cv2.IMWRITE_WEBP_QUALITY, 92])
        print(name, crop.shape[1], "x", crop.shape[0])
