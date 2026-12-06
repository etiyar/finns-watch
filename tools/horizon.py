#!/usr/bin/env python3
"""FW Horizon: LS05 kadranı. Alt yarıda havaya göre değişen ufuk sahnesi (tür 20, 16 kare),
üstte FW tek çizgi rakamlar. meridian.py yardımcılarını kullanır (aynı klasörde).

Hava sahnesinin karesi = saatin hava kodu (0 bilinmiyor, 1-12 gündüz, 13-15 gece).
Dosya saatin sınırının altında tutulur (FaceFile.MAX_SIZE = 1.048.576 bayt).
Gerekenler: Python 3, Pillow, numpy, Inter yazı tipi (/usr/share/fonts/opentype/inter/).
Kullanım: python3 tools/horizon.py CIKTI_KLASORU  (kadran dosyası repoya girmez)"""
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from meridian import (S, C, CHARSET, DAYS, MONTHS, Sprite, mask_canvas, down, encode, decode, text_cells,
                      digit_cell, font, write, rgb_to565, pack)

K = 8
SC_Y, SC_H = 136, 92           # sahnenin ekrandaki yeri (dosya sınırı için 92 satır)
HZ = 56                        # ufuk (sahne içi), ekranda y=192
GROUND = (0, 0, 0)             # tüm sahnelerde aynı, kadran zeminiyle aynı
INK = (236, 239, 241)
SOFT = (200, 205, 210)
GREY = (130, 137, 145)
DIMT = (58, 63, 70)
TIME_Y = 94                    # saat rakamlarının ortası
FACE_ID = 0xF120
# Cihazda 1,13 MB reddedildi, 1,02 MB kabul edildi. Sahne bu yüzden kırpılır: üstteki siyaha karışan 8 satır, zeminin altı ve iki yandaki 4 px daire dışı.
CROP_T, CROP_B, CROP_L, CROP_R = 8, 82, 4, 236
LIMIT = 1_048_576

# ---------- FW tek çizgi rakamlar ----------
# Merkez çizgisi kutusu W x H; her rakamda bilerek bırakılmış küçük bir kesik var.
W, H = 24.0, 40.0


def glyph(d, ch, ox, oy, sw, s=1.0):
    """d: K ölçekli çizim; (ox, oy) merkez çizgisi kutusunun sol üstü; sw çizgi kalınlığı (px)."""
    def P(x, y):
        return ((ox + x * s) * K, (oy + y * s) * K)

    def cap(x, y):
        r = sw / 2
        cx, cy = ox + x * s, oy + y * s
        d.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), fill=255)

    def line(a, b):
        d.line([P(*a), P(*b)], fill=255, width=max(1, int(round(sw * K))))
        cap(*a); cap(*b)

    def arc(cx, cy, r, a0, a1):
        """Saat yönünde a0'dan a1'e (derece, 0 = sağ). Uçlar yuvarlak."""
        rr = r * s
        X, Y = ox + cx * s, oy + cy * s
        box = ((X - rr) * K, (Y - rr) * K, (X + rr) * K, (Y + rr) * K)
        # PIL yayı çizgi kalınlığını içe doğru verir; merkez çizgisi için kutuyu yarım kalınlık büyüt.
        h = sw / 2 * K
        d.arc((box[0] - h, box[1] - h, box[2] + h, box[3] + h), a0, a1, fill=255, width=max(1, int(round(sw * K))))
        for a in (a0, a1):
            t = math.radians(a)
            cap(cx + r * math.cos(t), cy + r * math.sin(t))

    r = W / 2
    if ch == "0":
        arc(r, r, r, 180, 292)
        arc(r, r, r, 334, 360)
        line((0, r), (0, H - r)); line((W, r), (W, H - r))
        arc(r, H - r, r, 0, 180)
    elif ch == "1":
        line((r + 1, 0), (r + 1, H))
        line((r - 6.5, 6.5), (r - 2.2, 2.2))
    elif ch == "2":
        arc(r, r, r, 175, 390)
        a = math.radians(30)
        line((r + r * math.cos(a), r + r * math.sin(a)), (1.6, H - 2.6))
        line((0, H), (W, H))
    elif ch == "3":
        arc(r, 9.8, 9.8, 205, 440)
        arc(r, 29.2, 10.8, 284, 520)
    elif ch == "4":
        line((15.5, 0), (0, 27.5))
        line((0, 27.5), (W, 27.5))
        line((17.5, 17), (17.5, H))
    elif ch == "5":
        line((W - 1, 0), (2.4, 0))
        line((2.4, 0), (1.6, 15.2))
        arc(r, 27.6, 12.4, 233, 512)
    elif ch == "6":
        arc(r, H - r, r, 0, 360)
        line((18.5, 0), (2.4, 23.2))
    elif ch == "7":
        line((0, 0), (21.2, 0))
        line((W, 2.6), (7, H))
    elif ch == "8":
        arc(r, 9.4, 9.4, 0, 360)
        arc(r, 29.0, 11.0, 0, 360)
    elif ch == "9":
        arc(r, r, r, 0, 360)
        line((W - 2.4, 16.8), (5.5, H))
    elif ch == "-":
        line((2, H / 2), (W - 2, H / 2))


def mono_cells(sw, color, cell_w, cell_h, pad_top):
    frames = []
    for ch in CHARSET:
        m, d = mask_canvas(cell_w, cell_h)
        glyph(d, ch, (cell_w - W) / 2, pad_top, sw)
        frames.append(encode([(down(m), color)], cell_w, cell_h))
    return frames


# ---------- Sahneler ----------

def mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def sky(arr, top_col, hz_col, start=0.0):
    """Üstte saf siyahtan ufuk rengine dikey geçiş (ilk satırlar kadran zeminine bağlanır)."""
    for y in range(HZ * K):
        t = y / (HZ * K)
        t = max(0.0, (t - start) / (1 - start))
        f = min(1.0, max(0.0, (y - CROP_T * K) / (18 * K)))
        f = f * f * (3 - 2 * f)
        c = mix((0, 0, 0), mix(top_col, hz_col, t ** 1.4), f)
        arr[y, :, :] = c


def ground(arr, hz_col):
    arr[HZ * K:, :, :] = GROUND
    # ufuk çizgisi: ince, ufuk renginin açığı
    hl = mix(hz_col, (255, 255, 255), 0.18)
    arr[HZ * K - K // 2:HZ * K + K // 2, :, :] = hl


def glow(arr, cx, cy, r, col, strength=1.0, below=False):
    yy, xx = np.mgrid[0:arr.shape[0], 0:arr.shape[1]]
    dist = np.sqrt((xx - cx * K) ** 2 + (yy - cy * K) ** 2) / (r * K)
    g = np.clip(1 - dist, 0, 1) ** 2 * strength
    if not below:
        g[HZ * K:, :] = 0
    for i in range(3):
        arr[:, :, i] = arr[:, :, i] + (col[i] - arr[:, :, i]) * g


def paste_mask(arr, mask, col, alpha=1.0):
    m = np.asarray(mask, dtype=np.float32) / 255 * alpha
    for i in range(3):
        arr[:, :, i] = arr[:, :, i] * (1 - m) + col[i] * m


def big_mask():
    return mask_canvas(S, SC_H)


def sun_disc(arr, cx, r, col):
    m, d = big_mask()
    d.ellipse(((cx - r) * K, (HZ - r) * K, (cx + r) * K, (HZ + r) * K), fill=255)
    m = np.asarray(m).copy()
    m[HZ * K:, :] = 0  # yarısı ufkun altında
    paste_mask(arr, Image.fromarray(m), col)


def moon(arr, cx, cy, r, col):
    m, d = big_mask()
    d.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), fill=255)
    d.ellipse(((cx - r + r * 0.62) * K, (cy - r - r * 0.28) * K, (cx + r + r * 0.62) * K, (cy + r - r * 0.28) * K), fill=0)
    paste_mask(arr, m, col)


def stars(arr, pts, col):
    m, d = big_mask()
    for x, y, r in pts:
        d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), fill=255)
    paste_mask(arr, m, col)


def band(arr, x0, x1, y, h, col, edge=None, alpha=1.0):
    """Yatay, uçları yuvarlak bulut şeridi; isteğe bağlı üst kenar ışığı."""
    m, d = big_mask()
    d.rounded_rectangle((x0 * K, (y - h / 2) * K, x1 * K, (y + h / 2) * K), radius=int(h / 2 * K), fill=255)
    paste_mask(arr, m, col, alpha)
    if edge:
        e, de = big_mask()
        de.rounded_rectangle((x0 * K, (y - h / 2) * K, x1 * K, (y + h / 2) * K), radius=int(h / 2 * K), fill=255)
        e2 = Image.fromarray(np.asarray(e))
        e2 = e2.transform(e2.size, Image.AFFINE, (1, 0, 0, 0, 1, int(1.2 * K)))  # aşağı kaydırılmış kopya
        top = np.clip(np.asarray(e, np.int16) - np.asarray(e2, np.int16), 0, 255).astype(np.uint8)
        paste_mask(arr, Image.fromarray(top), edge, 0.9)


def cloud(arr, cx, cy, w, h, col, edge, seed=0, alpha=1.0):
    """Yumuşak kenarlı, birkaç elipsten oluşan yatay bulut; üst kenarı hafif aydınlık."""
    rnd = random.Random(seed)
    m, d = big_mask()
    n = max(3, int(w / 14))
    for i in range(n):
        t = i / (n - 1)
        x = cx - w / 2 + t * w
        bump = math.sin(t * math.pi) * h * rnd.uniform(0.75, 1.1)
        ew = w / n * rnd.uniform(1.3, 1.9)
        d.ellipse(((x - ew / 2) * K, (cy - bump * 0.55) * K, (x + ew / 2) * K, (cy + h * 0.45) * K), fill=255)
    d.rounded_rectangle(((cx - w / 2) * K, (cy - h * 0.1) * K, (cx + w / 2) * K, (cy + h * 0.45) * K),
                        radius=int(h * 0.27 * K), fill=255)
    soft = m.filter(ImageFilter.GaussianBlur(0.7 * K))
    a = np.asarray(soft, np.float32) / 255
    # dikey ton: üst kenar açık, alt koyu
    yy = np.arange(a.shape[0], dtype=np.float32)[:, None] / K
    tone = np.clip((yy - (cy - h * 0.7)) / (h * 1.1), 0, 1)
    sh = np.asarray(m.transform(m.size, Image.AFFINE, (1, 0, 0, 0, 1, int(-1.4 * K))).filter(ImageFilter.GaussianBlur(0.6 * K)), np.float32) / 255
    rim = np.clip(a - sh, 0, 1)
    for i in range(3):
        c = edge[i] + (col[i] - edge[i]) * tone
        arr[:, :, i] = arr[:, :, i] * (1 - a * alpha) + c * a * alpha
        arr[:, :, i] = arr[:, :, i] * (1 - rim * 0.5) + edge[i] * rim * 0.5


def rain(arr, n, length, col, slant=0.32, seed=1, x0=0, x1=S, y0=8, y1=HZ - 2, width=1.0, alpha=1.0):
    rnd = random.Random(seed)
    m, d = big_mask()
    for _ in range(n):
        x = rnd.uniform(x0, x1)
        y = rnd.uniform(y0, y1 - length)
        L = length * rnd.uniform(0.7, 1.15)
        d.line((x * K, y * K, (x - L * slant) * K, (y + L) * K), fill=255, width=int(width * K))
    paste_mask(arr, m, col, alpha)


def flakes(arr, n, col, seed=2, y0=10, y1=HZ - 3):
    rnd = random.Random(seed)
    pts = [(rnd.uniform(20, 220), rnd.uniform(y0, y1), rnd.choice((0.8, 1.0, 1.3, 1.6))) for _ in range(n)]
    stars(arr, pts, col)


def streaks(arr, col, seed=3):
    rnd = random.Random(seed)
    m, d = big_mask()
    for i in range(9):
        y = 16 + i * 5 + rnd.uniform(-1.5, 1.5)
        x = rnd.uniform(10, 120)
        L = rnd.uniform(40, 90)
        d.line((x * K, y * K, (x + L) * K, (y - L * 0.04) * K), fill=255, width=int(1.0 * K))
    paste_mask(arr, m, col, 0.85)


def bolt(arr, col):
    m, d = big_mask()
    pts = [(96, 18), (88, 36), (95, 36), (86, 56)]
    d.line([(x * K, y * K) for x, y in pts], fill=255, width=int(1.3 * K), joint="curve")
    paste_mask(arr, m, col)


def haze(arr, col, warm=False, seed=4):
    m, d = big_mask()
    for y, h, a in ((20, 5, 0.35), (31, 6, 0.5), (42, 7, 0.65), (52, 8, 0.85)):
        d.rounded_rectangle((-20 * K, (y - h / 2) * K, 260 * K, (y + h / 2) * K), radius=int(h / 2 * K), fill=int(255 * a))
    paste_mask(arr, m.filter(ImageFilter.GaussianBlur(1.8 * K)), col)
    if warm:
        rnd = random.Random(seed)
        pts = [(rnd.uniform(10, 230), rnd.uniform(14, HZ - 4), 0.7) for _ in range(40)]
        stars(arr, pts, mix(col, (255, 220, 170), 0.35))


# Renkler TFT'de belirgin biçimde parlak ve doygun çıkıyor (zeytin yeşili sarı göründü); değerler bilerek koyu.
SUN = (214, 128, 58)
SUN_GLOW = (120, 62, 26)
DAY_TOP = (16, 22, 34)
CLOUD = (44, 50, 60)
CLOUD_EDGE = (92, 100, 112)
RAIN = (112, 132, 156)
NIGHT_TOP = (4, 8, 22)
NIGHT_HZ = (14, 24, 52)
MOON = (214, 206, 176)


def scene(kind):
    arr = np.zeros((SC_H * K, S * K, 3), dtype=np.float32)
    hz = (60, 40, 32)
    if kind == "unknown":
        hz = (30, 34, 40); sky(arr, DAY_TOP, hz)
    elif kind == "sun":
        hz = (112, 58, 28); sky(arr, DAY_TOP, hz, 0.1)
        glow(arr, 156, HZ, 70, SUN_GLOW, 0.9)
        sun_disc(arr, 156, 15, SUN)
    elif kind == "partly":
        hz = (92, 54, 32); sky(arr, DAY_TOP, hz, 0.1)
        glow(arr, 156, HZ, 60, SUN_GLOW, 0.7)
        sun_disc(arr, 156, 14, SUN)
        cloud(arr, 124, 52, 58, 7, CLOUD, CLOUD_EDGE, 1)
        cloud(arr, 70, 30, 58, 8, CLOUD, CLOUD_EDGE, 2)
    elif kind == "cloudy":
        hz = (46, 52, 62); sky(arr, (20, 24, 30), hz)
        cloud(arr, 82, 26, 96, 11, (40, 45, 54), (72, 78, 88), 3)
        cloud(arr, 170, 37, 110, 12, (48, 54, 64), (84, 90, 100), 4)
        cloud(arr, 80, 48, 130, 12, (56, 62, 72), (92, 98, 108), 5)
    elif kind == "showers":
        hz = (66, 52, 44); sky(arr, (18, 22, 30), hz, 0.1)
        glow(arr, 170, HZ, 46, (90, 54, 30), 0.6)
        sun_disc(arr, 170, 11, (170, 104, 52))
        cloud(arr, 124, 26, 110, 12, CLOUD, CLOUD_EDGE, 6)
        rain(arr, 16, 12, RAIN, x0=80, x1=180, y0=33, seed=5)
    elif kind == "thunder":
        hz = (40, 36, 56); sky(arr, (14, 12, 24), hz)
        cloud(arr, 120, 18, 170, 13, (36, 32, 48), (70, 64, 88), 7)
        rain(arr, 26, 13, (100, 108, 140), y0=28, seed=6)
        bolt(arr, (236, 232, 210))
    elif kind == "sleet":
        hz = (42, 52, 64); sky(arr, (16, 20, 28), hz)
        rain(arr, 18, 10, RAIN, seed=7, y0=12)
        flakes(arr, 18, (200, 210, 222), seed=8)
    elif kind == "drizzle":
        hz = (40, 52, 64); sky(arr, (16, 20, 28), hz)
        cloud(arr, 120, 18, 200, 12, (36, 42, 52), (64, 72, 84), 8)
        rain(arr, 30, 5, RAIN, slant=0.18, seed=9, y0=28, alpha=0.8)
    elif kind == "rain":
        hz = (32, 44, 58); sky(arr, (12, 16, 24), hz)
        rain(arr, 70, 18, RAIN, seed=10, y0=4, alpha=0.9)
    elif kind == "snow":
        hz = (58, 66, 80); sky(arr, (20, 24, 32), hz)
        flakes(arr, 46, (210, 216, 226), seed=11)
    elif kind == "dust":
        hz = (96, 66, 38); sky(arr, (26, 20, 14), hz)
        haze(arr, (110, 80, 50), warm=True)
    elif kind == "haze":
        hz = (66, 70, 76); sky(arr, (22, 24, 28), hz)
        haze(arr, (84, 88, 94))
    elif kind == "storm":
        hz = (40, 50, 64); sky(arr, (14, 18, 26), hz)
        streaks(arr, (120, 136, 158))
    elif kind == "moon":
        hz = NIGHT_HZ; sky(arr, NIGHT_TOP, hz)
        stars(arr, [(46, 20, 0.8), (78, 34, 0.6), (196, 18, 0.7), (172, 44, 0.6), (120, 14, 0.5), (212, 38, 0.8)],
              (190, 196, 210))
        moon(arr, 152, 26, 10, MOON)
    elif kind == "partly_night":
        hz = NIGHT_HZ; sky(arr, NIGHT_TOP, hz)
        stars(arr, [(46, 20, 0.8), (196, 18, 0.7), (212, 40, 0.8)], (190, 196, 210))
        moon(arr, 152, 26, 10, MOON)
        cloud(arr, 166, 36, 70, 10, (22, 28, 46), (56, 64, 90), 9)
        cloud(arr, 78, 46, 70, 9, (20, 26, 42), (48, 56, 80), 10)
    elif kind == "showers_night":
        hz = NIGHT_HZ; sky(arr, NIGHT_TOP, hz)
        cloud(arr, 120, 20, 160, 12, (24, 30, 48), (56, 64, 90), 11)
        rain(arr, 40, 14, (90, 108, 140), seed=12, y0=30)
    # Üst kenarda her şey (yağmur, yıldız, bulut) kadranın siyahına yumuşakça karışsın.
    y = np.arange(arr.shape[0], dtype=np.float32) / K
    f = np.clip((y - CROP_T) / 14.0, 0, 1)
    arr *= (f * f * (3 - 2 * f))[:, None, None]
    ground(arr, hz)
    return arr


def ticks_overlay(arr, y_off, r_out=117.0):
    """Kadranın dış çizgilerini sahnenin üstüne de çizer (halka kesintisiz görünsün)."""
    mi, dmi = big_mask()
    ma, dma = big_mask()
    for i in range(60):
        a = math.radians(i * 6 - 90)
        major = i % 5 == 0
        ln, w = (7.5, 2.0) if major else (4.0, 1.25)
        x1, y1 = C + r_out * math.cos(a), C + r_out * math.sin(a) - y_off
        x2, y2 = C + (r_out - ln) * math.cos(a), C + (r_out - ln) * math.sin(a) - y_off
        (dma if major else dmi).line((x1 * K, y1 * K, x2 * K, y2 * K), fill=255, width=int(w * K))
    paste_mask(arr, mi, (150, 156, 164), 0.35)
    paste_mask(arr, ma, (220, 224, 228), 0.75)


def degree(arr, x, y):
    m, d = big_mask()
    d.ellipse((x * K, y * K, (x + 4.4) * K, (y + 4.4) * K), outline=255, width=int(1.3 * K))
    paste_mask(arr, m, SOFT)


BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]], dtype=np.float32) / 16 - 0.5


def to565_dither(rgb):
    """Sıralı (Bayer) dithering ile RGB565: sabit desen, kareler arasında titreşmez."""
    h, w, _ = rgb.shape
    t = np.tile(BAYER, (h // 4 + 1, w // 4 + 1))[:h, :w]
    r = np.clip(np.floor(rgb[:, :, 0] / 8 + t + 0.5), 0, 31).astype(np.uint16)
    g = np.clip(np.floor(rgb[:, :, 1] / 4 + t + 0.5), 0, 63).astype(np.uint16)
    b = np.clip(np.floor(rgb[:, :, 2] / 8 + t + 0.5), 0, 31).astype(np.uint16)
    v = (r << 11) | (g << 5) | b
    v[v == 0] = 0x0020
    return v.astype(">u2").tobytes()


def downsample(arr):
    h, w = arr.shape[0] // K, arr.shape[1] // K
    return arr.reshape(h, K, w, K, 3).mean(axis=(1, 3))


KINDS = ["unknown", "sun", "partly", "cloudy", "showers", "thunder", "sleet", "drizzle", "rain",
         "snow", "dust", "haze", "storm", "moon", "partly_night", "showers_night"]


def build():
    sp = []
    # Saat (kalın) ve dakika (ince): FW tek çizgi rakamlar.
    cw, chh, pad = 33, 47, 3.5
    hx = int(C - 8 - 2 * cw)
    mx = int(C + 8)
    top = int(round(TIME_Y - pad - H / 2))
    sp.append(Sprite(4, cw, chh, hx, top, mono_cells(5.0, INK, cw, chh, pad)))
    sp.append(Sprite(5, cw, chh, mx, top, mono_cells(1.9, INK, cw, chh, pad)))

    # Tarih: SUN 06 DEC
    f_t = font("Inter-SemiBold.otf", 11)
    th, tb = 13, 10.5
    ncw = digit_cell(f_t)
    dw = 30
    nx = int(C - ncw)
    dy = 42
    sp.append(Sprite(15, dw, th, nx - 6 - dw, dy, text_cells(DAYS, f_t, GREY, dw, th, tb, "r", 0.9)))
    sp.append(Sprite(13, ncw, th, nx, dy, text_cells(list(CHARSET), f_t, SOFT, ncw, th, tb)))
    sp.append(Sprite(12, dw, th, nx + 2 * ncw + 6, dy, text_cells(MONTHS, f_t, GREY, dw, th, tb, "l", 0.9)))

    # Sıcaklık: zeminde, ufkun altında; zemin rengine göre yumuşatılmış.
    f_w = font("Inter-Medium.otf", 14)
    wcw = digit_cell(f_w)
    wh, wb = 16, 13.5
    wy = SC_Y + HZ + 7
    tx = int(round(C - 1.5 * wcw - 2))
    sp.append(Sprite(21, wcw, wh, tx, wy, text_cells(list(CHARSET), f_w, SOFT, wcw, wh, wb)))
    sp[-1].frames = [encode([(_mask_from(fr, wcw, wh), SOFT)], wcw, wh, bg=GROUND) for fr in
                     _masks(f_w, wcw, wh, wb)]
    deg_x = tx + 2.5 * wcw + 1.0
    deg_y = wy - SC_Y + wb - 10.6

    # Sahneler
    frames = []
    previews = []
    for k in KINDS:
        arr = scene(k)
        ticks_overlay(arr, SC_Y)
        degree(arr, deg_x, deg_y)
        small = downsample(arr)[CROP_T:CROP_B, CROP_L:CROP_R]
        frames.append(to565_dither(np.ascontiguousarray(small)))
        previews.append(small)
    sp.append(Sprite(20, CROP_R - CROP_L, CROP_B - CROP_T, CROP_L, SC_Y + CROP_T, frames))

    # Saniye: halkada küçük nokta
    m, d = mask_canvas(S, S)
    r, rr = 106.5, 2.6
    d.ellipse(((C - rr) * K, (C - r - rr) * K, (C + rr) * K, (C - r + rr) * K), fill=255)
    tip = int(round(r + rr + 1))
    sp.append(Sprite(3, S, S, 0, 0, [encode([(down(m), INK)], S, S)], bytes((tip, tip, 8))))

    # Zemin: üst yarıda çizgiler, 12 işareti, iki nokta.
    mi, dmi = mask_canvas(S, S)
    ma, dma = mask_canvas(S, S)
    for i in range(60):
        a = math.radians(i * 6 - 90)
        if i == 0:
            continue
        major = i % 5 == 0
        ln, w = (7.5, 2.0) if major else (4.0, 1.25)
        x1, y1 = C + 117 * math.cos(a), C + 117 * math.sin(a)
        x2, y2 = C + (117 - ln) * math.cos(a), C + (117 - ln) * math.sin(a)
        (dma if major else dmi).line((x1 * K, y1 * K, x2 * K, y2 * K), fill=255, width=int(w * K))
    for dx in (-2.1, 2.1):
        dma.line(((C + dx) * K, 3 * K, (C + dx) * K, 12.5 * K), fill=255, width=int(1.7 * K))
    for cy in (TIME_Y - 7.5, TIME_Y + 7.5):
        dma.ellipse(((C - 2.2) * K, (cy - 2.2) * K, (C + 2.2) * K, (cy + 2.2) * K), fill=255)
    sp.append(Sprite(17, S, S, 0, 0, [encode([(down(mi), (58, 63, 70)), (down(ma), (200, 205, 210))], S, S,
                                             transparent=False)]))
    return sp, previews


def _masks(fnt, cw, ch, base):
    from PIL import ImageDraw as D
    out = []
    for c in CHARSET:
        m, d = mask_canvas(cw, ch)
        if c == "-":
            box = d.textbbox((0, base * K), "0", font=fnt, anchor="ls")
            ym = (box[1] + box[3]) / 2
            d.rectangle((cw * K * 0.25, ym - 0.75 * K, cw * K - 0.6 * K, ym + 0.75 * K), fill=255)
        else:
            d.text((cw * K / 2, base * K), c, font=fnt, fill=255, anchor="ms", features=["tnum"])
        out.append(down(m))
    return out


def _mask_from(m, w, h):
    return m


def compose(sp, vals):
    by = {s.type: s for s in sp}
    im = decode(by[17].frames[0], S, S)
    for t in (20, 21, 15, 12, 13, 4, 5):
        s, v = by[t], vals[t]
        if isinstance(v, int):
            im.alpha_composite(decode(s.frames[v], s.w, s.h), (s.x, s.y))
        else:
            cells = {4: 2, 5: 2, 13: 2, 21: 3}[t]
            off = (cells - len(v)) * s.w / 2
            for i, c in enumerate(v):
                im.alpha_composite(decode(s.frames[CHARSET.index(c)], s.w, s.h), (int(round(s.x + off + i * s.w)), s.y))
    im.alpha_composite(decode(by[3].frames[0], S, S).rotate(-vals[3] * 6, resample=Image.NEAREST, center=(C, C)))
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, S - 1, S - 1), fill=255)
    out = Image.new("RGB", (S, S))
    out.paste(im.convert("RGB"), (0, 0), mask)
    return out


def main(outdir="out"):
    out = Path(outdir)
    out.mkdir(exist_ok=True)
    sp, _ = build()
    sample = {4: "10", 5: "08", 15: 0, 13: "06", 12: 11, 20: 2, 21: "12", 3: 36}
    pv = compose(sp, sample)
    small = Image.new("RGB", (S, S))
    k = pv.resize((173, 173), Image.LANCZOS)
    small.paste(k, (33, 33))
    data = write(FACE_ID, sp + [Sprite(10, S, S, 0, 0, [rgb_to565(small)])])
    assert len(data) <= LIMIT - 16_384, len(data)
    (out / "FW Horizon.bin").write_bytes(data)
    print("FW Horizon.bin", len(data))
    # Tüm havalar için önizleme sayfası (4x4)
    times = ["09:41", "10:08", "13:27", "16:05", "07:52", "18:30", "08:14", "12:00",
             "15:46", "11:11", "14:20", "06:58", "17:33", "23:47", "21:09", "02:16"]
    temps = ["", "24", "18", "11", "14", "16", "1", "9", "7", "-3", "29", "6", "8", "4", "5", "7"]
    sheet = Image.new("RGB", (4 * 250, 4 * 250), (0, 0, 0))
    for i in range(16):
        hh, mm = times[i].split(":")
        v = {**sample, 4: hh, 5: mm, 20: i, 21: temps[i] or "12", 3: (i * 7) % 60}
        sheet.paste(compose(sp, v), ((i % 4) * 250 + 5, (i // 4) * 250 + 5))
    sheet.save(out / "Horizon tum havalar.png")
    pv.resize((480, 480), Image.LANCZOS).save(out / "Horizon.png")


if __name__ == "__main__":
    main(*sys.argv[1:])
