#!/bin/bash
set -e -o pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=env.sh
source "$SCRIPT_DIR/env.sh"

APK=${1:-}
SEGUNDOS=${2:-90}
if [[ $APK =~ ^/([a-zA-Z])/(.*)$ ]]; then
  APK="${BASH_REMATCH[1]}:/${BASH_REMATCH[2]}"
fi

if (( $# > 2 )); then
  printf 'Uso: %s [apk] [segundos]\n' "$0" >&2
  exit 2
fi
if [[ ! $SEGUNDOS =~ ^[0-9]+$ || $SEGUNDOS =~ ^0+$ ]]; then
  printf 'La duración debe ser un entero mayor que cero.\n' >&2
  exit 2
fi
if ! command -v timeout >/dev/null 2>&1; then
  printf 'No se encontró timeout de Git Bash.\n' >&2
  exit 2
fi
if [[ $ADB == */* || $ADB == *:* ]]; then
  if [[ ! -f $ADB ]]; then
    printf 'No se encontró adb en: %s\n' "$ADB" >&2
    exit 2
  fi
elif ! command -v "$ADB" >/dev/null 2>&1; then
  printf 'No se encontró adb en PATH: %s\n' "$ADB" >&2
  exit 2
fi
if [[ -n $APK && ! -f $APK ]]; then
  printf 'No se encontró el APK: %s\n' "$APK" >&2
  exit 2
fi

case ${BASH_SOURCE[0]} in
  */*) CARPETA_SCRIPT=${BASH_SOURCE[0]%/*} ;;
  *) CARPETA_SCRIPT=. ;;
esac
RAIZ=$(cd "$CARPETA_SCRIPT/../.." && pwd)

if salida=$(MSYS_NO_PATHCONV=1 timeout 10s "$ADB" devices 2>&1); then
  :
else
  printf 'No se pudo consultar adb dentro de 10 segundos. Revisá adb y el dispositivo.\n' >&2
  printf '%s\n' "$salida" >&2
  exit 2
fi
DISPOSITIVO=$(printf '%s\n' "$salida" | awk '$2 == "device" { print $1; exit }')
if [[ -z $DISPOSITIVO ]]; then
  if printf '%s\n' "$salida" | grep -qi 'unauthorized'; then
    printf 'El dispositivo no está autorizado. Desbloqueá el Galaxy S23 y aceptá la depuración USB.\n' >&2
  elif printf '%s\n' "$salida" | grep -qi 'offline'; then
    printf 'El dispositivo aparece sin conexión. Reconectá el Galaxy S23 y volvé a intentar.\n' >&2
  else
    printf 'No hay ningún dispositivo Android conectado por adb.\n' >&2
  fi
  printf '%s\n' "$salida" >&2
  exit 2
fi

adb_run() {
  local limite=$1
  shift
  MSYS_NO_PATHCONV=1 timeout "${limite}s" "$ADB" -s "$DISPOSITIVO" "$@"
}

if [[ -n $APK ]]; then
  printf 'Instalando %s…\n' "$APK"
  if adb_run 180 install -r -d "$APK"; then
    :
  else
    estado=$?
    printf 'Falló la instalación del APK (código %s).\n' "$estado" >&2
    exit 1
  fi
fi

if adb_run 20 logcat -c; then
  :
else
  printf 'No se pudo limpiar logcat.\n' >&2
  exit 1
fi
if adb_run 20 shell am force-stop com.topspin4.recomp; then
  :
else
  printf 'No se pudo cerrar com.topspin4.recomp.\n' >&2
  exit 1
fi
if adb_run 60 shell am start -W -n com.topspin4.recomp/.SetupActivity --ez jugar_ya true; then
  :
else
  printf 'No se pudo iniciar la pantalla de juego.\n' >&2
  exit 1
fi

printf 'Midiendo durante %s segundos…\n' "$SEGUNDOS"
if MSYS_NO_PATHCONV=1 timeout --foreground "${SEGUNDOS}s" "$ADB" -s "$DISPOSITIVO" logcat -v time -s TS4PERF:I; then
  :
else
  estado=$?
  if (( estado != 124 )); then
    printf 'La lectura de rendimiento terminó con código %s; guardaré las capturas disponibles.\n' "$estado" >&2
  fi
fi

MARCA=$(date +%Y%m%d-%H%M%S)
CARPETA="$RAIZ/out/medidas/$MARCA"
mkdir -p "$CARPETA"
if ! adb_run 30 logcat -d > "$CARPETA/logcat.txt"; then
  printf 'No se pudo guardar logcat completo.\n' >&2
  exit 1
fi

REMOTO="/sdcard/ts4-medida-$MARCA.png"
if adb_run 30 shell screencap -p "$REMOTO"; then
  if (cd "$RAIZ" && adb_run 60 pull "$REMOTO" "out/medidas/$MARCA/captura.png"); then
    :
  else
    printf 'No se pudo copiar captura.png.\n' >&2
    adb_run 20 shell rm -f "$REMOTO" >/dev/null 2>&1 || true
    exit 1
  fi
else
  printf 'No se pudo tomar la captura de pantalla.\n' >&2
  adb_run 20 shell rm -f "$REMOTO" >/dev/null 2>&1 || true
  exit 1
fi
if ! adb_run 20 shell rm -f "$REMOTO" >/dev/null; then
  printf 'No se pudo borrar la captura temporal del teléfono.\n' >&2
  exit 1
fi
if ! adb_run 30 shell dumpsys thermalservice > "$CARPETA/termico.txt"; then
  printf 'No se pudo guardar el estado térmico.\n' >&2
  exit 1
fi

if grep -Eiq 'Fatal signal|SIGABRT|SIGSEGV| F DEBUG |ANR in com\.topspin4\.recomp(:|[[:space:]]|$)' "$CARPETA/logcat.txt"; then
  CRASH=sí
else
  CRASH=no
fi
read -r FPS_MEDIA FPS_MIN PEOR_MS MUESTRAS < <(awk '
  /TS4PERF/ {
    fps = peor = ""
    if (match($0, /fps=[0-9]+([.][0-9]+)?/)) fps = substr($0, RSTART + 4, RLENGTH - 4)
    if (match($0, /peor_ms=[0-9]+([.][0-9]+)?/)) peor = substr($0, RSTART + 8, RLENGTH - 8)
    if (fps != "" && peor != "") {
      f = fps + 0
      p = peor + 0
      suma += f
      if (muestras == 0 || f < minimo) minimo = f
      if (muestras == 0 || p > maximo) maximo = p
      muestras++
    }
  }
  END {
    if (muestras == 0) print "s/d s/d s/d 0"
    else printf "%.1f %.1f %.1f %d\n", suma / muestras, minimo, maximo, muestras
  }
' "$CARPETA/logcat.txt")
TERMICO=$(awk 'tolower($0) ~ /thermal status|mstatus/ { if (match($0, /-?[0-9]+/)) { print substr($0, RSTART, RLENGTH); exit } }' "$CARPETA/termico.txt")
if [[ -z $TERMICO ]]; then TERMICO=s/d; fi

FALTA_ISO=
if grep -Eiq 'eleg.*iso|iso.*(pendiente|no est.* disponible|no seleccionada|no se seleccion.*|falta|missing|not available|not selected|required)|missing.*iso|no.*iso|sin iso|select.*iso' "$CARPETA/logcat.txt"; then
  FALTA_ISO=' · falta elegir la ISO'
fi
printf 'crash: %s · fps media %s · fps mín %s · peor cuadro %s ms · térmico %s · muestras %s%s\n' \
  "$CRASH" "$FPS_MEDIA" "$FPS_MIN" "$PEOR_MS" "$TERMICO" "$MUESTRAS" "$FALTA_ISO"
printf 'Medidas guardadas en %s\n' "$CARPETA"
