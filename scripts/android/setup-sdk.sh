#!/usr/bin/env bash
# Fetches the ReXGlue SDK at the pinned upstream commit and applies this port's Android patch.
# Usage: bash scripts/android/setup-sdk.sh [destination]   (default: ../rexglue-sdk next to this repo)
# Afterwards point the build at it: export REXGLUE_SDK=<destination>
set -euo pipefail
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
DEST="${1:-$(dirname "$REPO")/rexglue-sdk}"
BASE=$(sed -n 's/^base *= *//p' "$REPO/sdk/BASE")
ADRENO=$(sed -n 's/^libadrenotools *= *//p' "$REPO/sdk/BASE")

if [ ! -d "$DEST/.git" ]; then
  git clone https://github.com/rexglue/rexglue-sdk.git "$DEST"
fi
cd "$DEST"
if git rev-parse -q --verify refs/heads/android-ts4 >/dev/null; then
  echo "android-ts4 already exists in $DEST: nothing to do"
else
  git fetch -q origin "$BASE"
  git checkout -q -b android-ts4 "$BASE"
  git submodule update --init --recursive --depth 1
  git apply --index "$REPO/sdk/rexglue-android.patch"
  git -c user.name=setup-sdk -c user.email=setup-sdk@localhost commit -qm "Top Spin 4 Android patch"
fi
if [ ! -d thirdparty/libadrenotools/.git ]; then
  git clone -q https://github.com/bylaws/libadrenotools.git thirdparty/libadrenotools
  git -C thirdparty/libadrenotools checkout -q "$ADRENO"
  git -C thirdparty/libadrenotools submodule update --init --recursive --depth 1
fi
echo "SDK ready: export REXGLUE_SDK=\"$DEST\""
