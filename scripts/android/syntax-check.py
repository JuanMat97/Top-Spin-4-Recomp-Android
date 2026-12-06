"""Chequeo de sintaxis de un .cpp de TS4 o del SDK perf con los flags reales del NDK.

Uso: python -I syntax-check.py <raiz_del_worktree> <ruta/relativa.cpp> [carpeta_build]
Toma el comando exacto de ninja para ese objeto, cambia la fuente por la del worktree,
antepone los -I del worktree, saca el PCH binario (deja el include de texto) y compila
con -fsyntax-only. Un .cpp nuevo de android/app/src/main/cpp usa los flags de android_main.cpp.
"""
import os
import pathlib
import subprocess
import sys


def _default_ninja():
    android_home = os.environ.get("ANDROID_HOME")
    if android_home:
        base_str = android_home.replace("\\", "/")
    else:
        local = os.environ.get("LOCALAPPDATA")
        if local:
            base_str = local.replace("\\", "/") + "/Android/Sdk"
        else:
            base_str = str(pathlib.Path.home()).replace("\\", "/") + "/Android/Sdk"
    base = pathlib.PurePosixPath(base_str)
    cmake_root = base / "cmake"
    try:
        entries = [p for p in pathlib.Path(str(cmake_root)).glob("*") if p.is_dir()]
    except OSError:
        entries = []
    cmakes = sorted(
        entries,
        key=lambda p: [(0, int(x)) if x.isdigit() else (1, x) for x in p.name.replace("-", ".").split(".")],
    )
    cmake_dir = cmakes[-1] if cmakes else pathlib.Path(str(cmake_root))
    exe = cmake_dir / "bin" / "ninja.exe"
    if exe.exists():
        return str(exe).replace("\\", "/")
    return str(cmake_dir / "bin" / "ninja").replace("\\", "/")


def _default_sdk():
    repo = pathlib.Path(__file__).resolve().parents[2]
    top_root = repo.parent.parent
    first = top_root / "sdk" / "rexglue-android-perf"
    second = repo.parent / "rexglue-sdk"
    if first.is_dir():
        chosen = first
    elif second.is_dir():
        chosen = second
    else:
        chosen = first
    return str(chosen).replace("\\", "/") + "/"


NINJA = os.environ.get("NINJA") or _default_ninja()
BASE = str(pathlib.Path(__file__).resolve().parents[2]).replace("\\", "/") + "/"
SDK = (os.environ.get("REXGLUE_SDK") or _default_sdk()).replace("\\", "/").rstrip("/") + "/"
DONANTE = "android/app/src/main/cpp/android_main.cpp"


def buscar(build, source):
    with open(build + "/build.ninja", encoding="utf-8") as f:
        for line in f:
            if not line.startswith("build ") or ".o: " not in line.replace("$:", ":"):
                continue
            norm = line.replace("$:", ":").rstrip(chr(10))
            outs, _, rest = norm[6:].partition(": ")
            parts = rest.split(" ")
            if len(parts) > 1 and parts[1] == source:
                return outs
    return None


def main():
    wt = sys.argv[1].replace(chr(92), "/").rstrip("/")
    rel = sys.argv[2].replace(chr(92), "/")
    base = BASE
    build = BASE + "out/android-native"
    if "rexglue-android-perf" in wt:
        base = SDK
    if len(sys.argv) > 3:
        build = sys.argv[3]
    source = base + rel
    target = buscar(build, source)
    if not target and rel.startswith("android/app/src/main/cpp/"):
        source = BASE + DONANTE
        target = buscar(build, source)
    if not target:
        print(f"No hay objeto para {rel} en {build}/build.ninja")
        return 2
    cmd = subprocess.run([NINJA, "-C", build, "-t", "commands", "-s", target],
                         capture_output=True, text=True, check=True).stdout.strip().splitlines()[-1]
    toks = cmd.split()
    out, i = [], 0
    while i < len(toks):
        t = toks[i]
        if t in ("-o", "-MF", "-MT"):
            i += 2
            continue
        if t == "-MD":
            i += 1
            continue
        if t == "-Xclang" and i + 1 < len(toks) and toks[i + 1] == "-include-pch":
            i += 4
            continue
        if t.startswith("-I"):
            inc = t[2:].replace(chr(92), "/")
            if inc.startswith(base) and wt + "/" != base:
                out.append("-I" + wt + "/" + inc[len(base):])
        out.append(t)
        i += 1
    out = [wt + "/" + rel if t.replace(chr(92), "/") == source else t for t in out]
    if "-c" in out:
        out.remove("-c")
    out.append("-fsyntax-only")
    r = subprocess.run(" ".join(out), shell=False, capture_output=True, text=True)
    sys.stdout.write(r.stdout[-6000:])
    sys.stderr.write(r.stderr[-6000:])
    print(f"syntax-check {rel}: {'OK' if r.returncode == 0 else 'ERROR'} (rc={r.returncode})")
    return r.returncode


if __name__ == "__main__":
    sys.exit(main())
