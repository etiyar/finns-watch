import json, os, math, zipfile, shutil
from PIL import Image, ImageDraw, ImageFont
S = 240
SS = 4  # süper örnekleme

def font(path, px):
    return ImageFont.truetype(path, px)

def fit_font(path, cap_h, sample="0123456789"):
    """Rakam yüksekliği cap_h piksel olacak yazı tipi boyu (SS ölçeğinde)."""
    lo, hi = 4, 400
    while lo < hi:
        m = (lo + hi + 1) // 2
        f = ImageFont.truetype(path, m)
        b = f.getbbox(sample)
        if b[3] - b[1] <= cap_h * SS: lo = m
        else: hi = m - 1
    return ImageFont.truetype(path, lo)

def digit_set(path, cap_h, color, pad_x=1, extra=None, tracking=0):
    """0-9 ve tire için eşit hücreli görseller. Döner: {ad: Image}, hücre (w,h)."""
    f = fit_font(path, cap_h)
    chars = {str(d): str(d) for d in range(10)}
    chars["hyphen"] = "-"
    if extra: chars.update(extra)
    ref = f.getbbox("0123456789")
    top, bot = ref[1], ref[3]
    adv = max(f.getbbox(c)[2] - f.getbbox(c)[0] for c in "0123456789")
    cw = adv + (2 * pad_x + tracking) * SS
    ch = bot - top
    out = {}
    for name, c in chars.items():
        im = Image.new("RGBA", (cw, ch), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        b = f.getbbox(c)
        x = (cw - (b[2] - b[0])) / 2 - b[0]
        d.text((x, -top), c, font=f, fill=color)
        out[name] = im.resize((round(cw / SS), round(ch / SS)), Image.LANCZOS)
    w, h = out["0"].size
    return out, (w, h)

def text_img(path, px_h, text, color, sample=None):
    f = fit_font(path, px_h, sample or "ABCDEFGHIJKLMNOPRSTUVWYZ")
    b = f.getbbox(text)
    ref = f.getbbox(sample or "ABCDEFGHIJKLMNOPRSTUVWYZ")
    im = Image.new("RGBA", (b[2] - b[0] + 2 * SS, ref[3] - ref[1] + 2 * SS), (0, 0, 0, 0))
    ImageDraw.Draw(im).text((SS - b[0], SS - ref[1]), text, font=f, fill=color)
    return im  # SS ölçeğinde

def down(im):
    return im.resize((round(im.width / SS), round(im.height / SS)), Image.LANCZOS)

def write_face(outdir, elements, files):
    if os.path.exists(outdir): shutil.rmtree(outdir)
    os.makedirs(outdir)
    for rel, im in files.items():
        p = os.path.join(outdir, rel.lstrip("/"))
        os.makedirs(os.path.dirname(p), exist_ok=True)
        im.save(p, optimize=True)
    j = {"aspectRatio": 1.0, "caseShape": "round", "elements": elements, "version": 1.0}
    with open(os.path.join(outdir, "TiBoWaFe.json"), "w") as fh:
        json.dump(j, fh, ensure_ascii=False, indent=1)
    z = outdir.rstrip("/") + ".tbwf.zip"
    with zipfile.ZipFile(z, "w", zipfile.ZIP_DEFLATED) as zf:
        for root, _, fs in os.walk(outdir):
            for fn in sorted(fs):
                full = os.path.join(root, fn)
                zf.write(full, os.path.relpath(full, outdir))
    return z

COL0 = {"colors": [0], "gradient": "solid", "positions": [0.0]}
COLW = {"colors": [-1], "gradient": "solid", "positions": [0.0]}

def chars_el(res, h, x, y, visible=True):
    return {"resourceCharacter": {"resource": res, "size": h / S}, "properties": 0,
            "visible": visible, "x": x / S, "y": y / S, "color": COLW}

def image_el(res, long_side, x, y, sections):
    return {"resourceImage": {"resource": res, "sections": sections, "size": long_side / S},
            "visible": True, "x": x / S, "y": y / S, "color": COL0}

DAYS = ["sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"]
DAY_EN = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"]
