#!/usr/bin/env bash
# Compila solo los objetos del port (src/) para Android, sin enlazar ni compilar
# el SDK ni el código recompilado: sirve para verificar cambios en un worktree
# nuevo sin el build completo. Configura como build-native.sh si hace falta.
# Uso: bash scripts/android/compilar-src.sh [filtro]   (filtro: parte de la ruta, p. ej. src/native)
set -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"
WT="$(cd "$SCRIPT_DIR/../.." && pwd)"
OUT=${OUT:-out/android-native}
cd "$WT"
if [ ! -f $OUT/build.ninja ] || [ ! -f $OUT/CMakeCache.txt ]; then
  SOLO_CONFIGURAR=1 OUT="$OUT" bash scripts/android/build-native.sh || exit 1
fi
if command -v cygpath >/dev/null 2>&1; then
  WT_MIXTO="$(cygpath -m "$WT" | sed -E 's#^([A-Za-z]):#\1_#')"
else
  WT_MIXTO="$WT"
fi
FILTRO="${1:-src/}"
mapfile -t OBJ < <(grep -oE "^build CMakeFiles/[^ :]*\.o" $OUT/build.ninja | sed 's/^build //' | grep -F "$WT_MIXTO/" | grep -F "$FILTRO")
[ ${#OBJ[@]} -gt 0 ] || { echo "Sin objetos para '$FILTRO' en $OUT"; exit 1; }
start=$(date +%s)
"$NINJA" -C $OUT "${OBJ[@]}" 2>&1 | grep -E "error|FAILED|^\[[0-9]+/[0-9]+\]" | awk 'NR%20==1 || /rror|FAILED/'
rc=${PIPESTATUS[0]}
echo "COMPILAR-SRC rc=$rc (${#OBJ[@]} objetos) en $(( $(date +%s) - start )) s"
exit $rc
