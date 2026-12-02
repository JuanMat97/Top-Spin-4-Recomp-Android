// Wide aspect (ts4_ancho_guest): when the cvar is non-zero, the game creates a wider
// backbuffer (e.g. 1544x720 for a 2316x1080 or 3088x1440 screen) instead of 1280x720: more of the
// court and stands at the sides (Hor+), nothing stretched. The Native renderer presents it
// full-width (its base width comes from the same cvar).
//
// sub_887CBB18 (Swing) picks 1280x720 (16:9) or 1088x816 after XGetVideoMode, fills a
// D3DPRESENT_PARAMETERS on its stack (BackBufferWidth at +0, BackBufferHeight at +4), writes width,
// height and their aspect to device+100/+104/+108 and creates the device with sub_882A24B0
// (r4 = the parameters; it reads +0, +4, +8, +16, +40, +64), then copies the parameters to
// device+140. So the width is changed in the parameters as the device is created, and the
// device's own fields once sub_887CBB18 is done.

#include <atomic>
#include <cstdint>

#include <string>

#include <rex/hook.h>
#include <rex/ppc.h>

#include "settings/main_menu_sink.h"
DECLARE_REX_FUNC(sub_887CBB18);
DECLARE_REX_FUNC(sub_882A24B0);

namespace {
namespace menu = topspin4::settings::main_menu;
constexpr uint32_t kGuestWidth = 1280, kGuestHeight = 720;

// The DLL cannot read the exe's cvars: ts4_ancho_guest and the log come through the sink.
uint32_t WideWidth() {
  const auto wide_width = menu::GetMenuSink().wide_width;
  return wide_width ? wide_width() : 0;
}
void Log(const std::string& message) {
  if (const auto log = menu::GetMenuSink().log) log(message.c_str());
}
}  // namespace

// Device creation: a 1280x720 backbuffer becomes ts4_ancho_guest x 720.
REX_HOOK_RAW(sub_882A24B0) {
  const uint32_t width = WideWidth();
  const uint32_t params = ctx.r4.u32;
  if (width != 0 && params && REX_LOAD_U32(params) == kGuestWidth &&
      REX_LOAD_U32(params + 4) == kGuestHeight) {
    REX_STORE_U32(params, width);
    Log("wide aspect: device created with a " + std::to_string(width) + "x" +
        std::to_string(kGuestHeight) + " backbuffer");
  }
  __imp__sub_882A24B0(ctx, base);
}

REX_HOOK_RAW(sub_887CBB18) {
  const uint32_t device = ctx.r3.u32;
  static std::atomic<bool> logged{false};

  __imp__sub_887CBB18(ctx, base);

  const uint32_t width_setting = WideWidth();
  if (width_setting != 0 && REX_LOAD_U32(device + 100) == kGuestWidth) {
    const uint32_t width = width_setting;
    const uint32_t height = kGuestHeight;
    REX_STORE_U32(device + 100, width);
    REX_STORE_U32(device + 104, height);
    PPCRegister temp{};
    temp.f32 = static_cast<float>(width) / static_cast<float>(height);
    REX_STORE_U32(device + 108, temp.u32);
  }

  if (!logged.exchange(true)) {
    const uint32_t width = REX_LOAD_U32(device + 100);
    const uint32_t height = REX_LOAD_U32(device + 104);
    Log("wide aspect: device " + std::to_string(width) + "x" + std::to_string(height));
  }
}
