"""Automatic check of every hiding place in every journey stage, on the PAINTED world the player sees.
A monster is cut by the mask of its object. The cut looks right only when a real edge of the object is drawn there, and when the object is solid.
  edge = how much of the cut line lies on a real edge of the painting (0..1)
  diff = how different the object looks from what is next to it (LAB). Low = glass, frame, gap: the background shows through, but the monster does not
Needs the simulation (docs/tools/stage_sim, dump.jar). usage: hideout_audit.py <sim dir> <sim jar> <out dir> [world:stage ...]"""
import subprocess, sys, os, re, glob, json, numpy as np, cv2
H, JAR, OUT = sys.argv[1:4]; ONLY = sys.argv[4:]; J = os.path.join(os.path.dirname(__file__), '../../app/src/main/assets/journey/'); W, HH = 1300, 619
def stage(w, n):
    D = f'{H}/m_{w}_{n}'; subprocess.run(['bash', f'{H}/learn/prep_marks.sh', f'{w}:{n}'], capture_output=True); os.makedirs(D + 'w/analysis_cache', exist_ok=True)
    for f in os.listdir(D):
        if f.endswith('.bin') and 'spots' not in f: open(f'{D}w/{f}', 'wb').write(open(f'{D}/{f}', 'rb').read())
    p = f'{J}{w}/s{n}_'; g = p + 'world.bin.gz'
    if not os.path.exists(g): g = p + 'photo.bin.gz'
    open(D + 'w/analysis_cache/k.bin', 'wb').write(subprocess.run(['gunzip', '-c', g], capture_output=True).stdout)
    for a, b in (('spotsoff.txt', 'spotsoff_k.txt'), ('windows.bin', 'windows_k.bin')):
        if os.path.exists(f'{D}w/{b}'): os.remove(f'{D}w/{b}')
        if os.path.exists(p + a): open(f'{D}w/{b}', 'wb').write(open(p + a, 'rb').read())
    img = p + 'world.jpg'; img = img if os.path.exists(img) else p + 'photo.jpg'
    o = subprocess.run(['java', '-cp', f'{H}/learn/dump.jar:{H}/{JAR}', 'SpotDumpKt', D + 'w', img], capture_output=True, text=True).stdout
    im = cv2.resize(cv2.imread(img), (W, HH), interpolation=cv2.INTER_AREA); lab = cv2.cvtColor(cv2.GaussianBlur(im, (0, 0), 1), cv2.COLOR_BGR2LAB).astype(np.float32)
    gr = sum(np.hypot(cv2.Sobel(lab[..., c], cv2.CV_32F, 1, 0), cv2.Sobel(lab[..., c], cv2.CV_32F, 0, 1)) for c in range(3)); near = cv2.dilate(gr, np.ones((7, 7)))
    masks, res = {}, []
    lines = o.split('\n')
    for l in lines:
        if l.startswith('MASK'): _, i, b = l.split(); masks[i] = b
    for l in lines:
        if not l.startswith('SPOT'): continue
        _, i, way, x, y, r, m, cls, cx, cy, mw, mh, gw, gh = l.split(); X, Y, R = float(x) * W, float(y) * HH, float(r) * HH
        if way == 'window': continue
        cx, cy, mw, mh, gw, gh = map(int, (cx, cy, mw, mh, gw, gh)); a = np.frombuffer(masks[i].encode(), np.uint8).reshape(mh, mw) - 48
        full = np.zeros((gh, gw), np.uint8); full[cy:cy + mh, cx:cx + mw] = a[:gh - cy, :gw - cx]; M = (cv2.resize(full * 255, (W, HH), interpolation=cv2.INTER_LINEAR) > 127).astype(np.uint8)
        box = np.zeros_like(M); cv2.ellipse(box, (int(X), int(Y - .1 * R)), (max(2, int(.8 * R)), max(2, int(1.05 * R))), 0, 0, 360, 1, -1)
        edge = (cv2.dilate(M, np.ones((3, 3), np.uint8)) - M) & box
        if way == 'rise': edge[int(Y + R * .8):] = 0
        n = int(edge.sum())
        if n < 8: continue
        sup = float((near[edge > 0] > 95).mean())
        ins = (cv2.erode(M, np.ones((9, 9), np.uint8)) & cv2.dilate(edge, np.ones((31, 31), np.uint8))) > 0; outs = ((1 - cv2.dilate(M, np.ones((9, 9), np.uint8))) & cv2.dilate(edge, np.ones((31, 31), np.uint8))) > 0
        if ins.sum() < 20 or outs.sum() < 20: d = 0.
        else: d = float(np.linalg.norm(lab[ins].mean(0) - lab[outs].mean(0)) + np.abs(lab[ins].std(0) - lab[outs].std(0)).sum())
        res.append(dict(world=w, stage=n_s, id=i, way=way, x=round(X), y=round(Y), r=round(R), marked=m == 'M', cls=cls, edge=round(sup, 2), diff=round(d, 1)))
        c = max(60, int(2.2 * R)); x0, y0 = int(np.clip(X - c, 0, W - 2 * c)) if 2 * c < W else 0, int(np.clip(Y - c, 0, HH - 2 * c)) if 2 * c < HH else 0
        v = im.copy(); body = (box > 0) & (M == 0); v[body] = (v[body] * .35 + np.array([255, 60, 255]) * .65).astype(np.uint8); k = cv2.findContours(M, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)[0]; cv2.drawContours(v, k, -1, (0, 255, 0), 1)
        t = cv2.resize(v[y0:y0 + 2 * c, x0:x0 + 2 * c], (240, 240)); res[-1]['tile'] = t
    return res
A = []
for f in sorted(glob.glob(J + '*/s?_photo.jpg')):
    w, n_s = re.search(r'journey/(\w+)/s(\d)_', f).groups()
    if ONLY and f'{w}:{n_s}' not in ONLY: continue
    A += stage(w, n_s)
A.sort(key=lambda q: min(q['edge'] * 100, q['diff'] * 2.2)); T = [q.pop('tile') for q in A]; json.dump(A, open(OUT + '/audit.json', 'w'))
for s in range(0, min(len(A), 160), 80):
    S = np.zeros((262 * 10, 240 * 8, 3), np.uint8)
    for k, (q, t) in enumerate(zip(A[s:s + 80], T[s:s + 80])):
        y, x = k // 8 * 262, k % 8 * 240; S[y + 22:y + 262, x:x + 240] = t; cv2.putText(S, f"{q['world']}{q['stage']} {q['way']}{q['id']} e{q['edge']} d{q['diff']:.0f}{'M' if q['marked'] else ''}", (x + 2, y + 15), 0, .42, (0, 255, 255), 1)
    cv2.imwrite(f'{OUT}/audit{s // 80}.jpg', S, [1, 88])
print(len(A), 'hiding places')
