"""Puts the exact outlines made by docs/gen/sam_marks.py (branches sm-out-*, unpacked into <dir>) into s<N>_objects.bin.
usage (repo root): apply_sam_marks.py <dir of npz> [preview dir]
Every outline was looked at by eye (2.1.2027): KEEP_OLD = SAM caught the wrong thing, TOP = things standing on the object (vase, plant) stay as in the old mark, WHOLE = the old mark ended in the middle of the object."""
import sys, os, glob, numpy as np, cv2
sys.path.insert(0, 'docs/tools'); from tighten_marks import encode
J = 'app/src/main/assets/journey/'; W = 2400
KEEP_OLD = {'candy_2': [5, 6], 'candy_3': [7], 'classic_2': [1, 4], 'classic_3': [4, 5], 'cloud_4': [6], 'crystal_3': [1, 6], 'crystal_4': [2], 'cyber_2': [1], 'cyber_3': [5], 'cyber_5': [0, 2, 3], 'desert_2': [5], 'desert_3': [0, 1],
 'forest_3': [5], 'forest_4': [1, 4], 'forest_5': [0, 3, 8], 'haunted_2': [5], 'haunted_5': [1], 'industrial_1': [0], 'industrial_2': [6, 7], 'industrial_3': [3], 'jungle_1': [1, 6], 'jungle_3': [3], 'jungle_5': [6, 7],
 'market_1': [0], 'market_2': [5, 6], 'market_4': [8], 'military_1': [1], 'military_3': [1], 'military_5': [4], 'pirate_1': [5], 'pirate_4': [4], 'pirate_5': [4, 6], 'ruins_3': [6], 'space_3': [2], 'tundra_2': [7], 'tundra_3': [1],
 'underwater_3': [5, 6], 'underwater_4': [0], 'volcano_1': [0, 1, 6], 'volcano_2': [0], 'volcano_3': [0, 3, 4, 5]}
TAKE = {'cloud_2': [0], 'industrial_5': [1, 2], 'ruins_1': [0, 4], 'tundra_1': [3, 4, 5, 6], 'tundra_5': [6], 'classic_5': [5], 'industrial_1': [5], 'industrial_2': [5], 'desert_3': [3], 'jungle_5': [4], 'market_2': [7], 'industrial_3': [5], 'military_1': [2], 'classic_2': [0]}
TOPS = []
TOP = {'classic_2': [0], 'classic_5': [4], 'crystal_1': [0, 1], 'crystal_3': [3], 'desert_1': [4], 'desert_3': [2], 'forest_2': [2], 'industrial_1': [3], 'jungle_2': [3], 'military_2': [0], 'military_3': [3], 'space_1': [4], 'space_2': [5], 'tundra_1': range(9), 'volcano_3': [1]}
WHOLE = {'space_2': [6], 'space_5': [2, 3]}
REPLACED = {'ruins_4': {2: 'drum'}}
def clean(m):
    a = m.astype(np.uint8); k = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (9, 9)); a = cv2.morphologyEx(a, cv2.MORPH_CLOSE, k)
    cs, _ = cv2.findContours(a, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE); b = np.zeros_like(a); cv2.drawContours(b, cs, -1, 1, -1); b = cv2.morphologyEx(b, cv2.MORPH_OPEN, k)
    n, l, s, _ = cv2.connectedComponentsWithStats(b)
    if n < 2: return m
    return np.isin(l, [i for i in range(1, n) if s[i, 4] >= .1 * s[1:, 4].max()])
def exact(m):
    """the game knows an exact outline by its first four values (UserObjects.isExact)"""
    b = bytearray(encode(m.astype(np.uint8) * 255)); b[:4] = bytes([254, 252, 254, 252]) if b[0] > 127 else bytes([1, 3, 1, 3]); return bytes(b)
def with_top(m, r):
    """what stands on the object (vase, plant, lamp) was in the old mark and SAM left it out: a monster behind the table would cover it"""
    k = lambda d: cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * d + 1, 2 * d + 1)); a = m.astype(np.uint8); rest = cv2.morphologyEx((r & (cv2.dilate(a, k(16)) == 0)).astype(np.uint8), cv2.MORPH_OPEN, k(5))
    n, l, s, c = cv2.connectedComponentsWithStats(rest); xs = np.where(m.any(0))[0]; tops = m.argmax(0); out = m.copy()
    for i in range(1, n):
        x = int(c[i][0])
        if s[i, 4] < .04 * m.sum() or not xs.min() <= x <= xs.max(): continue
        near = tops[max(0, x - 40):x + 40][m[:, max(0, x - 40):x + 40].any(0)]
        if len(near) and c[i][1] < np.median(near): out |= (cv2.dilate((l == i).astype(np.uint8), k(18)) > 0) & r
    return out
def frame(r):
    """a phone booth or a shelter: only its posts cover a monster, it is seen through the glass"""
    a = r.astype(np.uint8); b = np.zeros_like(a); cs, _ = cv2.findContours(a, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE); cv2.drawContours(b, cs, -1, 1, -1); return b.sum() > 1.12 * a.sum()
def main():
    new = kept = 0
    for f in sorted(glob.glob(sys.argv[1] + '/*.npz')):
        st = os.path.basename(f)[:-4]; w, n = st.rsplit('_', 1); z = np.load(f); p = f'{J}{w}/s{n}_'; old = []; names = sorted({k.split('|')[0] for k in z.files if not (k[0] == 'm' and k.split('|')[0][1:].isdigit())})
        im = cv2.imread(p + 'world.jpg' if os.path.exists(p + 'world.jpg') else p + 'photo.jpg'); H = round(W * im.shape[0] / im.shape[1])
        if os.path.exists(p + 'objects.bin'): b = np.frombuffer(open(p + 'objects.bin', 'rb').read(), np.uint8); old = [b[1 + i * 65536:][:65536] for i in range(b[0])]
        def full(k):
            x0, y0, sx, sy = z[k + '|box']; l = cv2.resize(z[k + '|logit'].astype(np.float32), (int(sx), int(sy)), interpolation=cv2.INTER_CUBIC) > 0; m = np.zeros((H, W), bool); m[y0:y0 + sy, x0:x0 + sx] = l[:H - y0, :W - x0]; return m
        out = []; show = []
        for i, o in enumerate(old):
            r = cv2.resize(o.reshape(256, 256).astype(np.float32), (W, H)) >= 128; k = f'm{i}'; m = r; take = False
            if i in REPLACED.get(st, {}): m = clean(full(REPLACED[st][i])); take = True; names = [q for q in names if q != REPLACED[st][i]]
            elif frame(r): pass
            elif k + '|box' in z.files and i not in KEEP_OLD.get(st, []):
                m = full(k)
                if i not in WHOLE.get(st, []):
                    ys, xs = np.where(r); d = int(np.clip(.14 * min(np.ptp(xs), np.ptp(ys)), 14, 60)); m &= cv2.dilate(r.astype(np.uint8), cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * d + 1, 2 * d + 1))) > 0
                m = clean(m); u = (m & r).sum() / max(1, (m | r).sum()); take = u >= .6 or i in TAKE.get(st, []) or i in WHOLE.get(st, [])
                if not take: m = r
                elif i not in WHOLE.get(st, []):
                    q = with_top(m, r)
                    if q.sum() > m.sum(): TOPS.append((st, i, m, q))
                    m = q if i in TOP.get(st, []) else m
            out.append(exact(m) if take else o.tobytes()); show.append((m, take)); new += take; kept += not take
        for k in names: m = clean(full(k)); out.append(exact(m)); show.append((m, True)); new += 1
        if out: open(p + 'objects.bin', 'wb').write(bytes([len(out)]) + b''.join(out))
        if len(sys.argv) > 2:
            v = cv2.resize(im, (W, H))
            for m, t in show: cv2.drawContours(v, cv2.findContours(m.astype(np.uint8), 0, 1)[0], -1, (0, 255, 0) if t else (0, 0, 255), 3)
            cv2.imwrite(f'{sys.argv[2]}/{st}.jpg', cv2.resize(v, None, fx=.5, fy=.5, interpolation=cv2.INTER_AREA), [1, 85])
    print('exact', new, 'kept', kept)
if __name__ == '__main__': main()
