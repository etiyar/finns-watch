import sys, math
sys.path.insert(0, __import__("os").path.dirname(__file__))
from common import *
DM = "/usr/share/fonts/truetype/google-fonts/ofl/dmsans/DMSans[opsz,wght].ttf"
def dmf(cap, wght=500, sample="0123456789"):
    lo, hi = 4, 400
    while lo < hi:
        m = (lo + hi + 1) // 2
        f = ImageFont.truetype(DM, m); f.set_variation_by_axes([14, wght])
        b = f.getbbox(sample)
        if b[3] - b[1] <= cap * SS: lo = m
        else: hi = m - 1
    f = ImageFont.truetype(DM, lo); f.set_variation_by_axes([14, wght]); return f
def digits(cap, col, wght=500, gap=1.0):
    f = dmf(cap, wght); ref = f.getbbox("0123456789"); top, bot = ref[1], ref[3]
    adv = round(max(f.getlength(c) for c in "0123456789") + gap * SS)
    out = {}
    for name, c in [(str(i), str(i)) for i in range(10)] + [("hyphen", "-")]:
        im = Image.new("RGBA", (adv, bot - top), (0, 0, 0, 0)); b = f.getbbox(c)
        ImageDraw.Draw(im).text(((adv - (b[2] - b[0])) / 2 - b[0], -top), c, font=f, fill=col)
        out[name] = down(im)
    return out, out["0"].size
def label_img(txt, cap, col, wght=600, track=1.0):
    f = dmf(cap, wght, "HKMNT"); top = f.getbbox("H")[1]; bot = f.getbbox("H")[3]
    w = sum(f.getlength(c) for c in txt) + track * SS * (len(txt) - 1)
    im = Image.new("RGBA", (int(w) + 2 * SS, bot - top + 2 * SS), (0, 0, 0, 0)); d = ImageDraw.Draw(im); x = SS
    for c in txt: d.text((x, SS - top), c, font=f, fill=col); x += f.getlength(c) + track * SS
    return im  # SS ölçeğinde
def weekday_set(cap, col, wght=600):
    ims = {n: down(label_img(t, cap, col, wght)) for n, t in zip(DAYS, DAY_EN)}
    W = max(i.width for i in ims.values()); H = max(i.height for i in ims.values())
    out = {}
    for n, im in ims.items():
        c = Image.new("RGBA", (W, H), (0, 0, 0, 0)); c.alpha_composite(im, ((W - im.width) // 2, 0)); out[n] = c
    return out, (W, H)
def clean_black(im, thr=8):
    bg = Image.new("RGBA", im.size, (0, 0, 0, 255)); bg.alpha_composite(im); px = bg.load()
    for y in range(bg.height):
        for x in range(bg.width):
            r, g, b, _ = px[x, y]
            if r < thr and g < thr and b < thr: px[x, y] = (0, 0, 0, 0)
    return bg
def hand_el(res, w, h, pivot_px):
    return {"resourceImage": {"height": h, "width": w, "pivotY": pivot_px / S, "resource": res, "sections": 1, "size": max(w, h) / S},
            "color": COLW, "properties": 2, "visible": True, "x": 0.5, "y": 0.5}
def dial_el():
    return {"resourceImage": {"height": 240, "width": 240, "resource": "/resourceImage/dial.png", "sections": 1, "size": 1.0}, "color": COL0, "visible": True}
