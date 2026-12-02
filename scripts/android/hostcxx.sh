#!/bin/bash
# Compila un programa C++ de host (Windows x64) con el LLVM y el MSVC portátiles de .tools.
# Uso: bash hostcxx.sh <salida.exe> <fuentes.cpp...> [-I... -D...]
T="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/.tools"
M="$T/msvc/VC/Tools/MSVC/14.44.35207"
K="$T/msvc/Windows Kits/10"
V=10.0.26100.0
out="$1"; shift
"$T/llvm-21.1.8/bin/clang++.exe" --target=x86_64-pc-windows-msvc -std=c++20 -O1 -fuse-ld=lld \
  -isystem "$M/include" -isystem "$K/Include/$V/ucrt" -isystem "$K/Include/$V/shared" -isystem "$K/Include/$V/um" \
  -L "$M/lib/x64" -L "$K/Lib/$V/ucrt/x64" -L "$K/Lib/$V/um/x64" -o "$out" "$@"
