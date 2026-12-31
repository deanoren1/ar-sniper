# battle end / pause crests and icons painted with ChatGPT (31 Dec 2026), and the shop frames turned from neon purple to blue; usage: cut_popups.py <captures> <drawable dir>
import os
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cut_hub.py')).read(); exec(src[:src.index("for n, a, b in [")])
def cut(img, name, size=None, parts=None):
    S = key(img, 'g', 225, 60)
    S[:2] = 0; S[-2:] = 0; S[:, :2] = 0; S[:, -2:] = 0
    if not parts: save(S, name, size); return
    n, l, st, c = cv2.connectedComponentsWithStats((S[..., 3] > 60).astype(np.uint8)); w = S.shape[1] / 2
    for i, nm in enumerate(parts):
        mk = cv2.dilate(np.isin(l, [j for j in range(1, n) if st[j, 4] > 150 and int(c[j][0] // w) == i]).astype(np.uint8), np.ones((5, 5), np.uint8)); o = S.copy(); o[..., 3] *= mk; save(o, nm, size)
for h_, n in (('21e426b0', 'crest_win'), ('9e031af5', 'crest_lose'), ('5dd71e92', 'crest_pause'), ('0ca0ffb8', 'crest_vs')):
    a = rd(h_); cut(cv2.resize(a, None, fx=.72, fy=.72, interpolation=cv2.INTER_AREA), n)
cut(rd('df85766c')[:480], '', 300, ['hi_star', 'hi_star_off']); cut(rd('8320e279')[:480], '', 256, ['hi_ad', 'hi_xp'])
cut(rd('215c2a78'), '', 320, ['hi_sad', 'hi_offline']); cut(rd('e53d8e8e'), '', 256, ['hi_update', 'hi_trash'])
t = cv2.imread(f'{R}/hi_trash.webp', -1); g = (t[..., 1].astype(int) - np.maximum(t[..., 0], t[..., 2])) > 25; t[g, :3] = (56, 20, 8); cv2.imwrite(f'{R}/hi_trash.webp', t, [cv2.IMWRITE_WEBP_QUALITY, 92])
# neon purple -> blue (run once on the original files, with BLUE=1)
if os.environ.get('BLUE'):
    for n in 'shop_frame shop_tile shop_hdr arm_tile arm_bg shop_bg wm_gal_frame wm_gal_btn_share wm_gal_btn_delete wm_gal_btn_blank'.split():
        p = glob.glob(f'{R}/{n}.*')[0]; f = cv2.imread(p, -1); q = cv2.cvtColor(f[..., :3], cv2.COLOR_BGR2HSV).astype(np.float32); h_ = q[..., 0]
        mk = (h_ > 104) & (h_ < 176); q[..., 0] = np.where(mk, 104 + (h_ - 104) * .14, h_)
        if n.endswith('bg'): q[..., 2] = np.where(mk, q[..., 2] * .92, q[..., 2])
        o = cv2.cvtColor(q.clip(0, 255).astype(np.uint8), cv2.COLOR_HSV2BGR); o = np.dstack([o, f[..., 3]]) if f.shape[2] == 4 else o
        cv2.imwrite(p, o, [cv2.IMWRITE_WEBP_QUALITY, 92] if p.endswith('webp') else [cv2.IMWRITE_JPEG_QUALITY, 92]); print(p, o.shape)
