"""LS05 .bin yazıcı: başlık, öğe tablosu (24 bayt), RGB565 büyük-uçlu kareler, CRC32."""
import struct, zlib
def rgb565(im):
    im = im.convert("RGB"); px = im.load(); out = bytearray()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b = px[x, y]; v = ((r >> 3) << 11) | ((g >> 2) << 5) | (b >> 3)
            out += bytes((v >> 8, v & 255))
    return out
def write(path, face_id, elements):
    """elements: [(type, x, y, [frames], tail3)]"""
    n = len(elements); data_off = 24 + n * 24 + 2
    table = bytearray(); data = bytearray()
    for t, x, y, frames, tail in elements:
        w, h = frames[0].size
        table += struct.pack("<HHIHHHHB", t, w, data_off + len(data), h, x, y, 0, len(frames)) + b"\0\0\0\0" + bytes(tail)
        for f in frames: data += rgb565(f)
    body = table + b"\0\0" + data
    hdr = struct.pack("<HHII", face_id, 0, len(body), zlib.crc32(body) & 0xffffffff) + struct.pack("<HH", 240, 240) + b"\x00\x01" + b"\xff" * 6
    open(path, "wb").write(hdr + body)
