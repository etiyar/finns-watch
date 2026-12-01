"""Saat benzeri önizleme: hücreler sola yaslı yan yana, ibre katmanı en yakın piksel döndürme, RGB565."""
import json, os, sys
from PIL import Image, ImageDraw
S = 240
DAYS = ["sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday"]

def q565(im):
    px = im.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            px[x, y] = ((r >> 3) << 3, (g >> 2) << 2, (b >> 3) << 3, a)
    return im

def render(d, st):
    j = json.load(open(os.path.join(d, "TiBoWaFe.json")))["elements"]
    L = lambda p: Image.open(os.path.join(d, p.lstrip("/"))).convert("RGBA")
    can = Image.new("RGBA", (S, S), (0, 0, 0, 255))
    can.alpha_composite(L(j["dial"]["resourceImage"]["resource"]).resize((S, S), Image.LANCZOS))
    hands = []
    for k, v in j.items():
        if k == "dial" or not v.get("visible"): continue
        x = round(v.get("x", 0) * S); y = round(v.get("y", 0) * S)
        if "resourceCharacter" in v:
            res = v["resourceCharacter"]["resource"]
            FIELD = dict(step=5, distance=5, calorie=4, heartRate=3, battery=3, weatherTemperature=3, year=4)
            cw = L(res + "_0.png").width
            txt = st.get(k, "")
            x += (FIELD.get(k, 2) - len(txt)) * cw // 2
            for ch in txt:
                im = L(res + ("_hyphen" if ch == "-" else "_" + ch) + ".png")
                can.alpha_composite(im, (x, y)); x += im.width
        elif "resourceImage" in v and k.endswith("Hand"):
            hands.append((k, v))
        elif "resourceImage" in v:
            res = v["resourceImage"]["resource"]
            if k == "dayOfWeek": f = DAYS[st["dow"]] + ".png"
            elif k == "stepGoalProgressResource": f = f"percent_{st['goal']}.png"
            elif k == "batteryResource": f = f"_{st['batlvl']}.png"
            elif k == "weatherResource": f = f"_{st['wx']}.png"
            else: f = sorted(os.listdir(os.path.join(d, res.lstrip("/"))))[0]
            can.alpha_composite(L(res + f), (x, y))
    for hk, v in hands:
        ri = v["resourceImage"]; im = L(ri["resource"])
        lay = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        piv = ri.get("pivotY", 0) * S if v.get("properties") in (2, 4) else 0
        lay.alpha_composite(im, (round((S - im.width) / 2), round(S / 2 - im.height - piv)))
        ang = st.get("sec", 0) * 6 if hk == "secondHand" else int(st.get("minute", "0")) * 6 if hk == "minuteHand" else 0
        can.alpha_composite(lay.rotate(-ang, resample=Image.NEAREST, center=(S / 2, S / 2)))
    m = Image.new("L", (S, S), 0); ImageDraw.Draw(m).ellipse((0, 0, S - 1, S - 1), fill=255)
    out = Image.new("RGBA", (S, S), (45, 45, 45, 255)); out.paste(can, (0, 0), m)
    return q565(out)

def sheet(d, states, path, scale=2):
    ims = [render(d, s) for s in states]
    W = len(ims) * (S * scale + 10)
    sh = Image.new("RGBA", (W, S * scale), (45, 45, 45, 255))
    for i, im in enumerate(ims): sh.paste(im.resize((S * scale, S * scale), Image.NEAREST), (i * (S * scale + 10), 0))
    sh.save(path)

if __name__ == "__main__":
    d = sys.argv[1]; out = sys.argv[2]
    base = dict(second="36", hour="10", minute="08", day="30", month="11", dow=1, step="6789", calorie="321", heartRate="72",
                battery="66", weatherTemperature="21", distance="4.2", goal=60, batlvl=3, wx=0)
    secs = [int(x) for x in (sys.argv[3].split(",") if len(sys.argv) > 3 else ["0"])]
    sheet(d, [dict(base, sec=s) for s in secs], out, int(sys.argv[4]) if len(sys.argv) > 4 else 2)
