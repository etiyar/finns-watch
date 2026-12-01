import sys; sys.path.insert(0, __import__("os").path.dirname(__file__))
from dm import *
OUT = "/home/claude/build/out/FW_Orbit"
C = 120
WHITE = (244, 244, 244, 255); G1 = (165, 165, 165, 255); G2 = (95, 95, 95, 255); G3 = (55, 55, 55, 255)
ACC = (255, 122, 47, 255)
def main():
    k = SS; files = {}
    dial = Image.new("RGBA", (S * k, S * k), (0, 0, 0, 255)); d = ImageDraw.Draw(dial)
    # dış saniye ölçeği (sabit)
    for v in range(60):
        a = math.radians(90 - v * 6)  # 0 üstte, saat yönünde
        big = v % 5 == 0
        r0, r1 = (106, 116) if big else (111, 116)
        w = 1.6 if big else 1.0
        col = G1 if big else G3
        d.line([((C + r0 * math.cos(a)) * k, (C - r0 * math.sin(a)) * k), ((C + r1 * math.cos(a)) * k, (C - r1 * math.sin(a)) * k)], fill=col, width=int(w * k))
    f = dmf(8, 500)
    for v in range(0, 60, 5):
        a = math.radians(90 - v * 6); r = 96
        s = f"{v:02d}"; x = (C + r * math.cos(a)) * k; y = (C - r * math.sin(a)) * k
        d.text((x, y), s, font=f, fill=G1 if v % 15 == 0 else G2, anchor="mm")
    # dakika çerçevesi (sağda)
    px0, py0, px1, py1 = 146, 104, 198, 136
    d.rounded_rectangle([px0 * k, py0 * k, px1 * k, py1 * k], radius=16 * k, outline=(210, 210, 210, 255), width=int(1.5 * k))
    files["/resourceImage/dial.png"] = down(dial)
    # saniye işareti: kenarda ince turuncu çubuk (küçük şerit)
    mw, mh = 4, 13
    mk = Image.new("RGBA", (mw * k, mh * k), (0, 0, 0, 0))
    ImageDraw.Draw(mk).rounded_rectangle([0, 0, mw * k - 1, mh * k - 1], radius=2 * k, fill=ACC)
    files["/resourceImage/secondHand.png"] = clean_black(down(mk))
    # rakamlar
    H, (hw, hh) = digits(50, WHITE, 500, gap=1.5)
    M, (mw2, mh2) = digits(20, WHITE, 500, gap=1.0)
    D, (dw, dh) = digits(11, WHITE, 500, gap=0.8)
    P, (pw, ph) = digits(10, G1, 500, gap=0.8)
    for n, im in H.items(): files[f"/resourceCharacter/hour/_{n}.png"] = im
    for n, im in M.items(): files[f"/resourceCharacter/minute/_{n}.png"] = im
    for n, im in D.items(): files[f"/resourceCharacter/day/_{n}.png"] = im
    for n, im in P.items(): files[f"/resourceCharacter/step/_{n}.png"] = im
    WK, (ww, wh) = weekday_set(11, G1)
    for n, im in WK.items(): files[f"/resourceImage/dayOfWeek/{n}.png"] = im
    # adım etiketi tabanda
    lab = down(label_img("STEPS", 6, G2, 600, 1.2))
    dial2 = files["/resourceImage/dial.png"]; dial2.alpha_composite(lab, (round(C - lab.width / 2), 176))
    hx = round(142 - 2 * hw); hy = round(C - hh / 2)
    mx = round((px0 + px1) / 2 - mw2); my = round(C - mh2 / 2)
    grp = ww + 5 + 2 * dw; gx = round(C - grp / 2); gy = 56
    el = {
        "dial": dial_el(),
        "hour": chars_el("/resourceCharacter/hour/", hh, hx, hy),
        "minute": chars_el("/resourceCharacter/minute/", mh2, mx, my),
        "dayOfWeek": image_el("/resourceImage/dayOfWeek/", max(ww, wh), gx, gy + round((dh - wh) / 2), 7),
        "day": chars_el("/resourceCharacter/day/", dh, gx + ww + 5, gy),
        "step": chars_el("/resourceCharacter/step/", ph, round(C - 2.5 * pw), 162),
        # işaret: yarıçap 103..116 arası; ibre kutusu alt kenarı merkezden 103 px yukarıda
        "secondHand": hand_el("/resourceImage/secondHand.png", mw, mh, 103),
    }
    z = write_face(OUT, el, files); print(z, os.path.getsize(z), hw, hh)
main()
