#!/usr/bin/env bash
# Compila (solo sintaxis) archivos de un worktree del SDK rexglue con los mismos flags del
# build nativo de Android (out/android-native de android-port, que apunta a sdk/rexglue-android-perf).
# Sirve para que un obrero verifique cambios en un worktree del SDK sin el build completo.
# Uso: bash scripts/android/compilar-sdk.sh <raiz del worktree del SDK> <archivo.cpp relativo> [...]
#   p. ej. bash scripts/android/compilar-sdk.sh ../rexglue-sdk-mi-worktree src/audio/sdl/sdl_audio_driver.cpp
set -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"
WT="$(cd "$SCRIPT_DIR/../.." && pwd)"
OUT="$WT/out/android-native"
if command -v cygpath >/dev/null 2>&1; then
  SDK_BASE="$(cygpath -m "$REXGLUE_SDK")"
  SDK_WT="$(cygpath -m "$1")"
else
  SDK_BASE="$REXGLUE_SDK"
  SDK_WT="$1"
fi
shift
[ -d "$SDK_WT/src" ] || { echo "No es un SDK: $SDK_WT"; exit 2; }
[ $# -gt 0 ] || { echo "Falta al menos un archivo .cpp"; exit 2; }
rc=0
for rel in "$@"; do
  base_name="$(basename "$rel")"
  # Objeto del build cuyo nombre termina en el archivo pedido.
  obj="$("$NINJA" -C "$OUT" -t targets all 2>/dev/null | grep -oE "^[^:]*${rel//\//\\/}\.o|^[^:]*/${base_name}\.o" | grep -F "$base_name" | head -1)"
  if [ -z "$obj" ]; then echo "SIN OBJETO: $rel"; rc=1; continue; fi
  cmd="$("$NINJA" -C "$OUT" -t commands "$obj" 2>/dev/null | tail -1)"
  # Rutas del SDK base -> worktree; sin salida, dependencias ni PCH (incluye los headers del SDK base): solo sintaxis.
  # Solo src/ e include/: thirdparty (submódulos, sin checkout en el worktree) sale del SDK base.
  cmd="${cmd//$SDK_BASE\/src/$SDK_WT/src}"; cmd="${cmd//$SDK_BASE\/include/$SDK_WT/include}"
  cmd="$(echo "$cmd" | sed -E 's# -o [^ ]+# -fsyntax-only#; s# -MD -MT [^ ]+ -MF [^ ]+##; s# -MD##; s# -MT [^ ]+##; s# -MF [^ ]+##; s# -Xclang -include-pch -Xclang [^ ]+##; s# -Xclang -include -Xclang [^ ]+cmake_pch[^ ]*##')"
  echo "== $rel"
  # El primer token es clang++.exe con barras de Windows; el resto va a un archivo de respuesta
  # (clang lo lee con las reglas de Windows, igual que ninja), sin pasar por eval de bash.
  cc="${cmd%% *}"; rsp="$(mktemp)"; printf '%s' "${cmd#* }" > "$rsp"
  (cd "$OUT" && "$(cygpath -u "$cc")" "@$(cygpath -m "$rsp")") 2>&1 | grep -E "${FILTRO:-error}" | head -${LINEAS:-30}
  r=${PIPESTATUS[0]}; rm -f "$rsp"
  [ "$r" -eq 0 ] && echo "OK $rel" || { echo "FALLO $rel (rc=$r)"; rc=1; }
done
echo "COMPILAR-SDK rc=$rc"
exit $rc
