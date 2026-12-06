#!/bin/bash
# Copia las .so del build nativo (c++_shared) a jniLibs y arma el APK release por Gradle.
set -e -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"
WT=${WT:-$(cd "$SCRIPT_DIR/../.." && pwd)}
NDK="$ANDROID_NDK_HOME"
OUT=$WT/out/android-native
J=$WT/android/app/src/main/jniLibs/arm64-v8a
rm -rf "$J"; mkdir -p "$J"
for f in libmain.so librexruntime.so librexgpu-xenos.so libtopspin4_d3d_sink.so libtopspin4_Loader_DLL.so libtopspin4_Swing_DLL.so; do
  cp "$OUT/$f" "$J/"
done
cp "$NDK/toolchains/llvm/prebuilt/$NDK_HOST/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$J/"
# Hooks de libadrenotools (driver Turnip propio), si el SDK perf los compiló.
find "$OUT/rexglue-sdk" -name 'lib*hook*.so' -exec cp {} "$J/" \; 2>/dev/null || true
echo "jniLibs:"; ls -la "$J" | awk 'NR>3{printf "  %s %s\n", $5, $9}'
# Ninguna .so propia puede depender de libc++ estático ni faltar libc++_shared.
READELF="$NDK/toolchains/llvm/prebuilt/$NDK_HOST/bin/llvm-readelf"
[ -x "${READELF}.exe" ] && READELF="${READELF}.exe"
for f in "$J"/*.so; do
  "$READELF" -d "$f" | grep -q "libc++_shared" && echo "  NEEDED libc++_shared: $(basename $f)"
done
cd "$WT/android"
GRADLEW=./gradlew
if [ -f ./gradlew.bat ] && { [ "${OS:-}" = "Windows_NT" ] || command -v cygpath >/dev/null 2>&1; }; then
  GRADLEW=./gradlew.bat
fi
"$GRADLEW" assembleRelease -PtopspinNativoPrecompilado=true --console=plain 2>&1 | grep -E "BUILD|FAIL|error|What went wrong" | head -20
ls -la app/build/outputs/apk/release/*.apk | awk '{print $5, $9}'
