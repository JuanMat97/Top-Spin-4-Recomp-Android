# Top Spin 4 Recomp: build nativo Android con Xenos, independiente de Gradle y de Windows.
cmake_minimum_required(VERSION 3.25)
project(topspin4_android LANGUAGES C CXX ASM)

if(NOT ANDROID OR NOT ANDROID_ABI STREQUAL "arm64-v8a" OR NOT ANDROID_PLATFORM STREQUAL "android-29")
    message(FATAL_ERROR "Usá el toolchain del NDK con arm64-v8a y android-29.")
endif()

set(TOPSPIN4_REPO "${CMAKE_CURRENT_SOURCE_DIR}/../../../../.." CACHE PATH
    "Raíz del worktree de Top Spin 4")
get_filename_component(TOPSPIN4_REPO "${TOPSPIN4_REPO}" ABSOLUTE)
set(_TOPSPIN4_DEFAULT_SDK "${TOPSPIN4_REPO}/../../sdk/rexglue-android-perf")
get_filename_component(_TOPSPIN4_DEFAULT_SDK "${_TOPSPIN4_DEFAULT_SDK}" ABSOLUTE)
set(TOPSPIN4_SDK_DIR "${_TOPSPIN4_DEFAULT_SDK}" CACHE PATH
    "SDK ReXGlue v0.10.0 parcheado para Android")
set(TOPSPIN4_GEN_DIR "${TOPSPIN4_REPO}/generated-android")
set(TOPSPIN4_JOBS_RECOMP 4 CACHE STRING "Fuentes generados que se compilan a la vez")

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release CACHE STRING "Tipo de compilación" FORCE)
endif()
# Todas las .so quedan juntas para SDL, dlopen y los hooks de Turnip.
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}")
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}")
set(REXGLUE_ENABLE_TRACY OFF CACHE BOOL "" FORCE)
set(REXGLUE_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(REXGLUE_USE_VULKAN ON CACHE BOOL "" FORCE)
set(REXGLUE_USE_D3D12 OFF CACHE BOOL "" FORCE)
# CPU: todo ARMv8.2+ (los ocho núcleos del Snapdragon 8 Gen 2 son ARMv9). Atómicos LSE en
# línea en vez de las llamadas outline-atomics de armv8-a, y planificación para el Cortex-X3.
set(TOPSPIN4_CPU_FLAGS "-march=armv8.2-a+lse -mtune=cortex-x3" CACHE STRING "Flags de CPU del nativo")
separate_arguments(TOPSPIN4_CPU_FLAGS_LIST UNIX_COMMAND "${TOPSPIN4_CPU_FLAGS}")
string(APPEND CMAKE_C_FLAGS " ${TOPSPIN4_CPU_FLAGS}")
string(APPEND CMAKE_CXX_FLAGS " ${TOPSPIN4_CPU_FLAGS}")

# Igual que NFSMW: FSR1/CAS sin descargar el SDK de FidelityFX de escritorio.
# La definición debe coincidir en todas las clases del SDK y del host.
add_compile_definitions(
    $<$<NOT:$<BOOL:$<TARGET_PROPERTY:TOPSPIN4_GENERATED>>>:REX_HAS_FIDELITYFX_SDK=1>)
# El resolver de v0.10 consulta Git desde el cwd de CMake. En un worktree puede
# encontrar el tag del juego; durante la configuración del SDK se usa su propio Git.
foreach(_git_env GIT_DIR GIT_WORK_TREE)
    if(DEFINED ENV{${_git_env}})
        set(_had_${_git_env} TRUE)
        set(_saved_${_git_env} "$ENV{${_git_env}}")
    else()
        set(_had_${_git_env} FALSE)
    endif()
endforeach()
if(EXISTS "${TOPSPIN4_SDK_DIR}/.git")
    set(ENV{GIT_DIR} "${TOPSPIN4_SDK_DIR}/.git")
    set(ENV{GIT_WORK_TREE} "${TOPSPIN4_SDK_DIR}")
endif()
add_subdirectory("${TOPSPIN4_SDK_DIR}" rexglue-sdk)
foreach(_git_env GIT_DIR GIT_WORK_TREE)
    if(_had_${_git_env})
        set(ENV{${_git_env}} "${_saved_${_git_env}}")
    else()
        unset(ENV{${_git_env}})
    endif()
endforeach()
get_target_property(_runtime rex::runtime ALIASED_TARGET)
get_target_property(_runtime_type ${_runtime} TYPE)
get_target_property(_gpu_type rexgpu-xenos TYPE)
if(NOT _runtime_type STREQUAL "SHARED_LIBRARY" OR NOT _gpu_type STREQUAL "SHARED_LIBRARY")
    message(FATAL_ERROR "El SDK Android tiene que compilar rexruntime y rexgpu-xenos como bibliotecas compartidas.")
endif()
set_target_properties(${_runtime} rexgpu-xenos PROPERTIES
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}")

add_library(topspin4_headers INTERFACE)
target_include_directories(topspin4_headers INTERFACE
    $<TARGET_PROPERTY:imgui,INTERFACE_INCLUDE_DIRECTORIES>
    "${TOPSPIN4_REPO}/src"
    "${TOPSPIN4_SDK_DIR}/thirdparty/tomlplusplus/include"
    "${TOPSPIN4_SDK_DIR}/thirdparty/sdl3/include"
    "${TOPSPIN4_SDK_DIR}/thirdparty/xxHash")
# Solo cabeceras: rexui y rexcore son OBJECT y duplicarían el estado global del runtime.
target_link_libraries(topspin4_headers INTERFACE
    renderdoc Vulkan::Headers GPUOpen::VulkanMemoryAllocator spirv-tools-headers)

set_property(GLOBAL APPEND PROPERTY JOB_POOLS topspin4_recomp=${TOPSPIN4_JOBS_RECOMP})
foreach(_module boot loader swing)
    if(NOT EXISTS "${TOPSPIN4_GEN_DIR}/${_module}/sources.cmake")
        message(FATAL_ERROR "Falta generated-android/${_module}/sources.cmake. Esperá a que termine el codegen ARM64.")
    endif()
    include("${TOPSPIN4_GEN_DIR}/${_module}/sources.cmake")
    if(_module STREQUAL "boot")
        set(_target topspin4_recomp)
        add_library(${_target} OBJECT ${GENERATED_SOURCES})
    else()
        if(_module STREQUAL "loader")
            set(_name Loader_DLL)
        else()
            set(_name Swing_DLL)
        endif()
        set(_target topspin4_${_name})
        add_library(${_target} SHARED ${GENERATED_SOURCES})
        set_target_properties(${_target} PROPERTIES OUTPUT_NAME "${_target}")
    endif()
    set_target_properties(${_target} PROPERTIES
        JOB_POOL_COMPILE topspin4_recomp TOPSPIN4_GENERATED TRUE)
    target_include_directories(${_target} PRIVATE
        "${TOPSPIN4_REPO}" "${TOPSPIN4_GEN_DIR}/${_module}")
    target_link_libraries(${_target} PRIVATE rex::runtime topspin4_headers)
    rexglue_apply_target_settings(${_target})
    target_precompile_headers(${_target} PRIVATE
        "${TOPSPIN4_GEN_DIR}/${_module}/topspin4_pch.h")
    # Después de rexglue_apply_target_settings, que fuerza -march=armv8-a: el último -march gana.
    target_compile_options(${_target} PRIVATE -gline-tables-only -Wno-unused-variable -ffp-contract=off
        ${TOPSPIN4_CPU_FLAGS_LIST})
endforeach()

# Los mismos hooks y el mismo sink compartido que usa el host de escritorio.
include("${CMAKE_CURRENT_SOURCE_DIR}/d3d_hooks.cmake")

# Todo el host portable; los hooks se compilan en su propio módulo y el sink una sola vez.
file(GLOB_RECURSE TOPSPIN4_HOST_SOURCES CONFIGURE_DEPENDS "${TOPSPIN4_REPO}/src/*.cpp")
list(FILTER TOPSPIN4_HOST_SOURCES EXCLUDE REGEX
    "/(d3d/sink|settings/main_menu_sink|load_flash_sink|cutaway_rate_sink|movie_clock_hook|persist_display_hook|settings/main_menu_rows_hooks|settings/wide_aspect_hooks|load_flash_hooks|cutaway_rate_hooks)\\.cpp$")

add_library(main SHARED android_main.cpp afinidad.cpp ${TOPSPIN4_HOST_SOURCES})
target_sources(main PRIVATE "${TOPSPIN4_SDK_DIR}/src/ui/rex_app.cpp"
    "${TOPSPIN4_SDK_DIR}/src/graphics/pipeline/texture/util.cpp")
target_include_directories(main PRIVATE "${TOPSPIN4_GEN_DIR}/boot" "${TOPSPIN4_SDK_DIR}/src/ui")
target_link_libraries(main PRIVATE rex::runtime topspin4_headers topspin4_recomp topspin4_d3d_sink
    topspin4_native_deps android log dl)
target_compile_options(main PRIVATE -ffp-contract=off)
# libc++ del NDK 28.2 ofrece jthread/stop_token como funciones experimentales.
# Se habilitan sus cabeceras para los workers portables del host.
target_compile_definitions(main PRIVATE _LIBCPP_ENABLE_EXPERIMENTAL)
# La misma identidad del conversor que usa el host de escritorio para validar sus packs.
file(GLOB _converter_patches CONFIGURE_DEPENDS "${TOPSPIN4_REPO}/patches/xenosrecomp/*.patch")
list(SORT _converter_patches)
set(_converter_series "")
foreach(_patch IN LISTS _converter_patches)
    file(READ "${_patch}" _patch_hex HEX)
    string(APPEND _converter_series "${_patch_hex}")
endforeach()
string(SHA256 _converter_hash "${_converter_series}")
string(SUBSTRING "${_converter_hash}" 0 16 _converter_id)
target_compile_definitions(main PRIVATE REXGLUE_BUILD_CONFIG="$<CONFIG>"
    TOPSPIN4_EXPECTED_SHADER_CONVERTER_ID=0x${_converter_id}ull
    TOPSPIN4_VERSION="1.0.0" TOPSPIN4_COMMIT="android")
target_link_options(main PRIVATE -Wl,--export-dynamic)
add_dependencies(main topspin4_Loader_DLL topspin4_Swing_DLL rexgpu-xenos)

# zstd y smol-v ya forman parte de XenosRecomp en el build del host; no se descargan dependencias.
set(TOPSPIN4_XENOSRECOMP_THIRDPARTY "${TOPSPIN4_REPO}/.tools/xenosrecomp/thirdparty" CACHE PATH
    "Fuentes existentes de zstd y smol-v para el host portable")
set(_zstd "${TOPSPIN4_XENOSRECOMP_THIRDPARTY}/zstd/lib")
if(NOT EXISTS "${_zstd}/zstd.h" OR NOT EXISTS "${TOPSPIN4_XENOSRECOMP_THIRDPARTY}/smol-v/source/smolv.cpp")
    message(FATAL_ERROR "Faltan zstd y smol-v del host. Indicá TOPSPIN4_XENOSRECOMP_THIRDPARTY con sus fuentes existentes.")
endif()
add_library(topspin4_native_deps STATIC
    "${_zstd}/common/debug.c" "${_zstd}/common/entropy_common.c"
    "${_zstd}/common/error_private.c" "${_zstd}/common/fse_decompress.c"
    "${_zstd}/common/xxhash.c" "${_zstd}/common/zstd_common.c"
    "${_zstd}/decompress/huf_decompress.c" "${_zstd}/decompress/zstd_ddict.c"
    "${_zstd}/decompress/zstd_decompress.c" "${_zstd}/decompress/zstd_decompress_block.c"
    "${TOPSPIN4_XENOSRECOMP_THIRDPARTY}/smol-v/source/smolv.cpp")
target_compile_definitions(topspin4_native_deps PRIVATE ZSTD_DISABLE_ASM)
target_compile_options(topspin4_native_deps PRIVATE -w)
target_include_directories(topspin4_native_deps PUBLIC
    "${_zstd}" "${TOPSPIN4_XENOSRECOMP_THIRDPARTY}/smol-v/source")

# El SDK crea los hooks de libadrenotools; se cargan con dlopen desde nativeLibraryDir.
foreach(_hook main_hook file_redirect_hook gsl_alloc_hook hook_impl)
    if(TARGET ${_hook})
        add_dependencies(main ${_hook})
    endif()
endforeach()
