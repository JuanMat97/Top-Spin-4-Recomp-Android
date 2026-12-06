#!/usr/bin/env bash
# Builds the Top Spin 4 Android APK from your own game files, in one command.
#
# Usage:
#   bash scripts/android/build-apk.sh --gamedata <disc folder> --updatedata <TU1 folder> \
#        [--shaderpack <topspin4.shaderpack>] [--dry-run]
#
#   --gamedata    the extracted disc (the folder with default.xex, Loader_DLL.xex, Swing_DLL.xex)
#   --updatedata  the extracted Title Update 1 (default.xexp, Loader_DLL.xexp, Swing_DLL.xexp)
#   --shaderpack  topspin4.shaderpack for the Native renderer (made by the PC version's first start,
#                 in its cache/ folder); without it the APK falls back to the slower Classic renderer
#   --dry-run     check everything and print the steps without running them
#
# Needs: scripts/bootstrap.ps1 run once (rexglue codegen tool) and scripts/android/setup-sdk.sh.
# Output: out/apk/topspin4-android.apk
set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO="$(cd "$SCRIPT_DIR/../.." && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"

GAMEDATA="" UPDATEDATA="" SHADERPACK="" DRY=0
while [ $# -gt 0 ]; do
  case "$1" in
    --gamedata) GAMEDATA="$2"; shift 2 ;;
    --updatedata) UPDATEDATA="$2"; shift 2 ;;
    --shaderpack) SHADERPACK="$2"; shift 2 ;;
    --dry-run) DRY=1; shift ;;
    -h|--help) sed -n 2,15p "${BASH_SOURCE[0]}"; exit 0 ;;
    *) echo "Unknown argument: $1 (see --help)" >&2; exit 2 ;;
  esac
done
fail() { echo "error: $*" >&2; exit 1; }
step() { echo; echo "==> $*"; }
run() { if [ "$DRY" = 1 ]; then echo "   (dry run) $*"; else "$@"; fi; }

[ -n "$GAMEDATA" ] && [ -n "$UPDATEDATA" ] || fail "--gamedata and --updatedata are required (see --help)"
[ -d "$GAMEDATA" ] || fail "no such folder: $GAMEDATA"
[ -d "$UPDATEDATA" ] || fail "no such folder: $UPDATEDATA"
[ -z "$SHADERPACK" ] || [ -f "$SHADERPACK" ] || fail "no such file: $SHADERPACK"

step "Checking tools"
REXGLUE="$REPO/.tools/rexglue-0.10.0/win-amd64/bin/rexglue.exe"
[ -x "$REXGLUE" ] || fail "rexglue codegen not found: run  powershell -File scripts/bootstrap.ps1  first"
[ -d "$REXGLUE_SDK/src" ] || fail "ReXGlue SDK not found at $REXGLUE_SDK: run  bash scripts/android/setup-sdk.sh  first"
[ -n "$ANDROID_NDK_HOME" ] && [ -d "$ANDROID_NDK_HOME" ] || fail "Android NDK not found: install NDK 28 from the SDK Manager"
[ -x "$CMAKE" ] || fail "CMake not found under $ANDROID_HOME/cmake: install CMake 3.31 from the SDK Manager"
command -v java >/dev/null 2>&1 || [ -n "${JAVA_HOME:-}" ] || fail "JDK 17 not found (java on PATH or JAVA_HOME)"
echo "   SDK $REXGLUE_SDK"; echo "   NDK $ANDROID_NDK_HOME"

step "Checking your game files (Top Spin 4 + Title Update 1)"
sha() { sha256sum "$1" | cut -d' ' -f1 | tr a-f A-F; }
check() { # folder file expected-sha256
  local f="$1/$2"
  [ -f "$f" ] || fail "missing $f"
  [ "$(sha "$f")" = "$3" ] || fail "$2 is not the expected version (needs the retail disc and Title Update 1)"
  echo "   ok $2"
}
check "$GAMEDATA" default.xex 2D72E84FEAB9A84AC0E1239785A9AF1ED7B6E693CF39041F206A92AC9454CE28
check "$GAMEDATA" Loader_DLL.xex 8F9ED530C9CF32CF2AE33534BA1CA99E3ABDCF2F5859BC8F68658E23187FD092
check "$GAMEDATA" Swing_DLL.xex DFA71292F75A649773C280DE7BC2688E6E47E473ABA397C248FB4204C45FAC44
check "$UPDATEDATA" default.xexp 1BA6119F45561CA5B916E3D13DF81B6318B3A9AC89E8FD3DC8BF292D30BD3FC7
check "$UPDATEDATA" Loader_DLL.xexp 9666DF4D181DB804EB9B59994274A7075475BB5C433E7CB12D116B5FD310F657
check "$UPDATEDATA" Swing_DLL.xexp D5837EF967415ECD77547F3434CF8973F025BE8CB45E398FF7EECFD68A0726ED

step "Copying the executables to assets/ (never committed)"
run mkdir -p "$REPO/assets"
for f in default.xex Loader_DLL.xex Swing_DLL.xex; do run cp "$GAMEDATA/$f" "$REPO/assets/"; done
for f in default.xexp Loader_DLL.xexp Swing_DLL.xexp; do run cp "$UPDATEDATA/$f" "$REPO/assets/"; done

step "Recompiling the game's PowerPC code to C++ for ARM64 (generated-android/)"
cd "$REPO"
run "$REXGLUE" codegen topspin4_manifest_android.toml --ignore-stamp

step "Shader pack"
if [ -n "$SHADERPACK" ]; then
  run mkdir -p android/app/src/main/assets
  [ "$SHADERPACK" -ef android/app/src/main/assets/topspin4.shaderpack ] || run cp "$SHADERPACK" android/app/src/main/assets/topspin4.shaderpack
else
  echo "   none given: the APK will start on the Classic renderer (see README, Build it)"
fi

step "Compiling the native libraries (this is the long part)"
run bash "$SCRIPT_DIR/build-native.sh"

step "Packaging the APK"
run bash "$SCRIPT_DIR/empaquetar.sh"
run mkdir -p out/apk
run cp android/app/build/outputs/apk/release/app-release.apk out/apk/topspin4-android.apk

step "Done"
echo "   out/apk/topspin4-android.apk  (install it with: adb install -r out/apk/topspin4-android.apk)"
