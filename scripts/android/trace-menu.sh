#!/bin/bash
# Lleva el juego solo al menú principal (Swing, pantalla ancha) y traza un cuadro del menú:
# cada dibujo con target, viewport, scissor, blend y hashes vs/ps (TRACE de native_renderer.cpp).
# Sirve para encontrar el fondo 2D del menú, que con 1544 de ancho no llega a los costados.
# Uso: bash scripts/android/trace-menu.sh [cuadro=3600] [segundos=95]
# Deja out/medidas/menu-<fecha>/: captura antes y después del cuadro, log completo y trace.
# Mientras corre el guion el táctil no responde (el guion maneja el mando 1).
set -e -o pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"
CUADRO=${1:-3600}
SEGUNDOS=${2:-95}
D=/sdcard/Android/data/com.topspin4.recomp/files
WT="$(cd "$SCRIPT_DIR/../.." && pwd)"
OUT="$WT/out/medidas/menu-$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT"
# START en el Loader (300/420/900: intros y título), START a 3000 con la práctica cargada.
adb_cmd shell "printf 'at 300\npress START\nat 420\npress START\nat 900\npress START\nat 3000\npress START\n' > $D/menu-trace.txt"
adb_cmd shell "am force-stop com.topspin4.recomp; input keyevent KEYCODE_WAKEUP; am start -n com.topspin4.recomp/.SetupActivity --ez jugar_ya true --esa cvars_extra --ts4_input_script=$D/menu-trace.txt,--ts4_native_trace_frame=$CUADRO" | tail -1
sleep "$SEGUNDOS"
adb_cmd exec-out screencap -p > "$OUT/menu.png"
adb_cmd shell "su -c 'cat \$(ls -t /data/data/com.topspin4.recomp/files/logs/*.log | head -1)'" > "$OUT/juego.log"
grep -E "native trace|middle 16:9|full width|depth_draws" "$OUT/juego.log" > "$OUT/trace.log" || true
adb_cmd shell am force-stop com.topspin4.recomp
echo "trace: $(grep -c 'native trace' "$OUT/trace.log" || true) líneas en $OUT"
