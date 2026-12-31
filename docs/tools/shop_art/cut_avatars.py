# Dean's avatar sheet (1536x1024, 4x3 framed tiles) -> avatar_01..12.webp: the inside of each frame, without the frame line
import sys
from PIL import Image
s = Image.open(sys.argv[1]).convert('RGB')
X = [21, 403, 784, 1163]; Y = [15, 353, 691]; W, H = 353, 309
for i in range(12):
    x, y = X[i % 4], Y[i // 4]
    s.crop((x, y, x + W, y + H)).save(f'{sys.argv[2]}/avatar_{i + 1:02d}.webp', quality=95, method=6)
