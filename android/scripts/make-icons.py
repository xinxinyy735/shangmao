"""生成 Android 图标：渐变底 + 白色日历 glyph（同 H5 图标风格）。"""
import os
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'app', 'src', 'main', 'res')

C1 = np.array([80, 116, 246], dtype=np.float64)
C2 = np.array([126, 46, 198], dtype=np.float64)


def gradient(size):
    yy, xx = np.mgrid[0:size, 0:size]
    t = ((xx * 0.45 + yy * 0.55) / (size - 1))[..., None]
    arr = (C1 * (1 - t) + C2 * t).astype('uint8')
    return Image.fromarray(arr, 'RGB').convert('RGBA')


def glyph(size):
    s = size / 1024.0
    g = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(g)
    d.rounded_rectangle([250 * s, 292 * s, 774 * s, 772 * s], radius=76 * s,
                        outline=(255, 255, 255, 255), width=int(46 * s))
    d.rounded_rectangle([366 * s, 206 * s, 416 * s, 344 * s], radius=25 * s, fill=(255, 255, 255, 255))
    d.rounded_rectangle([608 * s, 206 * s, 658 * s, 344 * s], radius=25 * s, fill=(255, 255, 255, 255))
    d.rounded_rectangle([272 * s, 400 * s, 752 * s, 446 * s], radius=23 * s, fill=(255, 255, 255, 255))
    for cx in (386, 512, 638):
        d.ellipse([(cx - 34) * s, 556 * s, (cx + 34) * s, 624 * s], fill=(255, 255, 255, 255))
    return g


def save(img, *parts):
    path = os.path.join(RES, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)
    print('ok', '/'.join(parts))


base = gradient(1024)
base = Image.alpha_composite(base, glyph(1024)).convert('RGB')

for density, px in (('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)):
    save(base.resize((px, px), Image.LANCZOS), 'mipmap-' + density, 'ic_launcher.png')

# 自适应图标前景：透明底 + 居中 glyph（占 62%，避开安全区裁切）
fg = glyph(1024)
box = fg.getbbox()
fg = fg.crop(box)
target = int(432 * 0.62)
scale = target / max(fg.width, fg.height)
fg = fg.resize((max(1, int(fg.width * scale)), max(1, int(fg.height * scale))), Image.LANCZOS)
canvas = Image.new('RGBA', (432, 432), (0, 0, 0, 0))
canvas.paste(fg, ((432 - fg.width) // 2, (432 - fg.height) // 2), fg)
save(canvas, 'drawable', 'ic_launcher_foreground.png')
