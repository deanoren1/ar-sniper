"""תצוגה מקדימה של צביעת הרובה (WeaponTint.kt): אותו חישוב בדיוק, כדי לכוון צבעים בלי לבנות את האפליקציה.
python3 docs/tools/weapon_tint_preview.py out.jpg"""
import sys, numpy as np
from PIL import Image
A = 'app/src/main/assets/weapon_v10/'
TINTS = {'orange': None, 'red': (354, 1.05, .95), 'green': (92, .95, .92), 'blue': (203, 1.0, 1.0), 'yellow': (48, 1.0, 1.02)}
def tint(im, t):
    a = np.asarray(im.convert('RGBA')).astype(np.float32)
    if t is None: return im.convert('RGBA')
    r, g, b = a[..., 0], a[..., 1], a[..., 2]; mx = np.maximum(np.maximum(r, g), b); mn = np.minimum(np.minimum(r, g), b); d = mx - mn
    hue = np.where((mx == r) & (d > 0), 60 * (g - b) / np.maximum(d, 1), 999); sat = d / np.maximum(mx, 1)
    w = np.clip((sat - .30) / .25, 0, 1) * ((hue > -12) & (hue < 52)) * np.clip((52 - hue) / 8, 0, 1)
    H, ks, kv = t; s = np.clip(sat * ks, 0, 1); v = np.minimum(mx * kv, 255); h = (H + (np.clip(hue, 0, 45) - 22) * .35) % 360
    def ch(n):
        k = (n + h / 60) % 6; return v - v * s * np.clip(np.minimum(k, 4 - k), 0, 1)
    for i, n in enumerate((5, 3, 1)): a[..., i] = a[..., i] * (1 - w) + ch(n) * w
    return Image.fromarray(a.round().astype(np.uint8), 'RGBA')
if __name__ == '__main__':
    F = ['c10_r3', 'c03_r4', 'c17_r3', 'reload_06']; W, HH = 420, 300
    S = Image.new('RGB', (W * len(F), HH * len(TINTS)), (90, 110, 130))
    for y, t in enumerate(TINTS.values()):
        for x, f in enumerate(F):
            i = tint(Image.open(A + f + '.webp'), t); i.thumbnail((W, HH)); S.paste(i, (x * W, y * HH), i)
    S.save(sys.argv[1], quality=92)
