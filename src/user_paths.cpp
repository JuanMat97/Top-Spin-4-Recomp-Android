#include "user_paths.h"

#include <rex/filesystem.h>

#if defined(__ANDROID__)
#include <SDL3/SDL_system.h>
#endif

namespace topspin4::user_paths {

// The folder that holds topspin4.exe. Under Wine it is the exe's Z: or C: path in the prefix's view of
// the drive, which is where the player put the game folder, so no environment lookup is needed.
std::filesystem::path ExecutableFolder() {
#if defined(__ANDROID__)
  // The native libraries are read-only; saves and caches belong in the app's private storage.
  const char* folder = SDL_GetAndroidInternalStoragePath();
  return folder ? std::filesystem::path(folder) : std::filesystem::path();
#else
  return rex::filesystem::GetExecutableFolder();
#endif
}

std::filesystem::path DefaultUserDataRoot() { return UserDataRootIn(ExecutableFolder()); }

std::filesystem::path DefaultPreparedDataRoot() { return PreparedDataRootIn(ExecutableFolder()); }

std::filesystem::path DefaultCacheRoot() { return CacheRootIn(ExecutableFolder()); }

}  // namespace topspin4::user_paths
