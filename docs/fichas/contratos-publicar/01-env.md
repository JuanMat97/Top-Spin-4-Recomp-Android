Worktree: C:\Users\juanm\Documents\Projects\TopSpin\wt\android-port\.claude\worktrees\publicar-env   Rama: publicar-env
Tarea: Sacar las rutas personales hardcodeadas de los scripts de Android para que cualquiera pueda usarlos al clonar el repo público. Todas las rutas salen de variables de entorno con defaults razonables, definidas en un único archivo nuevo scripts/android/env.sh que los .sh cargan con `source`.
Detalle:
- env.sh define y exporta, respetando lo que ya venga del entorno:
  - ANDROID_HOME: default `$LOCALAPPDATA/Android/Sdk` (convertido con cygpath -m si existe cygpath), si no `$HOME/Android/Sdk`.
  - ANDROID_NDK_HOME: default la carpeta de versión más alta en `$ANDROID_HOME/ndk/*` (sort -V | tail -1).
  - CMAKE_DIR: default la versión más alta en `$ANDROID_HOME/cmake/*`; CMAKE=$CMAKE_DIR/bin/cmake(.exe si existe), NINJA=$CMAKE_DIR/bin/ninja(.exe si existe).
  - NDK_HOST: `windows-x86_64` si existe esa carpeta en el NDK, si no `linux-x86_64`, si no `darwin-x86_64`.
  - REXGLUE_SDK: default `$TOP_ROOT/sdk/rexglue-android-perf` si existe; si no `<carpeta padre del repo>/rexglue-sdk`. Mensaje claro si no existe ninguna.
  - ADB: default `adb` del PATH, si no `$ANDROID_HOME/platform-tools/adb(.exe)`.
  - ADB_SERIAL: sin default; helper `adb_cmd` que agrega `-s $ADB_SERIAL` solo si está definida.
- Reemplazar en build-native.sh, compilar-sdk.sh, compilar-src.sh, empaquetar.sh, probar-s23.sh, trace-menu.sh: AS/NINJA/CMAKE/NDK/SDK_BASE/SDK_DIR/ANDROID_HOME/ADB/SERIAL por las variables de env.sh. Mantener el comportamiento actual en la PC de Juan (los defaults deben dar las mismas rutas que hoy).
- empaquetar.sh: `prebuilt/windows-x86_64` pasa a `prebuilt/$NDK_HOST`; `./gradlew.bat` solo si existe y estamos en Windows, si no `./gradlew`.
- syntax-check.py: NINJA y SDK desde os.environ (NINJA, REXGLUE_SDK) con el mismo cálculo de default que env.sh (LOCALAPPDATA/Android/Sdk/cmake/<más alta>/bin/ninja[.exe]; SDK como hoy si existe).
- El ejemplo de uso de compilar-sdk.sh (línea 6) usa una ruta genérica: `../rexglue-sdk-mi-worktree`.
- No cambiar ninguna otra lógica. Comentarios en castellano como los actuales.
Archivos a tocar: scripts/android/env.sh (nuevo), scripts/android/build-native.sh, scripts/android/compilar-sdk.sh, scripts/android/compilar-src.sh, scripts/android/empaquetar.sh, scripts/android/probar-s23.sh, scripts/android/trace-menu.sh, scripts/android/syntax-check.py (no toques otros)
Leé solo: esos archivos enteros; scripts/publish_check.py
Ejemplo a imitar: scripts/android/build-native.sh:1-8 (estilo de variables con default `${X:-...}`)
Hecho cuando: `python scripts/publish_check.py --base HEAD` termina con «0 problem(s)»; `bash -n` pasa en todos los .sh; `bash -c 'source scripts/android/env.sh && echo $ANDROID_HOME $NINJA $REXGLUE_SDK'` imprime rutas sin error.
Verificá con: python scripts/publish_check.py --base HEAD && for f in scripts/android/*.sh; do bash -n "$f" || exit 1; done && python -m py_compile scripts/android/syntax-check.py && echo OK
