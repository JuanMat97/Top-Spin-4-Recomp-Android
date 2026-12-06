# Notice

**Top Spin 4** is © 2K Games / Take-Two Interactive. This project is not affiliated with or endorsed by
2K, Take-Two Interactive or Microsoft, and it contains no game code or assets.

## Licensing of this repository

- **Android port changes** (the `android/` app, `scripts/android/`, `sdk/` and the Android changes to
  `src/`): GPL-3.0, see [LICENSE](LICENSE). The Android layer is derived from
  [nfsmw-android](https://github.com/codepdbh/nfsmw-android) (GPL-3.0).
- **Upstream PC project** ([shaneomac1337/Top-Spin-4-Recomp](https://github.com/shaneomac1337/Top-Spin-4-Recomp)):
  no license is stated upstream. Its code remains the property of its authors and is included here as
  a GitHub fork. If the upstream authors object to anything in this fork, it will be changed.
- **ReXGlue SDK** (patched by `sdk/rexglue-android.patch`, fetched by `scripts/android/setup-sdk.sh`):
  BSD-3-Clause, © Tom Clay; portions © Ben Vanik and the Xenia project contributors.

## Third-party software used by the build

| Component | License |
| --- | --- |
| [ReXGlue SDK](https://github.com/rexglue/rexglue-sdk) | BSD-3-Clause |
| [Xenia](https://github.com/xenia-project/xenia) (via ReXGlue) | BSD-3-Clause |
| [nfsmw-android](https://github.com/codepdbh/nfsmw-android) | GPL-3.0 |
| [hells-gate-recomp](https://github.com/florinp93/hells-gate-recomp) / [hells-gate-recomp-android](https://github.com/armando126/hells-gate-recomp-android) | see the repositories |
| [XenosRecomp](https://github.com/hedge-dev/XenosRecomp) | MIT |
| [libadrenotools](https://github.com/bylaws/libadrenotools) | BSD-2-Clause |
| [SDL3](https://github.com/libsdl-org/SDL) | Zlib |
| [Dear ImGui](https://github.com/ocornut/imgui) | MIT |
| [Vulkan Memory Allocator](https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator) | MIT |
| [AMD FidelityFX SDK](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK) | AMD FidelityFX SDK license |
| Other ReXGlue submodules (fmt, spdlog, glslang, SPIRV-Tools, Vulkan headers and loader, FFmpeg, libmspack, toml++, xxHash, …) | each under its own license, see `thirdparty/` in the SDK |
