"""Assembles frames/<char>_<row>_<col>.png into hunt_<char>.png (6 columns x 7 rows). Run: python make_hunt_sheet.py <outdir>"""
import glob
import os
import sys

from PIL import Image

out = sys.argv[1] if len(sys.argv) > 1 else "out"
frames = glob.glob(os.path.join(out, "frames", "*.png"))
for char in sorted({os.path.basename(f).split("_")[0] for f in frames}):
    mine = [f for f in frames if os.path.basename(f).split("_")[0] == char]
    cell = Image.open(mine[0]).width
    sheet = Image.new("RGBA", (6 * cell, 7 * cell), (0, 0, 0, 0))
    for f in mine:
        _, row, col = os.path.basename(f)[:-4].split("_")
        sheet.paste(Image.open(f).convert("RGBA"), (int(col) * cell, int(row) * cell))
    sheet.save(os.path.join(out, f"hunt_{char}.png"))
    print("saved", char, sheet.size)
