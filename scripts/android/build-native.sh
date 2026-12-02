#!/bin/bash
# Configura (si hace falta) y compila el nativo arm64 de TS4 contra el SDK perf, c++_shared.
set -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WT="${WT:-$(cd "$SCRIPT_DIR/../.." && pwd)}"
TOP_ROOT="${TOP_ROOT:-$(cd "$WT/../.." && pwd)}"
SDK_DIR="${SDK_DIR:-$(cygpath -m "$TOP_ROOT/sdk/rexglue-android-perf")}"
WT_WIN="$(cygpath -m "$WT")"
AS=C:/Users/juanm/AppData/Local/Android/Sdk
CMAKE=$AS/cmake/3.31.6/bin/cmake.exe
OUT=${OUT:-out/android-native}
cd $WT
if [ ! -f $OUT/build.ninja ] || [ ! -f $OUT/CMakeCache.txt ]; then
  "$CMAKE" -G Ninja -S android/app/src/main/cpp -B $OUT \
    -DCMAKE_MAKE_PROGRAM=$AS/cmake/3.31.6/bin/ninja.exe \
    -DCMAKE_TOOLCHAIN_FILE=$AS/ndk/28.2.13676358/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_shared \
    -DCMAKE_BUILD_TYPE=Release \
    "-DTOPSPIN4_SDK_DIR=$SDK_DIR" \
    "-DTOPSPIN4_XENOSRECOMP_THIRDPARTY=$WT_WIN/.tools/xenosrecomp/thirdparty" \
    -DTOPSPIN4_JOBS_RECOMP=4 $EXTRA_CMAKE || { echo "CONFIGURE FALLO"; exit 1; }
fi
[ -n "$SOLO_CONFIGURAR" ] && exit 0
start=$(date +%s)
"$CMAKE" --build $OUT 2>&1 | grep -E "error|Error|FAILED|warning: .*shared|^\[[0-9]+/[0-9]+\]" | awk 'NR%50==1 || /rror|FAILED/' 
rc=${PIPESTATUS[0]}
echo "BUILD rc=$rc en $(( $(date +%s) - start )) s"
exit $rc
