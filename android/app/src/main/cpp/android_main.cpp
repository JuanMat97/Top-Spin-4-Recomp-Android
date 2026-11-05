// SDLActivity carga rexruntime y main; esta entrada registra el contexto Android del SDK.
#include <algorithm>
#include <cstdlib>
#include <map>
#include <memory>
#include <string>

#if defined(__ANDROID__)
#include <atomic>
#endif

#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <SDL3/SDL.h>
#include <SDL3/SDL_system.h>

#include <rex/cvar.h>
#include <rex/filesystem.h>
#include <rex/logging.h>
#include <rex/main_android.h>
#include <rex/memory.h>
#include <rex/system.h>
#include <rex/thread.h>
#include <rex/ui/windowed_app.h>
#include <rex/ui/windowed_app_context_sdl.h>

#include "afinidad.h"

namespace {

std::string NativeLibraryFolder() {
  Dl_info info{};
  if (dladdr(reinterpret_cast<void*>(&NativeLibraryFolder), &info) && info.dli_fname) {
    const std::string path(info.dli_fname);
    return path.substr(0, path.find_last_of('/'));
  }
  return {};
}

bool InitializeAndroid() {
  auto* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
  auto activity = static_cast<jobject>(SDL_GetAndroidActivity());
  if (!env || !activity) return false;
  JavaVM* vm = nullptr;
  if (env->GetJavaVM(&vm) != JNI_OK || !vm) {
    env->DeleteLocalRef(activity);
    return false;
  }
  const std::string libraries = NativeLibraryFolder();
  rex::SetAndroidApplicationContext(vm, activity, libraries.c_str());
  env->DeleteLocalRef(activity);
  rex::memory::AndroidInitialize();
  rex::thread::AndroidInitialize();
  rex::filesystem::AndroidInitialize();
  return rex::InitializeAndroidSystemForApplicationContext();
}

void ShutdownAndroid() {
  rex::filesystem::AndroidShutdown();
  rex::thread::AndroidShutdown();
  rex::memory::AndroidShutdown();
  rex::ShutdownAndroidSystem();
}

bool SDLCALL CicloDeVidaAfinidad(void* datos, SDL_Event* evento) {
  auto* vigilante = static_cast<topspin4::afinidad::Vigilante*>(datos);
  if (evento->type == SDL_EVENT_WILL_ENTER_BACKGROUND) {
    topspin4::afinidad::Pausar(vigilante, true);
  } else if (evento->type == SDL_EVENT_DID_ENTER_FOREGROUND) {
    topspin4::afinidad::Pausar(vigilante, false);
  }
  return true;
}

int RunGame(int argc, char* argv[]) {
  const auto positional = rex::cvar::Init(argc, argv);
  rex::cvar::ApplyEnvironment();
  rex::InitLoggingEarly();
  SDL_SetHint(SDL_HINT_ORIENTATIONS, "LandscapeLeft LandscapeRight");
  rex::ui::SDLWindowedAppContext context;
  if (!context.Initialize()) return EXIT_FAILURE;
  const auto creator = rex::ui::WindowedApp::GetCreator("topspin4");
  if (!creator) return EXIT_FAILURE;
  std::unique_ptr<rex::ui::WindowedApp> app = creator(context);
  const auto& names = app->GetPositionalOptions();
  std::map<std::string, std::string> options;
  for (size_t i = 0; i < std::min(positional.size(), names.size()); ++i) {
    options[names[i]] = positional[i];
  }
  app->SetParsedArguments(std::move(options));
  const bool initialized = app->OnInitialize();
  // El log ya esta iniciado; la primera pasada recoge los hilos existentes.
  topspin4::afinidad::VigilantePtr vigilante =
      initialized ? topspin4::afinidad::Arrancar() : topspin4::afinidad::VigilantePtr();
  const bool cicloDeVida = vigilante && SDL_AddEventWatch(CicloDeVidaAfinidad, vigilante.get());
  if (vigilante && !cicloDeVida) {
    REXLOG_WARN("[afinidad] no se pudo vigilar el ciclo de vida; se sigue sin vigilante: {}",
                SDL_GetError());
    vigilante.reset();
  }
  const int result = initialized ? context.RunMainMessageLoop() : EXIT_FAILURE;
  if (cicloDeVida) {
    SDL_RemoveEventWatch(CicloDeVidaAfinidad, vigilante.get());
  }
  // Parar el vigilante antes de desmontar la app y el log.
  vigilante.reset();
  app->InvokeOnDestroy();
  return result;
}

#if defined(__ANDROID__)
// El SDK perf publica los contadores como atómicos en el plugin de GPU.
std::atomic<float>* ContadorDelPlugin(const char* nombre, std::atomic<float>*& cache) {
  if (!cache) {
    void* plugin = dlopen("librexgpu-xenos.so", RTLD_NOW | RTLD_NOLOAD);
    if (!plugin) return nullptr;
    cache = static_cast<std::atomic<float>*>(dlsym(plugin, nombre));
    dlclose(plugin);
  }
  return cache;
}
#endif

}  // namespace

#if defined(__ANDROID__)
extern "C" __attribute__((visibility("default"))) jfloat
Java_com_topspin4_recomp_GameActivity_nativeFps(JNIEnv*, jclass) {
  static std::atomic<float>* fps = nullptr;
  auto* valor = ContadorDelPlugin("topspin4_fps_invitado", fps);
  return valor ? valor->load(std::memory_order_relaxed) : -1.0f;
}

extern "C" __attribute__((visibility("default"))) jfloat
Java_com_topspin4_recomp_GameActivity_nativeMsPeor(JNIEnv*, jclass) {
  static std::atomic<float>* ms = nullptr;
  auto* valor = ContadorDelPlugin("topspin4_ms_peor_invitado", ms);
  return valor ? valor->load(std::memory_order_relaxed) : -1.0f;
}
#endif

extern "C" __attribute__((visibility("default"))) int SDL_main(int argc, char* argv[]) {
  if (!InitializeAndroid()) {
    __android_log_print(ANDROID_LOG_ERROR, "topspin4", "No se pudo iniciar el contexto de Android");
    return EXIT_FAILURE;
  }
  const int result = RunGame(argc, argv);
  ShutdownAndroid();
  return result;
}
