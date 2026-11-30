import sys, math
sys.path.insert(0, __import__("os").path.dirname(__file__))
from common import *
FONT = "/home/claude/faces/FNGEENv2/font/conthrax-sb.ttf"
OUT = "/home/claude/build/out/FNGEEN_V3"
C = S // 2
WHITE = (242, 242, 242, 255); GREY = (140, 140, 140, 255); RED = (207, 43, 37, 255)
PLATE = (20, 20, 20, 255); BEZEL = (30, 30, 30, 255); WIN = (0, 0, 0, 255)
DISC_D = 84
MIN_R = (47, 77); HOUR_R = (82, 113); SPAN = 30  # derece, ±
M_H, H_H, D_H = 9, 10, 11

def sector(d, r0, r1, span, fill):
    k = SS
    box1 = [(C - r1) * k, (C - r1) * k, (C + r1) * k, (C + r1) * k]
    box0 = [(C - r0) * k, (C - r0) * k, (C + r0) * k, (C + r0) * k]
    d.pieslice(box1, -span, span, fill=fill)
    d.ellipse(box0, fill=(0, 0, 0, 0))

def build_dial():
    k = SS
    im = Image.new("RGBA", (S * k, S * k), (0, 0, 0, 255))
    d = ImageDraw.Draw(im)
    d.ellipse([0, 0, S * k - 1, S * k - 1], fill=BEZEL)
    d.ellipse([5 * k, 5 * k, (S - 5) * k, (S - 5) * k], fill=PLATE)
    # pencereler (siyah halka dilimleri)
    win = Image.new("RGBA", im.size, (0, 0, 0, 0)); wd = ImageDraw.Draw(win)
    sector(wd, HOUR_R[0], HOUR_R[1], SPAN, WIN)
    sector(wd, MIN_R[0], MIN_R[1], SPAN + 8, WIN)
    im.alpha_composite(win)
    # pencere noktaları: ±18° ve ±30°
    for (r0, r1), big in ((MIN_R, 1.6), (HOUR_R, 2.2)):
        rm = (r0 + r1) / 2
        for a, rr in ((22, big), (-22, big), (12, 1.0), (-12, 1.0)):
            x = C + rm * math.cos(math.radians(a)); y = C - rm * math.sin(math.radians(a))
            d.ellipse([(x - rr) * k, (y - rr) * k, (x + rr) * k, (y + rr) * k], fill=WHITE if rr > 1.2 else GREY)
    # saniye yuvası: siyah daire + ince kenar
    r = DISC_D / 2 + 2
    d.ellipse([(C - r) * k, (C - r) * k, (C + r) * k, (C + r) * k], fill=(8, 8, 8, 255), outline=(44, 44, 44, 255), width=k)
    # göbek (dönmeyen, simetrik)
    for i, col in enumerate([(70, 70, 70), (120, 120, 120), (175, 175, 175)]):
        rr = 6 - i * 1.6
        d.ellipse([(C - rr) * k, (C - rr) * k, (C + rr) * k, (C + rr) * k], fill=col + (255,))
    # kırmızı okuma işaretleri: saat dışı ve saniye yanı
    d.polygon([((C + HOUR_R[1] + 1) * k, C * k), ((C + 121) * k, (C - 6) * k), ((C + 121) * k, (C + 6) * k)], fill=RED)
    x0 = C + DISC_D / 2 + 1
    d.polygon([(x0 * k, C * k), ((x0 + 4) * k, (C - 3) * k), ((x0 + 4) * k, (C + 3) * k)], fill=RED)
    # MIN / HOUR etiketleri, pencere alt ucunda, yarıçap yönünde
    for (r0, r1), txt, span in ((MIN_R, "MIN", SPAN + 8), (HOUR_R, "HOUR", SPAN)):
        t = text_img(FONT, 7, txt, GREY)
        ang = -(span + 7)
        t = t.rotate(-ang - 0, expand=True, resample=Image.BICUBIC)
        rm = (r0 + r1) / 2
        x = C + rm * math.cos(math.radians(ang)); y = C - rm * math.sin(math.radians(ang))
        im.alpha_composite(t, (int(x * k - t.width / 2), int(y * k - t.height / 2)))
    # sol blok: iki çizgi (gün adı arasına)
    for y in (109, 130):
        d.rectangle([14 * k, y * k, 66 * k, (y + 1.5) * k], fill=(205, 205, 205, 255))
    # tarih kutusu ve kırmızı ayırıcı
    bx0, bx1, by0, by1 = 86, 154, 192, 214
    d.rounded_rectangle([bx0 * k, by0 * k, bx1 * k, by1 * k], radius=3 * k, fill=WIN, outline=(40, 40, 40, 255), width=k)
    d.line([((C + 2.5) * k, (by0 + 4) * k), ((C - 2.5) * k, (by1 - 4) * k)], fill=RED, width=int(1.8 * k))
    return down(im)

def build_disc():
    k = SS; D = DISC_D * k; c = D / 2
    im = Image.new("RGBA", (D, D), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    # saniye noktaları: her 5 sn, 10'luklarda yazı var
    for s in range(60):
        a = math.radians(s * 6)
        if s % 10 == 0: continue
        rr = 1.5 if s % 5 == 0 else 0.7
        r = (DISC_D / 2 - 3) * k
        x = c + r * math.cos(a); y = c - r * math.sin(a)
        d.ellipse([x - rr * k, y - rr * k, x + rr * k, y + rr * k], fill=WHITE if s % 5 == 0 else GREY)
    f = fit_font(FONT, 10, "0123456789")
    for s in range(0, 60, 10):
        t = Image.new("RGBA", (40 * k, 20 * k), (0, 0, 0, 0)); td = ImageDraw.Draw(t)
        txt = str(s); b = f.getbbox(txt)
        td.text((t.width / 2 - (b[0] + b[2]) / 2, t.height / 2 - (b[1] + b[3]) / 2), txt, font=f, fill=WHITE, stroke_width=2, stroke_fill=WHITE)
        # sayı 3 yönünde (okuma noktasında) dik okunsun: s*6 derece saat yönü tersine
        t = t.rotate(s * 6, expand=True, resample=Image.BICUBIC)
        a = math.radians(s * 6); r = (DISC_D / 2 - 14) * k
        x = c + r * math.cos(a); y = c - r * math.sin(a)
        im.alpha_composite(t, (int(x - t.width / 2), int(y - t.height / 2)))
    out = down(im)
    # kenar yumuşatması siyaha göre: saatte siyah = saydam, yarı saydamı siyah zemine bas
    bg = Image.new("RGBA", out.size, (0, 0, 0, 255)); bg.alpha_composite(out)
    px = bg.load()
    for y in range(bg.height):
        for x in range(bg.width):
            r_, g_, b_, _ = px[x, y]
            if r_ < 6 and g_ < 6 and b_ < 6: px[x, y] = (0, 0, 0, 0)
    return bg

def main():
    files = {}
    files["/resourceImage/dial.png"] = build_dial()
    files["/resourceImage/secondHand.png"] = build_disc()
    hd, (hw, hh) = digit_set(FONT, H_H, WHITE)
    md, (mw, mh) = digit_set(FONT, M_H, WHITE)
    dd, (dw, dh) = digit_set(FONT, D_H, WHITE)
    for n, im in hd.items(): files[f"/resourceCharacter/hour/_{n}.png"] = im
    for n, im in md.items(): files[f"/resourceCharacter/minute/_{n}.png"] = im
    for n, im in dd.items():
        files[f"/resourceCharacter/day/_{n}.png"] = im
        files[f"/resourceCharacter/month/_{n}.png"] = im
    wk = {}
    for name, txt in zip(DAYS, DAY_EN):
        wk[name] = down(text_img(FONT, 10, txt, WHITE))
    wmax = max(i.width for i in wk.values()); hmax = max(i.height for i in wk.values())
    for name, im in wk.items():
        cell = Image.new("RGBA", (wmax, hmax), (0, 0, 0, 0)); cell.alpha_composite(im, ((wmax - im.width) // 2, 0))
        files[f"/resourceImage/dayOfWeek/{name}.png"] = cell
    hx = round(C + (HOUR_R[0] + HOUR_R[1]) / 2 - hw); hy = round(C - hh / 2)
    mx = round(C + (MIN_R[0] + MIN_R[1]) / 2 - mw); my = round(C - mh / 2)
    dyy = round(203 - dh / 2)
    el = {
        "dial": {"resourceImage": {"height": 240, "width": 240, "resource": "/resourceImage/dial.png", "sections": 1, "size": 1.0}, "color": COL0, "visible": True},
        "hour": chars_el("/resourceCharacter/hour/", hh, hx, hy),
        "minute": chars_el("/resourceCharacter/minute/", mh, mx, my),
        "day": chars_el("/resourceCharacter/day/", dh, C - 5 - 2 * dw, dyy),
        "month": chars_el("/resourceCharacter/month/", dh, C + 5, dyy),
        "dayOfWeek": image_el("/resourceImage/dayOfWeek/", max(wmax, hmax), round(40 - wmax / 2), round(120 - hmax / 2), 7),
        "secondHand": {"resourceImage": {"height": DISC_D, "width": DISC_D, "pivotY": -(DISC_D / 2) / S,
                                          "resource": "/resourceImage/secondHand.png", "sections": 1, "size": DISC_D / S},
                       "color": COLW, "properties": 2, "visible": True, "x": 0.5, "y": 0.5},
    }
    z = write_face(OUT, el, files)
    print(z, os.path.getsize(z))

if __name__ == "__main__":
    main()
