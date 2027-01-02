"""Exact outline of every hand-marked object of the journey stages: SAM looks at a close-up of each object in the picture the player sees.
usage (in GitHub Actions, see sam-marks.yml): sam_marks.py <model dir> <out dir> <shard> <shards>
input: s<N>_objects.bin of each stage + docs/stage-lab/extra_marks.json {"world_n": {"name": [[x,y],...]}} for objects that have no mark yet.
output: <out>/<world>_<n>.npz with, for every mark, the crop (x0,y0,side in pixels of the picture 2400 wide), the mask and the IoU with the old mark"""
import sys, os, glob, json, itertools, numpy as np
from PIL import Image, ImageDraw
from ai_edge_litert.interpreter import Interpreter
D, O, SH, N = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]); J = 'app/src/main/assets/journey/'; W = 2400
pr = np.frombuffer(open(D + '/p.bin', 'rb').read(), np.float32); g, pe, na = pr[:256], pr[256:512], pr[512:768]
def load(p): i = Interpreter(model_path=p, num_threads=4); i.allocate_tensors(); return i
E, C = load(D + '/e.tflite'), load(D + '/d.tflite'); IE = 256 * 64 * 64
def run(i, x): i.set_tensor(i.get_input_details()[0]['index'], x.astype(np.float32).reshape(i.get_input_details()[0]['shape'])); i.invoke(); return i.get_tensor(i.get_output_details()[0]['index']).reshape(-1).copy()
def token(x, y): cx, cy = 2 * (x + .5) / 1024 - 1, 2 * (y + .5) / 1024 - 1; p = 2 * np.pi * (cx * g[:128] + cy * g[128:]); return np.concatenate([np.sin(p), np.cos(p)]) + pe
def read_bin(f):
    b = np.frombuffer(open(f, 'rb').read(), np.uint8); return b[1:].reshape(b[0], 256, 256).astype(np.float32)
def spread(m, k=4):
    ys, xs = np.where(m); rng = np.random.RandomState(1); c = np.stack([xs, ys], 1).astype(np.float32); q = c[rng.choice(len(c), min(k, len(c)), replace=False)]
    for _ in range(12): a = ((c[:, None] - q[None]) ** 2).sum(2).argmin(1); q = np.stack([c[a == j].mean(0) if (a == j).any() else q[j] for j in range(len(q))])
    return [tuple(c[((c - p) ** 2).sum(1).argmin()]) for p in q]
def erode(m):
    for _ in range(6):
        e = m.copy(); e[1:] &= m[:-1]; e[:-1] &= m[1:]; e[:, 1:] &= m[:, :-1]; e[:, :-1] &= m[:, 1:]
        if e.sum() < 30: break
        m = e
    return m
extra = json.load(open('docs/stage-lab/extra_marks.json')) if os.path.exists('docs/stage-lab/extra_marks.json') else {}
T = sorted({(f.split('/')[-2], f.split('/')[-1].split('_')[0][1:]) for f in glob.glob(J + '[!l]*/s*_photo.jpg')}); os.makedirs(O, exist_ok=True)
for w, n in T[SH::N]:
    p = f'{J}{w}/s{n}_'; f = p + 'world.jpg'; im = Image.open(f if os.path.exists(f) else p + 'photo.jpg').convert('RGB'); H = round(W * im.height / im.width); im = im.resize((W, H), 3)
    rough = []
    if os.path.exists(p + 'objects.bin'): rough += [('m%d' % i, np.asarray(Image.fromarray(a).resize((W, H), 2)) >= 128) for i, a in enumerate(read_bin(p + 'objects.bin'))]
    for name, pts in extra.get(f'{w}_{n}', {}).items(): z = Image.new('1', (W, H)); ImageDraw.Draw(z).polygon([(x * W, y * H) for x, y in pts], fill=1); rough.append((name, np.asarray(z)))
    out = {}
    for name, m in rough:
        ys, xs = np.where(m)
        if len(xs) < 400: continue
        side = int(np.clip(1.5 * max(np.ptp(xs), np.ptp(ys)), 300, H)); x0 = int(np.clip((xs.min() + xs.max() - side) / 2, 0, W - side)); y0 = int(np.clip((ys.min() + ys.max() - side) / 2, 0, H - side))
        # a wide object: squeezed into the square rather than cut
        sx = int(np.clip(1.25 * np.ptp(xs), side, W)); x0 = int(np.clip((xs.min() + xs.max() - sx) / 2, 0, W - sx))
        a = (np.asarray(im.crop((x0, y0, x0 + sx, y0 + side)).resize((1024, 1024), 3), np.float32) / 255 - np.array([.485, .456, .406])) / np.array([.229, .224, .225]); F = run(E, a.transpose(2, 0, 1))
        r = np.asarray(Image.fromarray(m[y0:y0 + side, x0:x0 + sx]).resize((256, 256), 0)).astype(bool); P = [(x * 4 + 2, y * 4 + 2) for x, y in spread(erode(r))]; best = (-1, None)
        for q in [(a,) for a in P] + list(itertools.combinations(P, 2)):
            t = [token(*x) for x in q] + ([na] if len(q) == 1 else []); L = run(C, np.concatenate([F[:IE], *t, F[IE:]])).reshape(3, 256, 256)
            for l in L:
                b = l > 0; u = (b & r).sum() / max(1, (b | r).sum())
                if u > best[0]: best = (u, l)
        out[name + '|box'] = np.array([x0, y0, sx, side]); out[name + '|iou'] = np.float32(best[0]); out[name + '|logit'] = np.clip(best[1] * 8, -127, 127).astype(np.int8)
        print(w, n, name, 'IoU %.2f' % best[0], flush=True)
    np.savez_compressed(f'{O}/{w}_{n}.npz', **out)
