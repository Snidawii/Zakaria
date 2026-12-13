#!/usr/bin/env python3
"""يولّد أصول الهوية من أيقونة زكريا (ذهبي على أسود): logo/wordmark/launcher بنسختي الليل والنهار.
الاستعمال: python3 tools/make_brand.py SOURCE.jpg OUT_DIR   (للتوثيق؛ الملفات الناتجة موجودة في res)."""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

src, out = sys.argv[1], sys.argv[2]
im = Image.open(src).convert("RGB")
FRAME = (166, 166, 857, 857)
TEXT = (232, 432, 800, 652)


def split(img):
    """يفصل الصورة إلى (a, G): ألفا الذهب وألوانه الصافية."""
    p = np.asarray(img).astype(np.float32)
    p = np.clip(p - 10.0, 0, None)
    m = p.max(axis=2)
    a = np.clip(m / 215.0, 0, 1)
    g = p / np.maximum(a, 1e-3)[..., None]
    return a, np.clip(g, 0, 255)


def deepen(g):
    """يُغمّق الذهب ليظهر على الأبيض."""
    deep = np.array([158, 112, 24], np.float32)
    d = g * 0.70
    return d * 0.62 + deep * 0.38


def frame_mask(img):
    """قناع الإطار المستدير بملء البحر من الزوايا."""
    m = np.asarray(img).max(axis=2)
    bar = Image.fromarray(np.where(m > 48, 255, 0).astype(np.uint8))
    bar = bar.convert("L")
    flood = bar.copy()
    for pt in [(0, 0), (flood.width - 1, 0), (0, flood.height - 1), (flood.width - 1, flood.height - 1)]:
        ImageDraw.floodfill(flood, pt, 128, thresh=0)
    outside = np.asarray(flood) == 128
    alpha = np.where(outside, 0, 255).astype(np.uint8)
    am = Image.fromarray(alpha).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8))
    return np.asarray(am).astype(np.float32) / 255.0


def make_logo(img, dark):
    a, g = split(img)
    mask = frame_mask(img)
    if dark:
        rgb = np.asarray(img).astype(np.float32)
    else:
        gd = deepen(g)
        rgb = 255.0 * (1 - a[..., None]) + gd * a[..., None]
    rgba = np.dstack([np.clip(rgb, 0, 255), mask * 255]).astype(np.uint8)
    return Image.fromarray(rgba, "RGBA")


def clean_word_alpha(a):
    """يبقي خط الكلمة فقط: يحذف خلفية النقش والخطوط الرأسية الرفيعة للقوس."""
    from scipy import ndimage
    core = a > 0.30
    lab, n = ndimage.label(core, structure=np.ones((3, 3)))
    keep = np.zeros_like(core)
    for i, sl in enumerate(ndimage.find_objects(lab), start=1):
        h = sl[0].stop - sl[0].start
        w = sl[1].stop - sl[1].start
        area = (lab[sl] == i).sum()
        if area < 40:
            continue
        if w <= 9 and h >= 90:  # خط رأسي رفيع
            continue
        if w <= 12 and h >= 25 and sl[0].start > a.shape[0] * 0.6:  # بقايا خطوط القوس أسفل الكلمة
            continue
        if sl[0].start <= 1 and w < 120:  # بقايا الهلال أعلى القص
            continue
        keep[sl] |= lab[sl] == i
    keep = ndimage.binary_dilation(keep, iterations=3)
    return a * keep


def make_word(img, dark):
    a, g = split(img)
    col = g if dark else deepen(g)
    a = clean_word_alpha(a)
    alpha = np.clip((a - 0.12) / 0.88, 0, 1)
    rgba = np.dstack([np.clip(col, 0, 255), alpha * 255]).astype(np.uint8)
    im2 = Image.fromarray(rgba, "RGBA")
    box = im2.getbbox()
    return im2.crop(box)


frame = im.crop(FRAME)
text = im.crop(TEXT)
logo_d = make_logo(frame, True)
logo_l = make_logo(frame, False)
word_d = make_word(text, True)
word_l = make_word(text, False)
for n, x in (("logo_dark", logo_d), ("logo_light", logo_l), ("word_dark", word_d), ("word_light", word_l)):
    x.save("%s/%s.png" % (out, n))
print(logo_d.size, word_d.size)


# ---------- أصول إضافية للتطبيق ----------
def lattice(w, h, dark):
    """خلفية نقش إسلامي هندسي خافتة (مربعان متداخلان في شبكة)."""
    S = 2
    base = (10, 10, 10) if dark else (255, 255, 255)
    img = Image.new("RGB", (w * S, h * S), base)
    ov = Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    col = (212, 175, 55, 22) if dark else (166, 124, 26, 20)
    step = 150 * S
    r = 52 * S
    import math
    for gy in range(-1, h * S // step + 2):
        for gx in range(-1, w * S // step + 2):
            cx = gx * step + (step // 2 if gy % 2 else 0)
            cy = gy * step * 0.866
            for rot in (0, 45):
                pts = []
                for k in range(4):
                    ang = math.radians(rot + 90 * k + 45)
                    pts.append((cx + r * math.cos(ang) * 1.414, cy + r * math.sin(ang) * 1.414))
                d.polygon(pts, outline=col, width=2 * S)
    img.paste(ov, (0, 0), ov)
    # تعتيم تدريجي نحو الأسفل ليبقى المحتوى مقروءًا
    fade = Image.new("L", (1, h * S))
    for y in range(h * S):
        fade.putpixel((0, y), int(255 * (0.0 + 0.55 * (y / (h * S)))))
    fade = fade.resize((w * S, h * S))
    solid = Image.new("RGB", (w * S, h * S), base)
    img = Image.composite(solid, img, fade)
    return img.resize((w, h), Image.LANCZOS)


def launcher_fg(logo, canvas=648, art=360):
    c = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    a = logo.resize((art, art), Image.LANCZOS)
    o = (canvas - art) // 2
    c.paste(a, (o, o), a)
    return c


def mono(logo_d, canvas=648, art=360):
    a, _ = split(logo_d.convert("RGB"))
    m = np.asarray(logo_d)[..., 3] / 255.0
    al = np.clip(a * m, 0, 1)
    rgba = np.dstack([np.zeros_like(al), np.zeros_like(al), np.zeros_like(al), al * 255]).astype(np.uint8)
    return launcher_fg(Image.fromarray(rgba, "RGBA"), canvas, art)


if len(sys.argv) > 3:
    res = sys.argv[3]
    import os
    os.makedirs(res + "/drawable-nodpi", exist_ok=True)
    os.makedirs(res + "/drawable-night-nodpi", exist_ok=True)
    logo_l.resize((600, 600), Image.LANCZOS).save(res + "/drawable-nodpi/logo.png", optimize=True)
    logo_d.resize((600, 600), Image.LANCZOS).save(res + "/drawable-night-nodpi/logo.png", optimize=True)
    word_l.save(res + "/drawable-nodpi/wordmark.png", optimize=True)
    word_d.save(res + "/drawable-night-nodpi/wordmark.png", optimize=True)
    lattice(1080, 2400, False).save(res + "/drawable-nodpi/bg_main.jpg", quality=88)
    lattice(1080, 2400, True).save(res + "/drawable-night-nodpi/bg_main.jpg", quality=88)
    launcher_fg(logo_d).save(res + "/drawable-nodpi/ic_launcher_fg_dark.png", optimize=True)
    launcher_fg(logo_l).save(res + "/drawable-nodpi/ic_launcher_fg_light.png", optimize=True)
    mono(logo_d).save(res + "/drawable-nodpi/ic_launcher_mono.png", optimize=True)
    # صورة 512 للمتجر
    logo_d.resize((512, 512), Image.LANCZOS).save(out + "/store_icon_512.png")
