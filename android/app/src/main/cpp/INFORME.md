# Top Spin 4: compilación nativa Android

Configuración: NDK 28.2.13676358, arm64-v8a, android-29, C++23, Release y Xenos/Vulkan.
El CMake de Android es independiente del de Windows. Usa exclusivamente los tres
`sources.cmake` de `generated-android/`, con PCH, `-gline-tables-only` y un pool común
de cuatro compilaciones. El SDK, el plugin Xenos y los hooks de Turnip se construyen
desde el SDK parcheado indicado por `TOPSPIN4_SDK_DIR`.

## Archivos de src/ y motivo

| Archivo | Cambio |
| --- | --- |
| `main.cpp` | Selecciona el encabezado Boot de Android sin incluir `generated/` de escritorio. |
| `crash_report.cpp` | Encierra DbgHelp, minidumps y procesos Win32 en `_WIN32`; agrega stubs. |
| `frame_dumps.cpp` | Conserva los volcados y RenderDoc en Windows; agrega stubs del observador en Android. |
| `relaunch.cpp` | Conserva el relanzamiento Win32 y agrega stubs para el ciclo de vida Android. |
| `not_set_up.cpp` | Conserva el launcher/MessageBox Win32; Android informa el error y termina. |
| `native/topup_converter.cpp` | Conserva el conversor externo Win32 y agrega stubs sin procesos externos. |
| `settings/schema_export.cpp` | Conserva la exportación por argv/consola Win32; agrega un stub. |
| `achievement_toast.cpp` | Protege las fuentes de Windows; el audio WinMM ya estaba protegido. |
| `settings/settings_page.cpp` | Protege la fuente de `C:/Windows`; Android conserva el fallback de ImGui. |
| `user_paths.cpp` | Resuelve datos escribibles en el almacenamiento interno de SDL en Android. |
| `user_paths.h` | Acepta `content://` o ISO sin marcador ni carpeta de actualización, solo en Android. |
| `topspin4_app.h` | Selecciona Xenos/Classic en el build Android. |
| `remapped_input.cpp` | Instala la mezcla táctil antes del remapeo existente del jugador 1, solo en Android. |
| `android_touch_input.h/.cpp` | Puente JNI y dispositivo del jugador 1: botones OR, gatillos máximos y sticks de mayor magnitud; conserva los otros mandos. La mezcla de botones usa asignación compatible con el campo big endian del runtime. |

`fault_log.cpp` ya tiene guardas `_WIN32` y un stub, por lo que no requiere cambios.
`topspin4.rc` queda fuera del target Android. Las implementaciones de Windows se conservan.

## Contrato JNI con Java

Clase: `com.topspin4.recomp.TouchControllerBridge`.

- `static native void setState(int buttons, float leftX, float leftY, float rightX, float rightY, float leftTrigger, float rightTrigger)`.
- `static native void resetState()`.

Los bits de botones son los 15 índices SDL de NFSMW; Guide no se traduce a un botón XInput.
Los sticks reciben valores entre -1 y 1, con Y positiva hacia abajo; los gatillos, entre 0 y 1.
`buttons < 0` libera todo el estado, incluso ejes y gatillos. El estado está protegido por mutex.
El dispositivo virtual ocupa el primer lugar aun sin mando físico; el primer mando físico se
mezcla con él antes de los bindings y del filtro Back+Start.

## Verificación

Continuación del 05/11/2026: se confirmó `.trabajo/codegen-listo` antes de ejecutar
el comando. zstd y smol-v ya estaban preparados y ambos compilaron. Se conservó
el trabajo anterior; no se reescribió el port ni se compiló código de `generated/`.

Se ejecutaron la configuración exacta del contrato y, solo si pasó, el build
`cmake.exe --build out/android-native -j 8`. La configuración pasó en todos los
intentos: CMake 3.31.6, Ninja del SDK Android, NDK 28.2.13676358, `arm64-v8a`,
`android-29`, Release, C++23, Vulkan ON, D3D12 OFF y Tracy OFF. El SDK informó
`0.10.0.2-dev.gb2f79d4`, Clang 19.0.1 y targets compartidos para runtime y Xenos.

El primer intento dentro del sandbox dejó Ninja detenido sin compiladores
activos; se detuvieron exclusivamente sus dos procesos propios a los 64,2 s y
se repitió el comando con permisos elevados, como pide el contrato.

| Ejecución elevada | Configuración + build | Resultado |
| --- | ---: | --- |
| Inicial, 01:52:37 | 463,5 s | `android_touch_input.cpp:97`: el campo big endian de botones no admite `\|=`. Se corrigió a `pad.buttons = pad.buttons \| g_touch.buttons`. |
| Reintento 1, 02:01:14 | 48,8 s | El puente táctil compiló. Falló `pipelines.cpp` por `std::jthread` y `std::stop_token` no habilitados en libc++. |
| Reintento 2, 02:03:25 | 62,6 s | Compilaron `pipelines.cpp` y `textures.cpp`. Falló `write_watch.cpp` por ausencia de `std::atomic_ref`. |

Para el segundo reintento se agregó `_LIBCPP_ENABLE_EXPERIMENTAL` únicamente al
target Android `main`, sin cambiar las fuentes de los workers ni el build Windows.
Es la opción documentada por [libc++ 19](https://releases.llvm.org/19.1.0/projects/libcxx/docs/UsingLibcxx.html#enabling-experimental-c-library-features)
para habilitar esas funciones. No se agregaron dependencias.

Tiempo acumulado de configuración + compilación elevada: **574,9 s (9 min 34,9 s)**.
El último build duró **60,8 s**, además de la configuración. Los objetos generados
que compilaron quedan disponibles para continuar incrementalmente.

Error final, en `src/native/write_watch.cpp:33` y `:47`:

```text
error: no member named 'atomic_ref' in namespace 'std'
ninja: build stopped: subcommand failed.
```

Se detuvo el trabajo después de los **dos reintentos** exigidos por las reglas del
kit. No se modificó `write_watch.cpp`. Para continuar hay que resolver ese uso de
`atomic_ref` para Android conservando la sincronización del seguimiento de escrituras.
Logs: `out/android-native/verification.log`, `verification-retry-1.log` y
`verification-retry-2.log`.

Artefactos presentes en `out/android-native/`:

| Biblioteca | Tamaño | Comprobación |
| --- | ---: | --- |
| `librexruntime.so` | 98.274.704 bytes | `llvm-readelf -h`: ELF64, DYN, AArch64. |
| `libtopspin4_d3d_sink.so` | 42.520 bytes | Generada durante el build. |

**Faltan `libmain.so` y `librexgpu-xenos.so`; el criterio de entrega no está cumplido.**
Quedan sin verificar el enlace completo, todos los scopes guest, los símbolos JNI
exportados, la carga de módulos y Turnip, y que `libmain.so` supere 50 MB.
No se ejecutó el juego en un dispositivo. No se hicieron commits ni push.
