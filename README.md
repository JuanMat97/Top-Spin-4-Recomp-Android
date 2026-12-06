<p align="center">
  <img src="docs/images/banner.jpg" alt="Top Spin 4 Recomp for Android" width="100%">
</p>

<h1 align="center">Top Spin 4 Recomp · Android</h1>

<p align="center">
  <b>Top Spin 4 (Xbox 360, 2011) running natively on Android phones, at 60 fps.</b><br>
  An unofficial ARM64 port of <a href="https://github.com/shaneomac1337/Top-Spin-4-Recomp">Top-Spin-4-Recomp</a>, statically recompiled with <a href="https://github.com/rexglue/rexglue-sdk">ReXGlue</a> and drawn with Vulkan.
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%208%2B%20·%20arm64-3DDC84?logo=android&logoColor=white">
  <img alt="Renderer" src="https://img.shields.io/badge/renderer-Vulkan-AC162C?logo=vulkan&logoColor=white">
  <img alt="Tested" src="https://img.shields.io/badge/tested-Galaxy%20S23%20Ultra%20·%20Adreno%20740-1428A0?logo=samsung&logoColor=white">
  <img alt="License" src="https://img.shields.io/badge/license-GPL--3.0%20(port%20code)-blue">
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#status">Status</a> ·
  <a href="#build-it">Build it</a> ·
  <a href="#faq">FAQ</a> ·
  <a href="#en-español">Español</a> ·
  <a href="#credits">Credits</a>
</p>

<p align="center">
  <img src="docs/images/android/match-hard-court.jpg" alt="Exhibition match on Rod Laver Arena, Australian Open, on a Galaxy S23 Ultra" width="100%">
</p>

<table>
  <tr>
    <td width="33%"><img src="docs/images/android/launcher.jpg" alt="Tile launcher: Play, Settings, Saves, Controls, Driver"></td>
    <td width="33%"><img src="docs/images/android/main-menu.jpg" alt="Main menu with the port's PORT SETTINGS and EXIT TO LAUNCHER rows"></td>
    <td width="33%"><img src="docs/images/android/match-grass-touch.jpg" alt="Grass court match with the touch controls"></td>
  </tr>
  <tr>
    <td align="center"><sub>Tile launcher</sub></td>
    <td align="center"><sub>Main menu with the port's own rows</sub></td>
    <td align="center"><sub>Touch controls</sub></td>
  </tr>
</table>
<p align="center"><sub>Real screenshots from a Galaxy S23 Ultra, played in 16:9 with a controller.</sub></p>

> [!IMPORTANT]
> **No game files, no game code, no APKs.** This repository holds source code only. You need your own
> Top Spin 4 disc and Title Update 1, dumped from your own Xbox 360. Please don't ask for game files
> in the issues.

## How it works

It's not an emulator. The game's PowerPC code is translated ahead of time into C++ and compiled to
native ARM64. The game's Direct3D 9 calls go straight to Vulkan through the **Native renderer**,
without emulating the Xbox 360 GPU. On a Snapdragon 8 Gen 2 that's the difference between ~49 fps
with the GPU pinned at 99% and **60 fps with the GPU at ~15%** and the phone staying cool.

## Features

What the Android port adds on top of the PC version:

**Performance and graphics**
- Native renderer enabled on Android, tuned for Adreno: early-Z restored (no `SampleMask` in pixel
  shaders), host MSAA at 1 sample with the game's EDRAM kept at 4x, per-pass render areas, cached
  resolves, and Vulkan submission on its own thread.
- Internal resolution 1x or 1.5x (1080p), output at 720p / 1080p / 1440p with FSR 1, CAS or bilinear
  upscaling, and 60 / 120 Hz displays.
- Widescreen: the game renders a wider backbuffer, and 2D-only screens (loading) are shown in 16:9
  with black bars instead of stretched.
- Thread affinity for big.LITTLE CPUs and an `armv8.2-a+lse` build of the recompiled code.
- Optional custom Turnip driver through libadrenotools, with fallback to the system driver.
- Shader pack bundled in the APK, and pipelines built on 3 threads.

**Launcher and app**
- Tile launcher: Play, Settings, Saves, Controls and Driver.
- The disc image is opened with the Android file picker and read in place, never copied. Title
  Update 1 is imported and checked.
- **Unlock everything**: one switch in the launcher runs the game's own debug unlock once at the
  main menu, so every player, court and item is available from the start (Unlocked Items in the
  game shows it). Off by default; your saves aren't touched until you turn it on.
- Save backup and restore (ZIP) and the game's language (English, Spanish, French, German or Italian).
- Performance overlay (off by default): just the FPS, and a tap opens a technical panel with frame
  time, CPU use, RAM and temperature to spot the bottleneck.
- The game's main menu gets **PORT SETTINGS** and **EXIT TO LAUNCHER** rows, in the game's language.

**Controls and multiplayer**
- Touch controls overlay, plus Bluetooth and USB controllers, with vibration.
- Local multiplayer for 2 to 4 players: each controller gets its own local profile as soon as the
  game asks for it.
- Xbox system dialogs (messages, Xbox LIVE notices) can be answered with any player's controller.

**Screens and audio**
- Samsung DeX and external displays.
- Stutter-free audio queue and XMA fixes.

## Status

| | |
| --- | --- |
| Working | Boot, intros, menus, practice, exhibition matches, saves, touch and controllers |
| Tested on | Samsung Galaxy S23 Ultra (Snapdragon 8 Gen 2, Adreno 740) |
| Should work | Other recent Snapdragon phones with Vulkan (reports welcome) |
| Not tested | Mali, Xclipse and PowerVR GPUs |
| Not supported | Online play (the game shows its "online features unavailable" notice) |

**Known issues**
- MSAA is off on Adreno: with the game's 2x MSAA the 3D scene draws black.
- The widescreen main menu shows thin bars at the sides of its background.
- Touch doesn't reach the Xbox system dialogs yet; use a controller for those.

Found a bug? Open an [issue](../../issues/new/choose) with your phone model and the log
(`Android/data/com.topspin4.recomp/files/logs`).

## Build it

You build the APK yourself, from your own copy of the game. Everything runs on Windows with Git Bash.

**You need**
- Android Studio (SDK, **NDK 28** and **CMake 3.31** from the SDK Manager) and JDK 17
- Git for Windows (Git Bash) and Python 3
- Your Top Spin 4 disc image and Title Update 1 (see [HELP.md](HELP.md) for how to dump them)
- Plenty of free disk space and patience: the first build recompiles and compiles the whole game

**Steps**

```bash
git clone https://github.com/JuanMat97/Top-Spin-4-Recomp-Android.git
cd Top-Spin-4-Recomp-Android
powershell -File scripts/bootstrap.ps1          # pinned toolchains of the upstream project
bash scripts/android/setup-sdk.sh               # ReXGlue SDK + this port's Android patch
bash scripts/android/build-apk.sh --gamedata "D:/TS4/disc" --updatedata "D:/TS4/TU1" \
     --shaderpack "D:/TopSpin4Recomp/cache/topspin4.shaderpack"
```

- `--gamedata` is your extracted disc and `--updatedata` your extracted Title Update 1 (see
  [HELP.md](HELP.md)). The script checks every executable's hash and refuses anything else.
- `--shaderpack` is optional but recommended: it's the shader pack the PC version builds on its first
  start (in its `cache/` folder), and the Native renderer needs it for 60 fps. Without it the APK
  starts on the slower Classic renderer.
- Add `--dry-run` to check your setup and see every step without running it.

The APK ends up in `out/apk/topspin4-android.apk`. Install it with `adb install`, open it, pick
your disc image from the launcher and press **PLAY**.

The Android project itself lives in [`android/`](android/README.md). The changes to the SDK are in
[`sdk/`](sdk/CHANGES.md), as a patch on a pinned ReXGlue commit.

## FAQ

**Is there a download?** Not here. The APK contains the recompiled game, so this repository only
publishes the source and the build scripts.

**Will it run on my phone?** If it has a recent Snapdragon and Vulkan, probably. Performance on
anything other than an S23 Ultra is unknown; please report it.

**Why not just use an Xbox 360 emulator?** Recompiled code runs much faster than an emulated CPU,
and the Native renderer skips GPU emulation entirely. That's what makes 60 fps possible on a phone.

**What about the PC version?** It's [shaneomac1337/Top-Spin-4-Recomp](https://github.com/shaneomac1337/Top-Spin-4-Recomp).
Its original README is kept in [README-PC.md](README-PC.md).

## En español

Port no oficial de **Top Spin 4** (Xbox 360) para Android, a 60 fps en un Galaxy S23 Ultra. El código
del juego se recompila a ARM64 nativo y se dibuja con Vulkan, sin emulador. Suma launcher de mosaicos,
controles táctiles, mandos Bluetooth/USB, multijugador local de 2 a 4, Samsung DeX, pantalla ancha
y menú en castellano. **No incluye archivos del juego ni APK**: se compila con tu propio disco y la
Title Update 1 (ver [Build it](#build-it)). Los reportes de otros celulares son bienvenidos en los
[issues](../../issues).

## Legal

Top Spin 4 is © 2K Games / Take-Two Interactive, developed by 2K Czech. This is a fan project, not
affiliated with or endorsed by 2K, Take-Two or Microsoft. It contains no game assets or game code.
Support the original: buy the game.

The Android port's own code is released under the [GPL-3.0](LICENSE), since its Android layer builds
on GPL-3.0 projects. Code from the upstream PC project remains its authors' and keeps its original
terms; third-party libraries keep their own licenses (see [NOTICE.md](NOTICE.md)).

## Credits

This port stands on the work of a lot of people. Thank you all.

| Project | Author | What it gave this port | License |
| --- | --- | --- | --- |
| [Top-Spin-4-Recomp](https://github.com/shaneomac1337/Top-Spin-4-Recomp) | Martin Pěnkava ([@shaneomac1337](https://github.com/shaneomac1337)) | The PC recompilation this port is forked from: codegen, patches, Native renderer, launcher | None stated |
| [ReXGlue SDK](https://github.com/rexglue/rexglue-sdk) | Tom Clay and contributors | The static recompiler and runtime | BSD-3-Clause |
| [Xenia](https://github.com/xenia-project/xenia) | Ben Vanik and the Xenia contributors | The Xbox 360 research ReXGlue is derived from | BSD-3-Clause |
| [nfsmw-android](https://github.com/codepdbh/nfsmw-android) | [@codepdbh](https://github.com/codepdbh) | The Android app template and SDK patches (ISO via SAF, Turnip, XMA, input) | GPL-3.0 |
| [hells-gate-recomp](https://github.com/florinp93/hells-gate-recomp) · [Android](https://github.com/armando126/hells-gate-recomp-android) | [@florinp93](https://github.com/florinp93) · [@armando126](https://github.com/armando126) | The ReXGlue Android patches the SDK base started from | See repos |
| [TS4-android](https://github.com/hjcoggan/TS4-android) | [@hjcoggan](https://github.com/hjcoggan) | The other Top Spin 4 Android effort; ideas and comparisons | GPL-3.0 |
| [XenosRecomp](https://github.com/hedge-dev/XenosRecomp) | hedge-dev | Xbox 360 shader recompilation for the shader pack | MIT |
| [libadrenotools](https://github.com/bylaws/libadrenotools) | Billy Laws | Loading custom Adreno drivers | BSD-2-Clause |
| [Mesa Turnip](https://docs.mesa3d.org/drivers/freedreno.html) | The Mesa / Freedreno developers | Open-source Vulkan driver for Adreno | MIT |
| [FidelityFX](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK) | AMD | Upscaling and sharpening (FSR 1, CAS) | AMD FidelityFX license |
| [SDL3](https://github.com/libsdl-org/SDL), [Dear ImGui](https://github.com/ocornut/imgui), [VMA](https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator) | Sam Lantinga · Omar Cornut · AMD | Window and input, overlay UI, Vulkan memory | Zlib · MIT · MIT |

Android port by [@JuanMat97](https://github.com/JuanMat97). If this made you smile, a ⭐ helps other
people find it.
