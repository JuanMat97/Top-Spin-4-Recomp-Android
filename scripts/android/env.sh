#!/usr/bin/env bash
# Rutas del toolchain Android y del SDK perf. Los .sh de scripts/android/ hacen source de este archivo.
# Cada variable se puede sobreescribir desde el entorno.

_TS4_ENV_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
_TS4_REPO="$(cd "$_TS4_ENV_DIR/../.." && pwd)"
TOP_ROOT="${TOP_ROOT:-$(cd "$_TS4_REPO/../.." && pwd)}"

# ANDROID_HOME
if [ -z "${ANDROID_HOME:-}" ]; then
  if [ -n "${LOCALAPPDATA:-}" ]; then
    if command -v cygpath >/dev/null 2>&1; then
      ANDROID_HOME="$(cygpath -m "$LOCALAPPDATA/Android/Sdk")"
    else
      ANDROID_HOME="$LOCALAPPDATA/Android/Sdk"
    fi
  else
    ANDROID_HOME="$HOME/Android/Sdk"
  fi
fi
export ANDROID_HOME

# ANDROID_NDK_HOME (versión más alta)
if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  ANDROID_NDK_HOME="$(ls -1d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -1)" || true
fi
export ANDROID_NDK_HOME

# CMAKE_DIR / CMAKE / NINJA (versión más alta)
if [ -z "${CMAKE_DIR:-}" ]; then
  CMAKE_DIR="$(ls -1d "$ANDROID_HOME"/cmake/* 2>/dev/null | sort -V | tail -1)" || true
fi
export CMAKE_DIR
if [ -z "${CMAKE:-}" ]; then
  if [ -x "$CMAKE_DIR/bin/cmake.exe" ]; then
    CMAKE="$CMAKE_DIR/bin/cmake.exe"
  else
    CMAKE="$CMAKE_DIR/bin/cmake"
  fi
fi
export CMAKE
if [ -z "${NINJA:-}" ]; then
  if [ -x "$CMAKE_DIR/bin/ninja.exe" ]; then
    NINJA="$CMAKE_DIR/bin/ninja.exe"
  else
    NINJA="$CMAKE_DIR/bin/ninja"
  fi
fi
export NINJA

# NDK_HOST
if [ -z "${NDK_HOST:-}" ]; then
  if [ -d "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64" ]; then
    NDK_HOST="windows-x86_64"
  elif [ -d "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64" ]; then
    NDK_HOST="linux-x86_64"
  elif [ -d "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/darwin-x86_64" ]; then
    NDK_HOST="darwin-x86_64"
  else
    NDK_HOST="windows-x86_64"
  fi
fi
export NDK_HOST

# REXGLUE_SDK
if [ -z "${REXGLUE_SDK:-}" ]; then
  if [ -d "$TOP_ROOT/sdk/rexglue-android-perf" ]; then
    REXGLUE_SDK="$TOP_ROOT/sdk/rexglue-android-perf"
  elif [ -d "$_TS4_REPO/../rexglue-sdk" ]; then
    REXGLUE_SDK="$(cd "$_TS4_REPO/../rexglue-sdk" && pwd)"
  else
    REXGLUE_SDK="$TOP_ROOT/sdk/rexglue-android-perf"
    echo "No se encontró el SDK de rexglue. Definí REXGLUE_SDK o ubicá el SDK en $TOP_ROOT/sdk/rexglue-android-perf o junto al repo como $_TS4_REPO/../rexglue-sdk." >&2
  fi
fi
export REXGLUE_SDK

# ADB
if [ -z "${ADB:-}" ]; then
  if command -v adb >/dev/null 2>&1; then
    ADB="adb"
  elif [ -x "$ANDROID_HOME/platform-tools/adb.exe" ]; then
    ADB="$ANDROID_HOME/platform-tools/adb.exe"
  elif [ -x "$ANDROID_HOME/platform-tools/adb" ]; then
    ADB="$ANDROID_HOME/platform-tools/adb"
  else
    ADB="adb"
  fi
fi
export ADB

# ADB_SERIAL: sin default. Helper que agrega -s solo si está definida.
adb_cmd() {
  if [ -n "${ADB_SERIAL:-}" ]; then
    "$ADB" -s "$ADB_SERIAL" "$@"
  else
    "$ADB" "$@"
  fi
}
export -f adb_cmd
