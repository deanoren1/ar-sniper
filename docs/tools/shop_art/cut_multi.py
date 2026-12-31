# multiplayer art painted with ChatGPT (31 Dec 2026): three card pictures and an icon sheet on green; uses the helpers of cut_hub.py
import re, sys, os
src = open(os.path.join(os.path.dirname(__file__), 'cut_hub.py')).read(); exec(src[:src.index("for n, a, b in [")])
for n, hsh in (('mp_coop', '342f90b9'), ('mp_versus', '0137561c'), ('mp_team', '66d94cc1')):
    cv2.imwrite(f'{R}/{n}.webp', cv2.resize(rd(hsh), (1080, 720), interpolation=cv2.INTER_AREA), [cv2.IMWRITE_WEBP_QUALITY, 90])
S = key(v('fd2ec25b', '094e04c2'), 'g', 225, 60); S[1016:] = 0
n, l, st, c = cv2.connectedComponentsWithStats((S[..., 3] > 60).astype(np.uint8))
for i, nm in enumerate('stopwatch infinity globe arc create join copy share blue red dice camera'.split()):
    ids = [j for j in range(1, n) if st[j, 4] > 150 and int(c[j][1] * 3 // 1024) * 4 + int(c[j][0] // 384) == i]
    mk = cv2.dilate(np.isin(l, ids).astype(np.uint8), np.ones((5, 5), np.uint8)); o = S.copy(); o[..., 3] *= mk; save(o, 'hi_' + nm, 256)
