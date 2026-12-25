"""Pre-computes the scene analysis of the official stage photos, exactly like SceneSegmenter.kt (TIPSv2 LiteRT, tiles 0.75/0.8,
grid 640), and writes AnalysisCache .bin files (gzip) next to each image: s<N>_photo.bin.gz, s<N>_world.bin.gz."""
import glob, gzip, struct, sys, os, numpy as np
from PIL import Image
from ai_edge_litert.interpreter import Interpreter
MODEL = sys.argv[1]
it = Interpreter(model_path=MODEL, num_threads=4); it.allocate_tensors()
inp = it.get_input_details()[0]; outs = it.get_output_details()
print("in", inp["shape"], [ (o["name"], tuple(o["shape"])) for o in outs ])
def pick(shape_tail):
    for o in outs:
        if tuple(o["shape"][-len(shape_tail):]) == shape_tail: return o["index"]
DEPTH = next(o["index"] for o in outs if int(np.prod(o["shape"])) == 448*448)
SEG = next(o["index"] for o in outs if int(np.prod(o["shape"])) == 150*256*256)
def run_tile(tile):
    t = tile.resize((448, 448), Image.BILINEAR, reducing_gap=None)
    a = np.asarray(t, dtype=np.float32) / 255.0
    x = np.transpose(a, (2, 0, 1))[None].astype(np.float32)
    if tuple(inp["shape"]) != x.shape: x = x.reshape(inp["shape"])
    it.set_tensor(inp["index"], x); it.invoke()
    d = it.get_tensor(DEPTH).reshape(448 * 448).astype(np.float32)
    s = it.get_tensor(SEG).reshape(150, 256 * 256)
    s = np.where(np.isfinite(s), s, -1e9)
    d = np.where(np.isfinite(d), d, np.nanmean(np.where(np.isfinite(d), d, np.nan)) if np.isfinite(d).any() else 3.0)
    return s.argmax(0).astype(np.uint8), d
def starts(length, side, stride):
    out, s = [], 0
    while True:
        out.append(min(s, length - side))
        if s + side >= length: break
        s += stride
    return list(dict.fromkeys(out))
def analyze(img):
    w, h = img.size; aspect = w / h
    gw = min(max(round(640 * aspect / 1.8), 640), 1600) if aspect > 2.2 else 640
    gh = max(round(gw * h / w), 1)
    labels = np.zeros(gw * gh, np.uint8); depth = np.zeros(gw * gh, np.float32); best = np.zeros(gw * gh, np.float32); acc = np.zeros(gw * gh); soft = np.zeros(gw * gh); shifts = []
    side = min(max(round(min(w, h) * 0.75), 64), min(w, h)); stride = max(round(side * 0.8), 1)
    L, T = starts(w, side, stride), starts(h, side, stride)
    for top in T:
        for left in L:
            tl, td = run_tile(img.crop((left, top, left + side, top + side)))
            gx0 = min(max(left * gw // w, 0), gw - 1); gx1 = min(max(((left + side) * gw + w - 1) // w, 1), gw)
            gy0 = min(max(top * gh // h, 0), gh - 1); gy1 = min(max(((top + side) * gh + h - 1) // h, 1), gh)
            # same as TileMerge.kt: every tile is scaled to what is already there, then blended by a weight that has no ties
            v = ((np.arange(gy0, gy1) + 0.5) * h / gh - top) / side; u = ((np.arange(gx0, gx1) + 0.5) * w / gw - left) / side
            gys = np.arange(gy0, gy1)[(v >= 0) & (v < 1)]; gxs = np.arange(gx0, gx1)[(u >= 0) & (u < 1)]; v = v[(v >= 0) & (v < 1)]; u = u[(u >= 0) & (u < 1)]
            idx = (gys[:, None] * gw + gxs[None]); wt = 16 * (u * (1 - u))[None] * (v * (1 - v))[:, None] + 0.001
            lg = np.log(np.maximum(0.05, td[(v * 448).astype(int)[:, None] * 448 + (u * 448).astype(int)[None]])); lb = tl[(v * 256).astype(int)[:, None] * 256 + (u * 256).astype(int)[None]]
            seen = soft[idx] > 0; shift = float(np.clip(np.median((acc[idx] / np.maximum(soft[idx], 1e-12) - lg)[seen]), -0.6, 0.6)) if seen.sum() > 150 else 0.0
            shifts.append(shift); upd = wt > best[idx]; best[idx[upd]] = wt[upd]; labels[idx[upd]] = lb[upd]
            acc[idx] += wt ** 2 * (lg + shift); soft[idx] += wt ** 2
    depth = np.exp(acc / np.maximum(soft, 1e-12) - np.mean(shifts)).astype(np.float32); print("tile scales", np.round(np.exp(shifts), 2).tolist())
    return gw, gh, labels, depth, len(L) * len(T)
ONLY = os.environ.get("ONLY", "*")
SHARD = os.environ.get("SHARD", "")
paths = sorted(glob.glob(f"app/src/main/assets/journey/{ONLY}/s*_photo.jpg") + glob.glob(f"app/src/main/assets/journey/{ONLY}/s*_world.jpg"))
if SHARD:
    si, sn = map(int, SHARD.split("/")); paths = paths[si::sn]
for path in paths:
    out = path[:-4] + ".bin.gz"
    if not os.environ.get("FORCE") and os.path.exists(out) and (os.environ.get("NEW_ONLY") or os.path.getmtime(out) >= os.path.getmtime(path)): continue
    gw, gh, lab, dep, tiles = analyze(Image.open(path).convert("RGB"))
    blob = struct.pack(">iiii", 0x41524E41, gw, gh, tiles) + lab.tobytes() + dep.astype(">f4").tobytes()
    with gzip.open(out, "wb", 6) as f: f.write(blob)
    top = np.bincount(lab, minlength=150).argsort()[::-1][:6]
    print("ok", path, gw, gh, tiles, "top classes", top.tolist(), "depth", float(dep.min()), float(dep.max()))
