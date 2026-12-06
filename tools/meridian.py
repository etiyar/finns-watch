#!/usr/bin/env python3
"""FW Meridian: LS05 dijital kadran (240x240, RGB565). Dosyayı FaceWriter biçiminde sıfırdan yazar.
horizon.py bu dosyanın yardımcılarını (kodlama, hücreler, dosya yazıcı) kullanır."""
import math
import struct
import sys
import zlib
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

S, K = 240, 8
C = S / 2
FD = "/usr/share/fonts/opentype/inter/"
CHARSET = "-,/0123456789:"
DAYS = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]
MONTHS = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"]

WHITE = (242, 244, 245)
SOFT = (214, 218, 222)
GREY = (142, 149, 157)
TICK = (168, 175, 183)
MINOR = (64, 70, 78)
BATT = (96, 103, 111)
LOW = (224, 86, 72)

THEMES = {
    "FW Meridian Amber": dict(id=0xF110, accent=(255, 170, 60)),
    "FW Meridian Sage": dict(id=0xF111, accent=(120, 220, 120)),
}


def font(name, px):
    return ImageFont.truetype(FD + name, px * K, layout_engine=ImageFont.Layout.RAQM)


def mask_canvas(w, h):
    m = Image.new("L", (w * K, h * K), 0)
    return m, ImageDraw.Draw(m)


def down(m):
    return m.resize((m.width // K, m.height // K), Image.BOX)


def pack(r, g, b):
    v = ((r & 0xF8) << 8) | ((g & 0xFC) << 3) | (b >> 3)
    return v or 0x0020


def encode(layers, w, h, bg=(0, 0, 0), transparent=True):
    """layers: [(maske L, renk)], sırayla üst üste. Kapsama yoksa 0x0000 (saydam)."""
    px = [list(bg) for _ in range(w * h)]
    cov = [0.0] * (w * h)
    for m, col in layers:
        d = m.get_flattened_data()
        for i, a in enumerate(d):
            if a:
                t = a / 255
                p = px[i]
                px[i] = [col[0] * t + p[0] * (1 - t), col[1] * t + p[1] * (1 - t), col[2] * t + p[2] * (1 - t)]
                cov[i] = max(cov[i], t)
    out = bytearray()
    for i, p in enumerate(px):
        if transparent and cov[i] < 0.06:
            v = 0
        else:
            v = pack(*(int(round(c)) for c in p))
        out += bytes(((v >> 8) & 0xFF, v & 0xFF))
    return bytes(out)


def decode(data, w, h, off=0):
    im = Image.new("RGBA", (w, h))
    vals = []
    for i in range(off, off + w * h * 2, 2):
        v = data[i] << 8 | data[i + 1]
        if v == 0:
            vals.append((0, 0, 0, 0))
        else:
            vals.append((((v >> 11) & 31) * 255 // 31, ((v >> 5) & 63) * 255 // 63, (v & 31) * 255 // 31, 255))
    im.putdata(vals)
    return im


class Sprite:
    def __init__(self, type_, w, h, x, y, frames, tail=b"\0\0\0"):
        self.type, self.w, self.h, self.x, self.y = type_, w, h, x, y
        self.frames = frames  # liste: her biri bytes
        self.tail = tail

    @property
    def data(self):
        return b"".join(self.frames)


# ---------- Metin hücreleri ----------

def text_cells(texts, fnt, color, cell_w, cell_h, baseline, align="m", track=0.0):
    """Her metin bir kare; hücre içinde hizalı, ortak taban çizgisi."""
    frames = []
    for t in texts:
        m, d = mask_canvas(cell_w, cell_h)
        if t == "-":
            # Eksi: hücreyi dolduran, sağa yaslı çizgi (rakama yakın durur).
            box = d.textbbox((0, baseline * K), "0", font=fnt, anchor="ls")
            ym = (box[1] + box[3]) / 2
            sw = max(K * 1.4, (box[3] - box[1]) * 0.085)
            d.rectangle((cell_w * K * 0.25, ym - sw / 2, cell_w * K - K * 0.6, ym + sw / 2), fill=255)
            frames.append(encode([(down(m), color)], cell_w, cell_h))
            continue
        widths = [d.textlength(ch, font=fnt, features=["tnum"]) for ch in t]
        total = sum(widths) + track * K * (len(t) - 1)
        x = {"l": 0, "m": (cell_w * K - total) / 2, "r": cell_w * K - total}[align]
        for ch, wd in zip(t, widths):
            d.text((x, baseline * K), ch, font=fnt, fill=255, anchor="ls", features=["tnum"])
            x += wd + track * K
        frames.append(encode([(down(m), color)], cell_w, cell_h))
    return frames


def digit_cell(fnt):
    d = ImageDraw.Draw(Image.new("L", (1, 1)))
    w = max(d.textlength(ch, font=fnt, features=["tnum"]) for ch in "0123456789")
    return math.ceil(w / K)


# ---------- Simgeler (24x24, 1,7 px çizgi) ----------

def icon_canvas(n=24):
    m, d = mask_canvas(n, n)
    return m, d


def L(d, pts, w=1.7):
    d.line([(x * K, y * K) for x, y in pts], fill=255, width=int(w * K), joint="curve")
    for x, y in (pts[0], pts[-1]):
        r = w / 2
        d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), fill=255)


def ring(d, cx, cy, r, w=1.7):
    d.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), outline=255, width=int(w * K))


def disc(d, cx, cy, r):
    d.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), fill=255)


def sun(d, cx, cy, r=4.2, ray=(6.6, 9.0), angles=range(0, 360, 45)):
    ring(d, cx, cy, r)
    for deg in angles:
        a = math.radians(deg)
        L(d, [(cx + ray[0] * math.cos(a), cy + ray[0] * math.sin(a)), (cx + ray[1] * math.cos(a), cy + ray[1] * math.sin(a))], 1.5)


def moon(d, cx, cy, r=6.5):
    m2, d2 = mask_canvas(24, 24)
    d2.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), outline=255, width=int(1.7 * K))
    return m2


def cloud(d, x0, y0, s=1.0, erase_bg=None):
    """Çizgi bulut: taban çizgisi + iki yay. (x0,y0) sol alt."""
    w = 15 * s
    pts_base = [(x0 + 2.6 * s, y0), (x0 + w, y0)]
    # sağ küçük tümsek ve sol küçük tümsek, ortada büyük
    big = (x0 + 8.0 * s, y0 - 5.2 * s, 4.6 * s)
    left = (x0 + 3.0 * s, y0 - 2.6 * s, 2.6 * s)
    right = (x0 + w - 1.2 * s, y0 - 2.9 * s, 2.9 * s)
    return pts_base, [left, big, right]


def draw_cloud(m, d, x0, y0, s=1.0, under=None):
    base, bumps = cloud(d, x0, y0, s)
    # Dolu bulut şekli, sonra içini boşalt: temiz dış çizgi.
    sh, sd = mask_canvas(24, 24)
    for cx, cy, r in bumps:
        sd.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), fill=255)
    sd.rectangle(((bumps[0][0]) * K, (y0 - bumps[0][2]) * K, bumps[2][0] * K, (y0 + bumps[2][2] - bumps[2][2]) * K), fill=255)
    sd.rounded_rectangle(((bumps[0][0] - bumps[0][2]) * K, (y0 - 3.2 * s) * K, (bumps[2][0] + bumps[2][2]) * K, (y0) * K),
                         radius=int(2.6 * s * K), fill=255)
    inner = sh.filter(__import__("PIL.ImageFilter", fromlist=["MinFilter"]).MinFilter(int(1.7 * K) * 2 + 1))
    from PIL import ImageChops
    outline = ImageChops.subtract(sh, inner)
    if under is not None:  # bulutun arkasında kalanı sil (güneş/ay)
        from PIL import ImageChops as IC
        m.paste(IC.subtract(m, sh))
    m.paste(ImageChops.lighter(m, outline))


def drops(d, xs, y, n=1, ln=3.2, slant=1.2):
    for x in xs:
        L(d, [(x, y), (x - slant, y + ln)], 1.6)


def flakes(d, xs, y):
    for x in xs:
        disc(d, x, y + 1.6, 1.3)


def weather_frame(kind):
    m, d = icon_canvas()
    if kind == "sun":
        sun(d, 12, 12)
    elif kind == "moon":
        m = moon_crescent(12, 12)
    elif kind in ("partly", "partly_night"):
        if kind == "partly":
            sun(d, 9.5, 9.5, r=3.6, ray=(5.8, 7.6), angles=(180, 225, 270))
        else:
            m = moon_crescent(9.5, 9, 4.8)
            d = ImageDraw.Draw(m)
        draw_cloud(m, d, 6, 19.5, 1.05, under=True)
    elif kind == "cloudy":
        draw_cloud(m, d, 3.5, 17.5, 1.2)
    elif kind in ("showers", "showers_night"):
        if kind == "showers":
            sun(d, 9, 7.5, r=3.2, ray=(5.2, 6.9), angles=(180, 225, 270))
        else:
            m = moon_crescent(8.5, 7.5, 4.3)
            d = ImageDraw.Draw(m)
        draw_cloud(m, d, 5, 15.5, 1.0, under=True)
        drops(d, [10, 14.5], 18.5)
    elif kind == "drizzle":
        draw_cloud(m, d, 3.5, 13.5, 1.2)
        drops(d, [8, 12.5, 17], 17.5, ln=2.0, slant=0.7)
    elif kind == "rain":
        draw_cloud(m, d, 3.5, 13.5, 1.2)
        drops(d, [8.5, 13, 17.5], 16.8, ln=4.6, slant=1.6)
    elif kind == "thunder":
        draw_cloud(m, d, 3.5, 13.5, 1.2)
        L(d, [(13.6, 15.2), (10.6, 19.0), (13.6, 19.0), (11.0, 22.6)], 1.6)
    elif kind == "sleet":
        draw_cloud(m, d, 3.5, 13.5, 1.2)
        drops(d, [8.5, 16.5], 16.8, ln=3.6)
        flakes(d, [12.5], 18.4)
    elif kind == "snow":
        draw_cloud(m, d, 3.5, 13.5, 1.2)
        flakes(d, [8, 12.5, 17], 16.6)
        flakes(d, [10.2, 14.8], 19.6)
    elif kind == "haze":
        for y, x0, x1 in ((8, 5, 19), (12, 3, 21), (16, 5, 19)):
            L(d, [(x0, y), (x1, y)], 1.7)
        L(d, [(8, 20), (16, 20)], 1.7)
    elif kind == "dust":
        for y, x0, x1 in ((8, 4, 16), (12, 7, 20), (16, 4, 15)):
            L(d, [(x0, y), (x1, y)], 1.7)
        for x, y in ((19.5, 8), (5, 20), (18.5, 17)):
            disc(d, x, y, 1.1)
    elif kind == "storm":
        # Rüzgâr: üç kıvrık çizgi.
        wind(d)
    elif kind == "unknown":
        draw_cloud(m, d, 3.5, 17.5, 1.2)
        disc(d, 12, 13, 0)  # sade bulut
    return down(m)


def moon_crescent(cx, cy, r=6.5):
    from PIL import ImageChops
    a, da = mask_canvas(24, 24)
    da.ellipse(((cx - r) * K, (cy - r) * K, (cx + r) * K, (cy + r) * K), fill=255)
    b, db = mask_canvas(24, 24)
    ox, oy = r * 0.55, -r * 0.45
    rr = r * 0.85
    db.ellipse(((cx + ox - rr) * K, (cy + oy - rr) * K, (cx + ox + rr) * K, (cy + oy + rr) * K), fill=255)
    shape = ImageChops.subtract(a, b)
    from PIL import ImageFilter
    inner = shape.filter(ImageFilter.MinFilter(int(1.7 * K) * 2 + 1))
    return ImageChops.subtract(shape, inner)


def wind(d):
    def arc_line(y, x0, x1, curl_r, up=True):
        L(d, [(x0, y), (x1, y)], 1.7)
        cx, cy = x1, y - curl_r if up else y + curl_r
        box = ((cx - curl_r) * K, (cy - curl_r) * K, (cx + curl_r) * K, (cy + curl_r) * K)
        if up:
            d.arc(box, start=-180, end=90, fill=255, width=int(1.7 * K))
        else:
            d.arc(box, start=-90, end=180, fill=255, width=int(1.7 * K))
    arc_line(9, 3, 15, 2.6)
    arc_line(13.5, 3, 19, 2.4, up=False)
    L(d, [(6, 18), (12, 18)], 1.7)


# Kare sırası = saatin hava kodu (0 bilinmiyor .. 12 fırtına, 13-15 gece).
WEATHER_FRAMES = ["unknown", "sun", "partly", "cloudy", "showers", "thunder", "sleet", "drizzle", "rain",
                  "snow", "dust", "haze", "storm", "moon", "partly_night", "showers_night"]


def battery_frames(accent):
    out = []
    for lvl in (0, 20, 50, 80, 100):
        w, h = 20, 9
        o, do = mask_canvas(w, h)
        do.rounded_rectangle((0.8 * K, 0.8 * K, 17.2 * K, 8.2 * K), radius=int(2.6 * K), outline=255, width=int(1.2 * K))
        do.rounded_rectangle((17.9 * K, 3.0 * K, 19.2 * K, 6.0 * K), radius=int(0.6 * K), fill=255)
        f, df = mask_canvas(w, h)
        fill_w = max(1.6, 13.2 * lvl / 100)
        df.rounded_rectangle((2.4 * K, 2.4 * K, (2.4 + fill_w) * K, 6.6 * K), radius=int(1.1 * K), fill=255)
        col = LOW if lvl == 0 else BATT
        fcol = LOW if lvl == 0 else (accent if lvl == 100 else TICK)
        out.append(encode([(down(o), col), (down(f), fcol)], w, h))
    return out


# ---------- Kadran ----------

def dial(accent):
    m_minor, dmi = mask_canvas(S, S)
    m_major, dma = mask_canvas(S, S)
    m_acc, dac = mask_canvas(S, S)
    r_out = 117.0
    for i in range(60):
        a = math.radians(i * 6 - 90)
        if i == 0:
            continue
        if i % 5 == 0:
            ln, w, dd = 7.5, 2.0, dma
        else:
            ln, w, dd = 4.0, 1.25, dmi
        x1, y1 = C + r_out * math.cos(a), C + r_out * math.sin(a)
        x2, y2 = C + (r_out - ln) * math.cos(a), C + (r_out - ln) * math.sin(a)
        dd.line((x1 * K, y1 * K, x2 * K, y2 * K), fill=255, width=int(w * K))
    # 12: iki ince paralel çizgi (klasik çift işaret), vurgu renginde.
    for dx in (-2.1, 2.1):
        dac.line(((C + dx) * K, (C - r_out) * K, (C + dx) * K, (C - r_out + 9.5) * K), fill=255, width=int(1.7 * K))
    # Saat ayırıcısı: iki yuvarlak nokta.
    for cy in (TIME_Y - 9.0, TIME_Y + 4.0):
        dac.ellipse(((C - 2.3) * K, (cy - 2.3) * K, (C + 2.3) * K, (cy + 2.3) * K), fill=255)
    # Derece işareti.
    g, dg = mask_canvas(S, S)
    dg.ellipse(((DEG_X) * K, (DEG_Y) * K, (DEG_X + 4.6) * K, (DEG_Y + 4.6) * K), outline=255, width=int(1.3 * K))
    return encode([(down(m_minor), MINOR), (down(m_major), TICK), (down(m_acc), accent), (down(g), SOFT)],
                  S, S, transparent=False)


def seconds_marker(accent):
    """Tam ekran saniye 'ibresi': yalnızca halkada küçük bir nokta. Şerit: genişlik 8, merkezden uca 112."""
    m, d = mask_canvas(S, S)
    r = 106.5
    rr = 2.7
    d.ellipse(((C - rr) * K, (C - r - rr) * K, (C + rr) * K, (C - r + rr) * K), fill=255)
    tip = int(round(r + rr + 1))
    return encode([(down(m), accent)], S, S), bytes((tip, tip, 8))


# Yerleşim sabitleri
TIME_Y = 119       # iki noktanın ortası
DATE_BASE = 77     # tarih taban çizgisi
DEG_X, DEG_Y = 0, 0


def build(name, theme):
    global DEG_X, DEG_Y
    accent = theme["accent"]
    sprites = []

    # Saat: kalın saat, ince dakika (Inter Display, tablo rakamları).
    f_h = font("InterDisplay-SemiBold.otf", 54)
    f_m = font("InterDisplay-Light.otf", 54)
    cw = max(digit_cell(f_h), digit_cell(f_m))
    ch = 42
    base = 40  # hücre içi taban; rakam yüksekliği ~39 px
    top = int(round(TIME_Y - 2.5 - 39 / 2 - (base - 39)))
    gap = 9
    hx = int(C - gap - 2 * cw)
    mx = int(C + gap)
    frames_h = text_cells(list(CHARSET), f_h, WHITE, cw, ch, base)
    frames_m = text_cells(list(CHARSET), f_m, WHITE, cw, ch, base)
    sprites.append(Sprite(4, cw, ch, hx, top, frames_h))
    sprites.append(Sprite(5, cw, ch, mx, top, frames_m))

    # Tarih: SUN  06  DEC
    f_t = font("Inter-SemiBold.otf", 12)
    f_n = font("Inter-SemiBold.otf", 12)
    th = 14
    tb = 11.5
    ncw = digit_cell(f_n)
    day_w = 32
    nx = int(C - ncw)  # 2 haneli gün ortada
    dy = DATE_BASE - int(tb)
    sprites.append(Sprite(15, day_w, th, nx - 6 - day_w, dy, text_cells(DAYS, f_t, GREY, day_w, th, tb, "r", 0.9)))
    sprites.append(Sprite(13, ncw, th, nx, dy, text_cells(list(CHARSET), f_n, SOFT, ncw, th, tb)))
    sprites.append(Sprite(12, day_w, th, nx + 2 * ncw + 6, dy, text_cells(MONTHS, f_t, GREY, day_w, th, tb, "l", 0.9)))

    # Hava: simge + sıcaklık (3 hücre, ortalanır) + derece işareti dialda.
    f_w = font("Inter-Medium.otf", 17)
    wcw = digit_cell(f_w)
    wh = 20
    wb = 16.5
    wy = 155
    group = 24 + 5 + 2.5 * wcw + 6
    gx = C - group / 2
    icon_x = int(round(gx))
    tx = int(round(gx + 24 + 5 - 0.5 * wcw))
    sprites.append(Sprite(20, 24, 24, icon_x, wy - 2, [encode([(weather_frame(k), SOFT)], 24, 24) for k in WEATHER_FRAMES]))
    sprites.append(Sprite(21, wcw, wh, tx, wy, text_cells(list(CHARSET), f_w, SOFT, wcw, wh, wb)))
    DEG_X = tx + 2.5 * wcw + 1.2
    DEG_Y = wy + wb - 12.6

    # Pil
    sprites.append(Sprite(8, 20, 9, int(C - 10), 190, battery_frames(accent)))

    # Saniye işareti
    sec, tail = seconds_marker(accent)
    sprites.append(Sprite(3, S, S, 0, 0, [sec], tail))

    # Arka plan
    sprites.append(Sprite(17, S, S, 0, 0, [dial(accent)]))
    return sprites


def compose(sprites, values):
    """Önizleme bileşimi. values: tür -> kare listesi (hane hücreleri için)."""
    by = {s.type: s for s in sprites}
    im = decode(by[17].frames[0], S, S).convert("RGBA")
    order = [20, 21, 8, 15, 12, 13, 4, 5]
    for t in order:
        s = by.get(t)
        if not s or t not in values:
            continue
        v = values[t]
        if isinstance(v, int):
            im.alpha_composite(decode(s.frames[v], s.w, s.h), (s.x, s.y))
        else:  # rakam dizisi: alanda ortala
            cells = {4: 2, 5: 2, 13: 2, 21: 3}[t]
            off = (cells - len(v)) * s.w / 2
            for i, chn in enumerate(v):
                im.alpha_composite(decode(s.frames[CHARSET.index(chn)], s.w, s.h), (int(round(s.x + off + i * s.w)), s.y))
    sec = decode(by[3].frames[0], S, S)
    ang = values.get(3, 0) * 6
    im.alpha_composite(sec.rotate(-ang, resample=Image.NEAREST, center=(C, C)))
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, S - 1, S - 1), fill=255)
    out = Image.new("RGB", (S, S))
    out.paste(im.convert("RGB"), (0, 0), mask)
    return out


def rgb_to565(im):
    out = bytearray()
    for r, g, b in im.convert("RGB").get_flattened_data():
        v = pack(r, g, b)
        out += bytes(((v >> 8) & 0xFF, v & 0xFF))
    return bytes(out)


def write(face_id, sprites):
    lst = sorted(sprites, key=lambda s: s.type)
    start = 24 + len(lst) * 24 + 2
    offs, blob = [], bytearray()
    for s in lst:
        assert len(s.data) == s.w * s.h * 2 * len(s.frames), s.type
        assert s.x >= 0 and s.y >= 0 and s.y + s.h <= S
        offs.append(start + len(blob))
        blob += s.data
    out = bytearray(start + len(blob))
    struct.pack_into("<H", out, 0, face_id)
    struct.pack_into("<I", out, 4, len(out) - 24)
    struct.pack_into("<HH", out, 12, S, S)
    out[16], out[17] = 0, 1
    out[18:24] = b"\xff" * 6
    for i, s in enumerate(lst):
        o = 24 + i * 24
        struct.pack_into("<HHIHHH", out, o, s.type, s.w, offs[i], s.h, s.x, s.y)
        out[o + 16] = len(s.frames)
        out[o + 21:o + 24] = s.tail
    out[start:] = blob
    struct.pack_into("<I", out, 8, zlib.crc32(bytes(out[24:])) & 0xFFFFFFFF)
    assert len(out) <= 1_048_576, "LS05 kadran sınırı (FaceFile.MAX_SIZE)"
    return bytes(out)


SAMPLE = {4: "10", 5: "08", 15: 0, 13: "06", 12: 11, 20: 4, 21: "12", 8: 3, 3: 36}


def main(outdir):
    out = Path(outdir)
    out.mkdir(parents=True, exist_ok=True)
    for name, th in THEMES.items():
        sp = build(name, th)
        full = compose(sp, SAMPLE)
        small = Image.new("RGB", (S, S))
        k = full.resize((round(S * 0.72), round(S * 0.72)), Image.LANCZOS)
        small.paste(k, ((S - k.width) // 2, (S - k.height) // 2))
        sp.append(Sprite(10, S, S, 0, 0, [rgb_to565(small)]))
        data = write(th["id"], sp)
        (out / f"{name}.bin").write_bytes(data)
        full.save(out / f"{name}.png")
        print(name, len(data), "bayt", hex(th["id"]))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "out")
