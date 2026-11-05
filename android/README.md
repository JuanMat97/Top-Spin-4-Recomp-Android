# Top Spin 4 · Android

Aplicación `com.topspin4.recomp`, exclusivamente con ReXGlue y GPU Xenos/Vulkan.
No incluye ISO ni datos del juego. La ISO se abre con SAF y permiso persistente,
sin copiarla. Title Update 1 se importa a almacenamiento privado y se verifica
antes de instalarla.

## Compilación

AGP 9.0.1, Gradle 9.1.0, Java 17, compileSdk 36, minSdk 26, targetSdk 35,
NDK 28.2.13676358 y CMake 3.31.6. Solo `arm64-v8a`, R8 apagado y JNI legacy.

Configurá `ANDROID_HOME` con el SDK Android instalado. El SDK de ReXGlue se
busca por defecto en `H:/Projects/TopSpin/sdk/rexglue-android`; se puede cambiar
con `-Ptopspin4.sdk=<raíz del SDK>`. El sourceSet compila directamente las clases
Java de `thirdparty/sdl3/android-project/app/src/main/java`, incluida SDLActivity.
La configuración falla con un mensaje explícito si falta ese archivo.

```powershell
cd android
.\gradlew.bat assembleRelease -PtopspinSinNativo=true
```

Este APK permite verificar Java y configurar la app; Jugar informa que hace
falta la compilación con Xenos. El APK queda en
`app/build/outputs/apk/release/app-release.apk`, firmado con la clave debug local.
Sin esa propiedad se usa `app/src/main/cpp/CMakeLists.txt`, aportado por el obrero
del motor. CMake recibe `TOPSPIN4_REPO`, `TOPSPIN4_SDK`, `ANDROID_STL=c++_shared`,
`CMAKE_BUILD_TYPE=Release` y `REX_BUILD_DIAGNOSTICS=OFF`.

## Pantallas

| Pantalla | Funciones |
| --- | --- |
| Jugar / SetupActivity | Selección SAF de ISO, permiso persistente, importación TU1, estado y arranque. |
| Ajustes | Resolución interna 1×/2×, MSAA apagado/2×/4×, vsync y 30/60/90/120 FPS o sin límite. |
| Controles | Información de mando físico y acceso al editor táctil. |
| Driver (Turnip) | Driver del sistema o ZIP importado con meta.json y biblioteca ELF ARM64. |
| EditorTactilActivity | Arrastrar controles; selección y movimiento con botones, tamaño, opacidad, restaurar, cancelar y guardar. |
| GameActivity | SDL en proceso `:juego`, horizontal e inmersivo, con el modo de pantalla de mayor tasa. |

El mando táctil incluye stick izquierdo, A/B/X/Y, LT/RT, LB/RB, Start y Back.
Solo se oculta automáticamente cuando se detecta un mando conectado. Escucha
InputManager y conexión/desconexión USB; contempla DualShock 4 por fuentes de
gamepad/joystick y por sus identificadores USB cuando SDL HIDAPI toma el dispositivo.
Desconectar el último mando restaura el overlay. Pausar o perder la vista limpia
los botones y ejes. El editor sigue visible aunque haya un mando.

## Argumentos y JNI

SetupActivity entrega a GameActivity una instantánea de los ajustes en el Intent,
para evitar preferencias desactualizadas entre procesos. GameActivity carga, en
este orden, `rexruntime`, `rexgpu-xenos` y `main`, y pasa a SDL un array de argumentos
sin shell ni comillas agregadas:

| Argumento | Valor |
| --- | --- |
| `--game_data_root` | URI `content://` de la ISO, sin copiarla. |
| `--update_data_root` | `files/updatedata`. |
| `--user_data_root` | `files/userdata`. |
| `--cache_root` | `cache/xenos`. |
| `--gpu_plugin` | `xenos`. |
| `--gpu_backend` | `vulkan`. |
| `--fullscreen` | `true`. |
| `--resolution_scale` | `1` o `2`. |
| `--gpu_sin_msaa` | `true` si MSAA está apagado. |
| `--gpu_msaa_muestras` | Muestras solicitadas; se ignora si MSAA está apagado. |
| `--vsync` | `true` o `false`. |
| `--framerate_limit` | `30`, `60`, `90`, `120` o `0` (sin límite). |
| `--android_native_lib_dir` | `ApplicationInfo.nativeLibraryDir`, con JNI legacy. |
| `--android_tmp_dir` | Caché privada de Android. |
| `--android_gpu_driver_dir` | Carpeta privada del ZIP importado, con `/` final; solo con driver importado activo. |
| `--android_gpu_driver_name` | `libraryName` de meta.json; solo con driver importado activo. |

El nativo abre la ISO mediante
`GameActivity.openContentFd(String uri, String mode): ParcelFileDescriptor`;
el puente solo acepta lectura. El descriptor debe permanecer abierto mientras
lo use el montaje nativo.

El puente táctil declara esta firma para que la implemente el C++ de Xenos:

```java
public static native void setState(int buttons, float leftX, float leftY,
    float rightX, float rightY, float leftTrigger, float rightTrigger);
```

Símbolo JNI: `Java_com_topspin4_recomp_TouchControllerBridge_setState`.
Máscaras SDL_GamepadButton: A/B/X/Y = bits 0/1/2/3, Back = 4, Start = 6,
LB/RB = 9/10. `buttons=-1` desconecta el mando virtual. Sticks en `[-1,1]`,
Y positiva hacia abajo; gatillos en `[0,1]`. El stick derecho va en cero.
Los cvars de gráficos, vsync, límite de FPS y adrenotools deben estar
implementados por el SDK/motor para que sus ajustes tengan efecto.

## Title Update 1

Archivo esperado: `TU_1A5822P_000000C000000.0000000000083`.
Se porta el lector STFS de `scripts/stfs_extract.py`: paquetes CON/LIVE/PIRS de
solo lectura, tablas intercaladas de tres niveles, cadenas no consecutivas,
directorios y tamaño de archivo. Se rechazan rutas inseguras, ciclos, padres
inválidos, paquetes truncados y salidas excesivas. La TU se procesa fuera del
hilo de interfaz, con copia temporal del paquete (máximo 512 MiB) y limpieza.
La ISO nunca pasa por ese flujo.

SHA-256 obligatorios, iguales a `scripts/build.ps1:130-132`:

| Archivo | SHA-256 |
| --- | --- |
| default.xexp | `1BA6119F45561CA5B916E3D13DF81B6318B3A9AC89E8FD3DC8BF292D30BD3FC7` |
| Loader_DLL.xexp | `9666DF4D181DB804EB9B59994274A7075475BB5C433E7CB12D116B5FD310F657` |
| Swing_DLL.xexp | `D5837EF967415ECD77547F3434CF8973F025BE8CB45E398FF7EECFD68A0726ED` |

La verificación precede al reemplazo de `files/updatedata`. Una importación
inválida deja intacta la instalación anterior; el arranque recupera un respaldo
si hubo una interrupción durante el cambio de carpeta. Se vuelven a comprobar
los hashes antes de jugar. El ZIP de Turnip también usa instalación con respaldo,
límites de tamaño y rutas confinadas a su carpeta privada.

## Verificaciones adicionales

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\checks\verificar.ps1
python .\checks\verificar_apk.py .\app\build\outputs\apk\release\app-release.apk
```

El primer comando usa paquetes STFS sintéticos, sin datos del juego. El segundo
comprueba definiciones en la tabla class_defs del DEX, incluidas SDLActivity y
GameActivity, y las ABI de las bibliotecas empaquetadas. El build sin nativo no
valida el enlace JNI, la ejecución del juego, mandos, modos de pantalla ni los
cvars en un dispositivo real.
