"""Hand marks for an official stage: polygons (x,y as fractions of the photo) -> s<N>_objects.bin, same format as the in-game OBJ tool.
usage: mark_objects.py <s<N>_objects.bin> <polys.json> [photo.jpg preview.jpg]    polys.json: {"name": [[x,y],...], ...}"""
import sys, json, numpy as np
from PIL import Image, ImageDraw
out, polys = sys.argv[1], json.load(open(sys.argv[2]))
S = 256
b = bytes([len(polys)])
for pts in polys.values():
    im = Image.new('L', (S * 4, S * 4)); ImageDraw.Draw(im).polygon([(x * S * 4, y * S * 4) for x, y in pts], fill=255)
    a = np.asarray(im.resize((S, S), Image.BOX)).astype(float) / 255
    b += np.clip(128 + (a - 0.5) * 120, 1, 254).astype(np.uint8).tobytes()
open(out, 'wb').write(b)
if len(sys.argv) > 4:
    p = Image.open(sys.argv[3]).convert('RGB'); d = ImageDraw.Draw(p, 'RGBA')
    for n, pts in polys.items(): d.polygon([(x * p.width, y * p.height) for x, y in pts], fill=(255, 140, 0, 110), outline=(255, 255, 0, 255))
    p.save(sys.argv[4], quality=85)
