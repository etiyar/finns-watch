import sys, math
sys.path.insert(0, __import__("os").path.dirname(__file__))
from common import *
OUT = "/home/claude/build/out/FW_LCD_Pano_V2"
MONT = "/usr/share/fonts/truetype/google-fonts/ofl/montserrat/Montserrat[wght].ttf"
C = 120
LIT = (156, 240, 154, 255); GHOST = (20, 36, 24, 255); LABEL = (110, 150, 116, 255); LINE = (26, 44, 30, 255)
SL = 0.08  # eğiklik

# 7 bölüm: a üst, b sağ üst, c sağ alt, d alt, e sol alt, f sol üst, g orta
DIG = {"0": "abcdef", "1": "bc", "2": "abged", "3": "abgcd", "4": "fgbc", "5": "afgcd", "6": "afgedc",
       "7": "abc", "8": "abcdefg", "9": "abcdfg", "hyphen": "g"}

def seg_polys(W, H, t):
    h2 = H / 2; ht = t / 2
    if H < 30 * SS:  # küçük rakam: düz uçlu bölümler, ince boşluk
        gp = 0.35 * SS
        R = lambda x0, y0, x1, y1: [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]
        return {"a": R(t * 0.7 + gp, 0, W - t * 0.7 - gp, t), "g": R(t * 0.7 + gp, h2 - ht, W - t * 0.7 - gp, h2 + ht),
                "d": R(t * 0.7 + gp, H - t, W - t * 0.7 - gp, H),
                "f": R(0, t * 0.5 + gp, t, h2 - gp * 0.5), "e": R(0, h2 + gp * 0.5, t, H - t * 0.5 - gp),
                "b": R(W - t, t * 0.5 + gp, W, h2 - gp * 0.5), "c": R(W - t, h2 + gp * 0.5, W, H - t * 0.5 - gp)}
    g = max(0.6, t * 0.18)
    def hz(y):  # yatay bölüm, uçlar sivri
        return [(g + ht, y), (g + t, y - ht), (W - g - t, y - ht), (W - g - ht, y), (W - g - t, y + ht), (g + t, y + ht)]
    def vt(x, y0, y1):
        return [(x, y0 + g + ht), (x + ht, y0 + g + t), (x + ht, y1 - g - t), (x, y1 - g - ht), (x - ht, y1 - g - t), (x - ht, y0 + g + t)]
    return {"a": hz(ht), "g": hz(h2), "d": hz(H - ht),
            "f": vt(ht, 0, h2), "b": vt(W - ht, 0, h2), "e": vt(ht, h2, H), "c": vt(W - ht, h2, H)}

def seg_digit(key, W, H, t, ghost, cell_w):
    k = SS
    polys = seg_polys(W * k, H * k, t * k)
    sw = cell_w * k; im = Image.new("RGBA", (sw, H * k), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    ox = (sw - (W * k + SL * H * k)) / 2
    def put(name, col):
        d.polygon([(ox + x + SL * (H * k - y), y) for x, y in polys[name]], fill=col)
    if ghost:
        for n in "abcdefg": put(n, GHOST)
    for n in DIG[key]: put(n, LIT)
    return down(im)

def seg_set(W, H, t, ghost, gap):
    cw = math.ceil(W + SL * H + gap)
    return {k: seg_digit(k, W, H, t, ghost, cw) for k in DIG}, cw

def mfont(px_cap, weight=700):
    f = fit_font(MONT, px_cap, "ABCDEFGHKLMNOPRSTUVWXYZ")
    f.set_variation_by_axes([weight]); return fit_with(weight, px_cap)

def fit_with(weight, cap):
    lo, hi = 4, 200
    while lo < hi:
        m = (lo + hi + 1) // 2
        f = ImageFont.truetype(MONT, m); f.set_variation_by_axes([weight])
        b = f.getbbox("HKMNT")
        if b[3] - b[1] <= cap * SS: lo = m
        else: hi = m - 1
    f = ImageFont.truetype(MONT, lo); f.set_variation_by_axes([weight]); return f

def label(d, txt, cx, y, cap=7, col=LABEL, spacing=1.2, anchor="c"):
    f = fit_with(700, cap)
    ws = [f.getbbox(ch)[2] - f.getbbox(ch)[0] if ch != " " else cap * SS * 0.5 for ch in txt]
    total = sum(f.getlength(ch) for ch in txt) + spacing * SS * (len(txt) - 1)
    x = cx * SS - (total / 2 if anchor == "c" else 0 if anchor == "l" else total)
    top = f.getbbox("H")[1]
    for ch in txt:
        d.text((x, y * SS - top), ch, font=f, fill=col); x += f.getlength(ch) + spacing * SS

def main():
    k = SS
    files = {}
    # rakam takımları
    T, tw = seg_set(22, 44, 5.2, True, 5)        # saat/dakika
    Sx, sw = seg_set(9, 16, 2.4, True, 3)        # saniye
    D, dw = seg_set(6, 11, 1.8, True, 2)         # gün/ay
    V, vw = seg_set(8, 15, 2.3, False, 3)        # alt üç değer
    P, pw = seg_set(7, 13, 2.1, False, 3)        # adım
    B, bw = seg_set(5, 9, 1.6, False, 2)         # pil
    for name, st in (("hour", T), ("minute", T), ("second", Sx), ("day", D), ("month", D), ("heartRate", V),
                     ("calorie", V), ("weatherTemperature", V), ("step", P), ("battery", B)):
        for kk, im in st.items(): files[f"/resourceCharacter/{name}/_{kk}.png"] = im
    # yerleşim
    time_w = 4 * tw + 12 + 4 + 2 * sw
    x0 = round(C - time_w / 2); ty = 60
    hx, mx = x0, x0 + 2 * tw + 12
    sx, sy = mx + 2 * tw + 4, ty + 44 - 16
    # üst tarih grubu
    wk_f = fit_with(700, 8)
    wk = {}
    for name, txt in zip(DAYS, DAY_EN):
        im = Image.new("RGBA", (30 * k, 10 * k), (0, 0, 0, 0)); label(ImageDraw.Draw(im), txt, 15, 1, cap=8, col=LIT, spacing=1)
        wk[name] = down(im)
    wkw, wkh = wk["monday"].size
    grp = wkw + 6 + 2 * dw + 5 + 2 * dw
    gx = round(C - grp / 2); gy = 36
    dx = gx + wkw + 6; mox = dx + 2 * dw + 5
    for name, im in wk.items(): files[f"/resourceImage/dayOfWeek/{name}.png"] = im
    # adım çubuğu: 10 parça, 11 kare
    bar_w, bar_h, seg_n = 156, 5, 10
    for p in range(0, 101, 10):
        im = Image.new("RGBA", (bar_w * k, bar_h * k), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        sgw = (bar_w * k - (seg_n - 1) * 3 * k) / seg_n
        for i in range(seg_n):
            x = i * (sgw + 3 * k)
            d.rounded_rectangle([x, 0, x + sgw, bar_h * k - 1], radius=1.5 * k, fill=LIT if i < p // 10 else GHOST)
        files[f"/resourceImage/stepGoalProgressResource/percent_{p}.png"] = down(im)
    # arka plan
    dial = Image.new("RGBA", (S * k, S * k), (0, 0, 0, 255)); d = ImageDraw.Draw(dial)
    d.ellipse([3 * k, 3 * k, (S - 3) * k, (S - 3) * k], outline=LINE, width=k)
    # iki nokta ve tarih noktası
    cx_col = hx + 2 * tw + 6
    for yy in (ty + 13, ty + 31):
        d.rectangle([(cx_col - 2.2) * k, (yy - 2.2) * k, (cx_col + 2.2) * k, (yy + 2.2) * k], fill=LIT)
    d.rectangle([(mox - 3.5) * k, (gy + 9) * k, (mox - 1.5) * k, (gy + 11) * k], fill=LIT)
    # çizgiler
    d.line([(44 * k, 112 * k), (196 * k, 112 * k)], fill=LINE, width=k)
    d.line([(44 * k, 152 * k), (196 * k, 152 * k)], fill=LINE, width=k)
    for xx in (96, 144):
        d.line([(xx * k, 158 * k), (xx * k, 186 * k)], fill=LINE, width=k)
    # adım satırı
    label(d, "STEPS", 42, 120, anchor="l")
    label(d, "BPM", 70, 159); label(d, "KCAL", 120, 159); label(d, "TEMP °C", 170, 159)
    # pil çerçevesi
    bx0, by0, bx1, by1 = 103, 196, 133, 209
    d.rounded_rectangle([bx0 * k, by0 * k, bx1 * k, by1 * k], radius=2 * k, outline=LABEL, width=k)
    d.rectangle([(bx1 + 1) * k, (by0 + 4) * k, (bx1 + 3) * k, (by1 - 4) * k], fill=LABEL)
    label(d, "BAT", 137 + 2, 199, cap=6, anchor="l")
    files["/resourceImage/dial.png"] = down(dial)
    vh = 15
    el = {
        "dial": {"resourceImage": {"height": 240, "width": 240, "resource": "/resourceImage/dial.png", "sections": 1, "size": 1.0}, "color": COL0, "visible": True},
        "dayOfWeek": image_el("/resourceImage/dayOfWeek/", max(wkw, wkh), gx, gy, 7),
        "day": chars_el("/resourceCharacter/day/", 11, dx, gy),
        "month": chars_el("/resourceCharacter/month/", 11, mox, gy),
        "hour": chars_el("/resourceCharacter/hour/", 44, hx, ty),
        "minute": chars_el("/resourceCharacter/minute/", 44, mx, ty),
        "second": chars_el("/resourceCharacter/second/", 16, sx, sy),
        "step": chars_el("/resourceCharacter/step/", 13, 198 - 5 * pw, 117),
        "stepGoalProgressResource": image_el("/resourceImage/stepGoalProgressResource/", bar_w, 42, 136, 11),
        "heartRate": chars_el("/resourceCharacter/heartRate/", vh, round(70 - 1.5 * vw), 168),
        "calorie": chars_el("/resourceCharacter/calorie/", vh, round(120 - 2 * vw), 168),
        "weatherTemperature": chars_el("/resourceCharacter/weatherTemperature/", vh, round(170 - 1.5 * vw), 168),
        "battery": chars_el("/resourceCharacter/battery/", 9, round(118 - 1.5 * bw), 198),
    }
    z = write_face(OUT, el, files); print(z, os.path.getsize(z), "cells", tw, sw, dw, vw, pw, bw)

if __name__ == "__main__":
    main()
