"""Merge extra shader packs (e.g. converted top-ups) into a base pack: base wins on duplicates.

Usage: python scripts/merge_shader_packs.py <base.shaderpack> <extra.shaderpack>... <output>
Layout as src/native/shader_pack.h describes (one zstd frame with the smol-v streams).
"""
import struct
import sys

import zstandard


def read(path):
    d = open(path, "rb").read()
    magic, ver, conv, nsh, nsl, csz, dsz = struct.unpack_from("<4sIQIIII", d, 0)
    assert magic == b"WWSP" and ver == 1, path
    off = 32
    shaders = [struct.unpack_from("<QIIII", d, off + i * 24) for i in range(nsh)]
    off += nsh * 24
    slots = [struct.unpack_from("<QII", d, off + i * 16) for i in range(nsl)]
    off += nsl * 16
    spirv = zstandard.ZstdDecompressor().decompress(d[off:off + csz], max_output_size=dsz)
    assert len(spirv) == dsz, path
    return conv, shaders, slots, spirv


def main(argv):
    base, extras, output = argv[0], argv[1:-1], argv[-1]
    conv, shaders, slots, spirv = read(base)
    spirv = bytearray(spirv)
    have = {s[0] for s in shaders}
    have_slots = {s[0] for s in slots}
    for path in extras:
        econv, eshaders, eslots, espirv = read(path)
        assert econv == conv, f"{path}: converter id differs"
        for h, o, n, mask, r in eshaders:
            if h in have:
                continue
            shaders.append((h, len(spirv), n, mask, r))
            spirv += espirv[o:o + n]
            have.add(h)
        slots += [s for s in eslots if s[0] not in have_slots]
        have_slots |= {s[0] for s in eslots}
    compressed = zstandard.ZstdCompressor(level=19).compress(bytes(spirv))
    out = bytearray(b"WWSP") + struct.pack("<IQIIII", 1, conv, len(shaders), len(slots),
                                           len(compressed), len(spirv))
    for s in sorted(shaders):
        out += struct.pack("<QIIII", *s)
    for s in sorted(slots):
        out += struct.pack("<QII", *s)
    out += compressed
    open(output, "wb").write(out)
    print(f"{len(shaders)} shaders, {len(slots)} slots, {len(out)} bytes: {output}")


if __name__ == "__main__":
    main(sys.argv[1:])
