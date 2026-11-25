#!/bin/bash
# Copia las .so del build nativo (c++_shared) a jniLibs y arma el APK release por Gradle.
set -e -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WT=${WT:-$(cd "$SCRIPT_DIR/../.." && pwd)}
NDK=/c/Users/juanm/AppData/Local/Android/Sdk/ndk/28.2.13676358
OUT=$WT/out/android-native
J=$WT/android/app/src/main/jniLibs/arm64-v8a
rm -rf "$J"; mkdir -p "$J"
for f in libmain.so librexruntime.so librexgpu-xenos.so libtopspin4_d3d_sink.so libtopspin4_Loader_DLL.so libtopspin4_Swing_DLL.so; do
  cp "$OUT/$f" "$J/"
done
cp "$NDK/toolchains/llvm/prebuilt/windows-x86_64/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so" "$J/"
# Hooks de libadrenotools (driver Turnip propio), si el SDK perf los compiló.
find "$OUT/rexglue-sdk" -name 'lib*hook*.so' -exec cp {} "$J/" \; 2>/dev/null || true
echo "jniLibs:"; ls -la "$J" | awk 'NR>3{printf "  %s %s\n", $5, $9}'
# Ninguna .so propia puede depender de libc++ estático ni faltar libc++_shared.
for f in "$J"/*.so; do
  "$NDK/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-readelf.exe" -d "$f" | grep -q "libc++_shared" && echo "  NEEDED libc++_shared: $(basename $f)"
done
cd "$WT/android"; export ANDROID_HOME=C:/Users/juanm/AppData/Local/Android/Sdk
./gradlew.bat assembleRelease -PtopspinNativoPrecompilado=true --console=plain 2>&1 | grep -E "BUILD|FAIL|error|What went wrong" | head -20
ls -la app/build/outputs/apk/release/*.apk | awk '{print $5, $9}'
