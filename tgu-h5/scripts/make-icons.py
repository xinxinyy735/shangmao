"""生成 PWA 图标（无外部依赖，只用 Pillow + numpy）。"""
import os
import numpy as np
from PIL import Image, ImageDraw

W = 1024
out = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'assets')
os.makedirs(out, exist_ok=True)

# 斜向渐变 #5074F6 -> #7E2EC6
yy, xx = np.mgrid[0:W, 0:W]
t = ((xx * 0.45 + yy * 0.55) / (W - 1))[..., None]
c1 = np.array([80, 116, 246], dtype=np.float64)
c2 = np.array([126, 46, 198], dtype=np.float64)
arr = (c1 * (1 - t) + c2 * t).astype(np.uint8)
img = Image.fromarray(arr, 'RGB').convert('RGBA')

# 白色日历
g = Image.new('RGBA', (W, W), (0, 0, 0, 0))
d = ImageDraw.Draw(g)
d.rounded_rectangle([250, 292, 774, 772], radius=76, outline=(255, 255, 255, 255), width=46)
d.rounded_rectangle([366, 206, 416, 344], radius=25, fill=(255, 255, 255, 255))
d.rounded_rectangle([608, 206, 658, 344], radius=25, fill=(255, 255, 255, 255))
d.rounded_rectangle([272, 400, 752, 446], radius=23, fill=(255, 255, 255, 255))
for cx in (386, 512, 638):
    d.ellipse([cx - 34, 556, cx + 34, 624], fill=(255, 255, 255, 255))

img = Image.alpha_composite(img, g).convert('RGB')

for size, name in ((512, 'icon-512.png'), (192, 'icon-192.png'), (180, 'icon-180.png')):
    img.resize((size, size), Image.LANCZOS).save(os.path.join(out, name), optimize=True)
    print('ok assets/' + name)
