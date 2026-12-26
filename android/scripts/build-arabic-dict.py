"""Builds android/app/src/main/assets/arabic/dict_ar.txt from rspeer/wordfreq large_ar.msgpack.gz (CC BY-SA 4.0)."""
import gzip
import math
import struct
import urllib.request
from pathlib import Path

URL = "https://raw.githubusercontent.com/rspeer/wordfreq/master/wordfreq/data/large_ar.msgpack.gz"
OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "arabic" / "dict_ar.txt"
CACHE = Path(__file__).resolve().parent / ".wordfreq-large_ar.msgpack.gz"


def is_clean_arabic(word: str) -> bool:
    if len(word) < 2 or len(word) > 28:
        return False
    return all(0x0621 <= ord(ch) <= 0x064A for ch in word)


def parse_item(b: bytes, p: int):
    t = b[p]; p += 1
    if t <= 0x7F or t >= 0xE0:
        return (t if t <= 0x7F else t - 256), p
    if t in (0xC0, 0xC2, 0xC3):
        return ({0xC0: None, 0xC2: False, 0xC3: True}[t]), p
    if 0x80 <= t <= 0x8F:
        n = t & 0x0F; d = {}
        for _ in range(n):
            k, p = parse_item(b, p); v, p = parse_item(b, p); d[k] = v
        return d, p
    if 0x90 <= t <= 0x9F:
        n = t & 0x0F; arr = []
        for _ in range(n):
            v, p = parse_item(b, p); arr.append(v)
        return arr, p
    if 0xA0 <= t <= 0xBF:
        n = t & 0x1F; return b[p : p + n].decode("utf-8", "replace"), p + n
    if t == 0xC4: n = b[p]; return b[p + 1 : p + 1 + n], p + 1 + n
    if t == 0xC5: n = struct.unpack_from(">H", b, p)[0]; return b[p + 2 : p + 2 + n], p + 2 + n
    if t == 0xC6: n = struct.unpack_from(">I", b, p)[0]; return b[p + 4 : p + 4 + n], p + 4 + n
    if t == 0xCA: return struct.unpack_from(">f", b, p)[0], p + 4
    if t == 0xCB: return struct.unpack_from(">d", b, p)[0], p + 8
    if t == 0xCC: return b[p], p + 1
    if t == 0xCD: return struct.unpack_from(">H", b, p)[0], p + 2
    if t == 0xCE: return struct.unpack_from(">I", b, p)[0], p + 4
    if t == 0xD0: return struct.unpack_from(">b", b, p)[0], p + 1
    if t == 0xD1: return struct.unpack_from(">h", b, p)[0], p + 2
    if t == 0xD2: return struct.unpack_from(">i", b, p)[0], p + 4
    if t == 0xD3: return struct.unpack_from(">q", b, p)[0], p + 8
    if t == 0xD9: n = b[p]; return b[p + 1 : p + 1 + n].decode("utf-8", "replace"), p + 1 + n
    if t == 0xDA: n = struct.unpack_from(">H", b, p)[0]; return b[p + 2 : p + 2 + n].decode("utf-8", "replace"), p + 2 + n
    if t == 0xDB: n = struct.unpack_from(">I", b, p)[0]; return b[p + 4 : p + 4 + n].decode("utf-8", "replace"), p + 4 + n
    if t == 0xDC:
        n = struct.unpack_from(">H", b, p)[0]; p += 2; arr = []
        for _ in range(n):
            v, p = parse_item(b, p); arr.append(v)
        return arr, p
    if t == 0xDD:
        n = struct.unpack_from(">I", b, p)[0]; p += 4; arr = []
        for _ in range(n):
            v, p = parse_item(b, p); arr.append(v)
        return arr, p
    raise ValueError(f"Unknown type 0x{t:02x} at {p - 1}")


def main() -> None:
    if not CACHE.is_file():
        print("Downloading", URL)
        CACHE.write_bytes(urllib.request.urlopen(URL, timeout=60).read())
    buf = gzip.decompress(CACHE.read_bytes())
    obj, end = parse_item(buf, 0)
    assert end == len(buf) and isinstance(obj, list) and len(obj) == 801

    # In cBpack, obj[0] is header, obj[1]..obj[799] correspond to -1cB (most frequent) .. -799cB (rare),
    # and obj[800] holds uncounted tokens. Traverse 1 -> 799 (highest frequency first).
    bucket_words: list[tuple[int, str]] = []
    seen: set[str] = set()
    for bucket in range(1, 800):
        arr = obj[bucket]
        if not arr:
            continue
        # Zipf scale: cB = -bucket, zipf = (-bucket + 900) / 100 = 9 - bucket/100.
        # bucket 1 -> zipf ~8.99, bucket 799 -> zipf ~1.01.
        weight = int(round(2 + 253 * max(0.0, min(1.0, (799 - bucket) / 650.0))))
        weight = max(2, min(255, weight))
        for w in arr:
            if isinstance(w, str) and is_clean_arabic(w) and w not in seen:
                seen.add(w)
                bucket_words.append((weight, w))
        if len(bucket_words) >= 45000:
            break

    ordered = bucket_words[:45000]
    OUT.parent.mkdir(parents=True, exist_ok=True)
    lines = [f"{w}\t{weight}" for weight, w in ordered]
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Wrote {OUT}: {len(lines):,} words, {OUT.stat().st_size:,} bytes")
    print("First 15:", lines[:15])
    wmap = {w: weight for weight, w in ordered}
    for probe in ["في", "فى", "لا", "لآ", "من", "على", "أمس", "رسائل", "إيميل", "أحمد", "إن", "شاء", "الله", "مرحبا", "السلام", "عليكم", "مدرسة", "مدرسه", "أية", "أيها", "اه", "آه"]:
        print(f"  {probe}: weight={wmap.get(probe)}")


if __name__ == "__main__":
    main()
