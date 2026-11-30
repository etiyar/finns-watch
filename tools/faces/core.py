import sys; sys.path.insert(0, __import__("os").path.dirname(__file__))
from dm import *
OUT = "/home/claude/build/out/FW_Core"
C = 120
WHITE = (244, 244, 244, 255); G1 = (165, 165, 165, 255); G2 = (95, 95, 95, 255); G3 = (50, 50, 50, 255)
ACC = (255, 122, 47, 255); DISC = (22, 22, 22, 255)
DD = 88  # dönen disk çapı (sınır ~90)
def disc():
    k = SS; W = DD * k; c = W / 2
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.ellipse([0, 0, W - 1, W - 1], fill=DISC)
    d.ellipse([(c - 21 * k), (c - 21 * k), (c + 21 * k), (c + 21 * k)], fill=(0, 0, 0, 0))
    for v in range(60):
        if v % 10 == 0: continue
        a = math.radians(90 + v * 6); r = (DD / 2 - 4) * k
        rr = 1.3 if v % 5 == 0 else 0.7
        d.ellipse([c + r * math.cos(a) - rr * k, c - r * math.sin(a) - rr * k, c + r * math.cos(a) + rr * k, c - r * math.sin(a) + rr * k], fill=G1 if v % 5 == 0 else G2)
    f = dmf(9, 700)
    for v in range(0, 60, 10):
        t = Image.new("RGBA", (40 * k, 20 * k), (0, 0, 0, 0)); td = ImageDraw.Draw(t)
        s = f"{v:02d}"; b = f.getbbox(s)
        td.text((t.width / 2 - (b[0] + b[2]) / 2, t.height / 2 - (b[1] + b[3]) / 2), s, font=f, fill=WHITE, stroke_width=1, stroke_fill=WHITE)
        t = t.rotate(v * 6, expand=True, resample=Image.BICUBIC)
        a = math.radians(90 + v * 6); r = (DD / 2 - 13) * k
        im.alpha_composite(t, (int(c + r * math.cos(a) - t.width / 2), int(c - r * math.sin(a) - t.height / 2)))
    return clean_black(down(im))
def main():
    k = SS; files = {}
    dial = Image.new("RGBA", (S * k, S * k), (0, 0, 0, 255)); d = ImageDraw.Draw(dial)
    # disk yuvası: ince halka
    r = DD / 2 + 3
    d.ellipse([(C - r) * k, (C - r) * k, (C + r) * k, (C + r) * k], outline=G3, width=int(1.2 * k))
    # okuma işareti: diskin üstünde turuncu üçgen
    d.polygon([(C * k, (C - DD / 2 - 1) * k), ((C - 4) * k, (C - DD / 2 - 8) * k), ((C + 4) * k, (C - DD / 2 - 8) * k)], fill=ACC)
    # merkez: turuncu nokta (disk deliğinden görünür)
    d.ellipse([(C - 3) * k, (C - 3) * k, (C + 3) * k, (C + 3) * k], fill=ACC)
    # dış ince çerçeve ve 12 dakika çentiği
    for v in range(12):
        a = math.radians(90 - v * 30); r0, r1 = 110, 116
        d.line([((C + r0 * math.cos(a)) * k, (C - r0 * math.sin(a)) * k), ((C + r1 * math.cos(a)) * k, (C - r1 * math.sin(a)) * k)], fill=G2 if v % 3 else G1, width=int(1.6 * k))
    files["/resourceImage/dial.png"] = down(dial)
    files["/resourceImage/secondHand.png"] = disc()
    H, (hw, hh) = digits(31, WHITE, 500, 1.2)
    D, (dw, dh) = digits(11, WHITE, 500, 0.8)
    V, (vw, vh) = digits(11, G1, 500, 0.8)
    for n, im in H.items():
        files[f"/resourceCharacter/hour/_{n}.png"] = im; files[f"/resourceCharacter/minute/_{n}.png"] = im
    for n, im in D.items(): files[f"/resourceCharacter/day/_{n}.png"] = im
    for n, im in V.items():
        files[f"/resourceCharacter/heartRate/_{n}.png"] = im; files[f"/resourceCharacter/battery/_{n}.png"] = im
    WK, (ww, wh) = weekday_set(11, G1)
    for n, im in WK.items(): files[f"/resourceImage/dayOfWeek/{n}.png"] = im
    # saat: üstte HH:MM, iki nokta arka planda
    ty = 36; colon = 8
    hx = round(C - colon / 2 - 2 * hw); mx = round(C + colon / 2)
    dl = files["/resourceImage/dial.png"]; dd = ImageDraw.Draw(dl)
    for yy in (ty + hh * 0.32, ty + hh * 0.72):
        dd.ellipse([C - 2, yy - 2, C + 2, yy + 2], fill=WHITE)
    # alt: tarih, nabız ve pil etiketleri
    lb = down(label_img("BPM", 6, G2)); dl.alpha_composite(lb, (round(86 - lb.width / 2), 211))
    lb2 = down(label_img("BAT", 6, G2)); dl.alpha_composite(lb2, (round(154 - lb2.width / 2), 211))
    grp = ww + 5 + 2 * dw; gx = round(C - grp / 2); gy = 176
    el = {
        "dial": dial_el(),
        "hour": chars_el("/resourceCharacter/hour/", hh, hx, ty),
        "minute": chars_el("/resourceCharacter/minute/", hh, mx, ty),
        "dayOfWeek": image_el("/resourceImage/dayOfWeek/", max(ww, wh), gx, gy + round((dh - wh) / 2), 7),
        "day": chars_el("/resourceCharacter/day/", dh, gx + ww + 5, gy),
        "heartRate": chars_el("/resourceCharacter/heartRate/", vh, round(86 - 1.5 * vw), 196),
        "battery": chars_el("/resourceCharacter/battery/", vh, round(154 - 1.5 * vw), 196),
        "secondHand": hand_el("/resourceImage/secondHand.png", DD, DD, -DD / 2),
    }
    z = write_face(OUT, el, files); print(z, os.path.getsize(z), hw, hh)
main()
