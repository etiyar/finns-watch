import struct, zlib, sys
from PIL import Image
def els(b):
    o = 0x18; out = []
    while True:
        t, w, pos, h, x, y = struct.unpack('<HHIHHH', b[o:o + 14])
        if t == 0: break
        out.append(dict(t=t, w=w, h=h, x=x, y=y, pos=pos, fr=b[o + 16], o=o)); o += 24
    return out
def frame(b, e, i=0):
    n = e['w'] * e['h'] * 2; off = e['pos'] + i * n
    im = Image.new('RGB', (e['w'], e['h'])); px = im.load()
    for k in range(e['w'] * e['h']):
        v = (b[off + 2 * k] << 8) | b[off + 2 * k + 1]
        px[k % e['w'], k // e['w']] = (((v >> 11) & 31) << 3, ((v >> 5) & 63) << 2, (v & 31) << 3)
    return im
def put(b, e, im, i=0):
    n = e['w'] * e['h'] * 2; off = e['pos'] + i * n; px = im.convert('RGB').load()
    for k in range(e['w'] * e['h']):
        r, g, bl = px[k % e['w'], k // e['w']]
        v = ((r >> 3) << 11) | ((g >> 2) << 5) | (bl >> 3)
        b[off + 2 * k] = v >> 8; b[off + 2 * k + 1] = v & 255
def fix(b, face_id=None):
    if face_id is not None:
        b[0:2] = struct.pack('<H', face_id); b[2:4] = b'\0\0'; b[4:8] = struct.pack('<I', len(b) - 24)
    b[8:12] = struct.pack('<I', zlib.crc32(bytes(b[24:])) & 0xffffffff)
