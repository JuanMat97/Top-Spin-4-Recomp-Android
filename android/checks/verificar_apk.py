"""Comprueba definiciones DEX, no solo referencias a las clases solicitadas."""
import struct
import sys
import zipfile
from pathlib import Path


def u32(data, offset):
    return struct.unpack_from('<I', data, offset)[0]


def clases(data):
    strings_size, strings_off = struct.unpack_from('<II', data, 0x38)
    strings = []
    for i in range(strings_size):
        offset = u32(data, strings_off + i * 4)
        while data[offset] & 0x80:
            offset += 1
        offset += 1
        strings.append(data[offset:data.index(b'\0', offset)].decode('utf-8', errors='replace'))
    types_size, types_off = struct.unpack_from('<II', data, 0x40)
    types = [strings[u32(data, types_off + i * 4)] for i in range(types_size)]
    class_size, class_off = struct.unpack_from('<II', data, 0x60)
    return {types[u32(data, class_off + i * 32)] for i in range(class_size)}


apk = Path(sys.argv[1])
with zipfile.ZipFile(apk) as archivo:
    definidas = set()
    for nombre in archivo.namelist():
        if nombre.startswith('classes') and nombre.endswith('.dex'):
            definidas.update(clases(archivo.read(nombre)))
    for clase in ('Lorg/libsdl/app/SDLActivity;', 'Lcom/topspin4/recomp/GameActivity;'):
        assert clase in definidas, f'Falta la definición DEX de {clase}'
        print(f'DEX OK: {clase}')
    bibliotecas = [n for n in archivo.namelist() if n.startswith('lib/') and n.endswith('.so')]
    assert all(n.startswith('lib/arm64-v8a/') for n in bibliotecas), bibliotecas
    assert not any(n.endswith('.nfsp') for n in archivo.namelist())
print(f'APK OK: {apk} ({apk.stat().st_size:,} bytes)')
