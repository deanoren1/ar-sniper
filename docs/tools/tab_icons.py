"""Pull the icon out of each sidebar button (armt_<tab>_off, shop_tab_<tab>_off): flood-fill the button's dark purple background from the
crop's border, keep the rest. usage: python3 -I tab_icons.py RES_DIR OUT_DIR [armory|shop]"""
import sys
import numpy as np
import cv2

res, out = sys.argv[1], sys.argv[2]
kind = sys.argv[3] if len(sys.argv) > 3 else "armory"
TABS = ["guns", "heavy", "skins", "abilities"] if kind == "armory" else ["shop", "coins", "diamonds", "ai", "bundles"]
SRC = "armt_{}_off.webp" if kind == "armory" else "shop_tab_{}_off.webp"
OUT = "armi_{}.webp" if kind == "armory" else "shopi_{}.webp"
for tab in TABS:  # armory: the atom (special) is drawn in code, AtomIcon
    img = cv2.imread(f"{res}/" + SRC.format(tab), cv2.IMREAD_UNCHANGED)
    h, w = img.shape[:2]
    # the icon sits in the left part, inside the button's rim
    x0, x1, y0, y1 = int(w * 0.03), int(w * 0.40), int(h * 0.10), int(h * 0.90)
    crop = img[y0:y1, x0:x1].copy()
    bgr = np.ascontiguousarray(crop[..., :3])
    ch, cw = bgr.shape[:2]
    mask = np.zeros((ch + 2, cw + 2), np.uint8)
    flags = 4 | cv2.FLOODFILL_MASK_ONLY | (255 << 8)
    # seed along the whole border: every background pixel is reachable from it through similar colours
    for x in range(cw):
        for y in (0, ch - 1):
            if mask[y + 1, x + 1] == 0:
                cv2.floodFill(bgr, mask, (x, y), 0, (14, 14, 14), (14, 14, 14), flags)
    for y in range(ch):
        for x in (0, cw - 1):
            if mask[y + 1, x + 1] == 0:
                cv2.floodFill(bgr, mask, (x, y), 0, (14, 14, 14), (14, 14, 14), flags)
    bg = mask[1:-1, 1:-1] > 0
    # background enclosed by the icon (between the atom's orbits): same colour as the border background, not reachable
    ref = np.median(bgr[bg].reshape(-1, 3).astype(np.float32), axis=0)
    close = np.linalg.norm(bgr.astype(np.float32) - ref, axis=2) < 20
    nh, labh, sth, _ = cv2.connectedComponentsWithStats((close & ~bg).astype(np.uint8), 4)
    for k in range(1, nh):
        if sth[k, cv2.CC_STAT_AREA] >= 6:
            bg |= labh == k
    # keep the largest foreground blob plus anything close to it (icon parts), soften the edge by 1px
    fg = (~bg).astype(np.uint8)
    n, lab, st, _ = cv2.connectedComponentsWithStats(fg, 8)
    if n > 1:
        big = 1 + int(np.argmax(st[1:, cv2.CC_STAT_AREA]))
        near = cv2.dilate((lab == big).astype(np.uint8), np.ones((9, 9), np.uint8)) > 0
        keep = np.zeros_like(fg, bool)
        for k in range(1, n):
            if st[k, cv2.CC_STAT_AREA] > 12 and (near & (lab == k)).any():
                keep |= lab == k
        fg = keep.astype(np.uint8)
    # drop thin flat strips (a piece of the button's rim under the icon): wide, at most 5px tall
    n2, lab2, st2, _ = cv2.connectedComponentsWithStats(fg.astype(np.uint8), 8)
    for k in range(1, n2):
        if st2[k, cv2.CC_STAT_HEIGHT] <= 5 and st2[k, cv2.CC_STAT_WIDTH] > 3 * st2[k, cv2.CC_STAT_HEIGHT]:
            fg[lab2 == k] = 0
    # a rim strip still glued to the icon: rows at the bottom that are much thinner than the icon and purple-ish
    ys_, xs_ = np.where(fg > 0)
    if len(ys_):
        bottom = ys_.max()
        for y in range(bottom, bottom - 8, -1):
            row = fg[y] > 0
            px = bgr[y][row].astype(int)
            if row.sum() and ((px[:, 0] > px[:, 1] + 30) & (px[:, 1] < 120)).mean() > 0.6:  # purple rim (little green), not the icon
                fg[y] = 0
            else:
                break
    if tab == "shop":
        # the cart is only yellow and black: any purple pixel is the button's rim showing through
        b_, g_, r_ = bgr[..., 0].astype(int), bgr[..., 1].astype(int), bgr[..., 2].astype(int)
        fg[(b_ > g_ + 30) & (g_ < 120)] = 0
    # and tiny loose specks left over from the rim
    n3, lab3, st3, _ = cv2.connectedComponentsWithStats(fg.astype(np.uint8), 8)
    for k in range(1, n3):
        if st3[k, cv2.CC_STAT_AREA] < 40:
            fg[lab3 == k] = 0
    alpha = cv2.GaussianBlur(fg.astype(np.float32) * 255, (3, 3), 0).astype(np.uint8)
    rgba = np.dstack([bgr, alpha])
    ys, xs = np.where(alpha > 10)
    rgba = rgba[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    cv2.imwrite(f"{out}/" + OUT.format(tab), rgba, [cv2.IMWRITE_WEBP_QUALITY, 95])
    print(tab, rgba.shape[1], "x", rgba.shape[0])
