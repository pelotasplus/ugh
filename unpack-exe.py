#!/usr/bin/env python3
"""Unpack your copy of ugh.exe for development.

    ./unpack-exe.py PATH/TO/ugh.exe [OUT]

Writes game-data/ugh-unpacked.exe, or OUT. ugh.exe is packed with PKLITE; this
undoes it and rebuilds the plain DOS program. Needs Python 3, nothing else.
"""
import hashlib, os, struct, sys

HERE = os.path.dirname(os.path.abspath(__file__))
SHA1 = "17afd986a2b8fa6686fe30b8e89203fb3559d6b1"                  # of the unpacked program
HEADER = 0xA00                # size of the rebuilt MZ header
START = 0x330                 # packed stream in the file
# Code value -> length, for the three stages of the length code; 25 is the
# escape. Then code value -> high byte of the distance.
LEN1 = {0: 4, 2: 5, 3: 6, 4: 7, 10: 8, 11: 9, 12: 10}
LEN2 = {2: 11, 3: 12, 4: 25, 10: 13, 11: 14, 12: 15}
LEN3 = {2: 16, 3: 17, 4: 18, 10: 19, 11: 20, 12: 21, 13: 22, 14: 23, 15: 24}
HIGH = {0: 1, 1: 2, 4: 3, 5: 4, 6: 5, 7: 6, 16: 7, 17: 8, 18: 9, 19: 10, 20: 11, 21: 12, 22: 13}


def unpack(p):
    """Return (image, relocations, (ss, sp, cs, ip))."""
    at = START
    out = bytearray()

    def word():
        nonlocal at
        at += 2
        return p[at - 2] | p[at - 1] << 8

    def byte():
        nonlocal at
        at += 1
        return p[at - 1]

    bits, left = word(), 16

    def bit():                          # LSB first; refill as soon as empty
        nonlocal bits, left
        b, bits, left = bits & 1, bits >> 1, left - 1
        if not left:
            bits, left = word(), 16
        return b

    def length():
        v = bit() << 1
        v |= bit()
        if v >= 2:
            return v
        v = v << 1 | bit()
        if v == 0:
            return LEN1[0]
        v = v << 1 | bit()
        if v < 5:
            return LEN1[v]
        v = v << 1 | bit()
        if v <= 12:
            return LEN1[v]
        for t, last in ((LEN2, False), (LEN3, True)):
            v = (v & 3) << 1 | bit()
            if v >= 5:
                v = v << 1 | bit()
            if v < 5 or v <= 12 or last:
                return t[v]

    def high(n):
        if n == 2 or bit():
            return 0
        v = 0
        for _ in range(3):
            v = v << 1 | bit()
        if v >= 2:
            v = v << 1 | bit()
            if v >= 8:
                v = v << 1 | bit()
                if v >= 0x17:
                    return (v << 1 | bit()) & 0xdf
        return HIGH[v]

    while True:
        if not bit():
            out.append(byte())
            continue
        n = length()
        if n == 25:
            e = byte()
            if e == 0xff:
                break
            if e == 0xfe:               # segment step, nothing to copy
                continue
            n += e
        h = high(n)
        d = h << 8 | byte()
        assert 0 < d <= len(out), "bad distance %d at %d" % (d, len(out))
        for _ in range(n):
            out.append(out[-d])
    rel = []
    while True:
        n = byte()
        if not n:
            break
        s = word()
        rel += [(s, word()) for _ in range(n)]
    return bytes(out), rel, (word(), word(), word(), word())


def rebuild(packed):
    """The whole unpacked .exe."""
    image, relocations, (ss, sp, cs, ip) = unpack(packed)
    size = HEADER + len(image)
    head = struct.pack("<2s13H", b"MZ", size % 512, (size + 511) // 512, len(relocations), HEADER // 16,
                       0x11, 0xFFFF, ss, sp, 0, ip, cs, 0x3E, 0)
    head += bytes.fromhex("0100fb506a72")   # the linker's mark
    head = head.ljust(0x3E, b"\0") + b"".join(struct.pack("<HH", ofs, seg) for seg, ofs in relocations)
    return head.ljust(HEADER, b"\0") + image


def main(args):
    if len(args) not in (1, 2) or args[0].startswith("-"):
        print(__doc__)
        return 2
    out = args[1] if len(args) == 2 else os.path.join(HERE, "game-data", "ugh-unpacked.exe")
    try:
        with open(args[0], "rb") as f:
            packed = f.read()
    except OSError as e:
        return "cannot read %s: %s" % (args[0], e.strerror)
    if hashlib.sha1(packed).hexdigest() == SHA1:
        exe = packed                        # already unpacked
    elif b"PKLITE" not in packed[:0x50]:
        return "%s is not the PKLITE-packed ugh.exe" % args[0]
    else:
        try:
            exe = rebuild(packed)
        except (IndexError, AssertionError, KeyError, TypeError, struct.error):
            exe = b""
    if hashlib.sha1(exe).hexdigest() != SHA1:
        return "%s is not the known release of Ugh! (1992)" % args[0]
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with open(out, "wb") as f:
        f.write(exe)
    print("wrote %s, %d bytes" % (out, len(exe)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
