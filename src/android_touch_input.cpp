#include "android_touch_input.h"

#if defined(__ANDROID__)
#include <algorithm>
#include <array>
#include <cmath>
#include <mutex>
#include <optional>
#include <utility>

#include <jni.h>
#include <rex/ui/virtual_key.h>

namespace topspin4 {
namespace {

using namespace rex::input;
using rex::X_RESULT;
using rex::X_STATUS;

constexpr DeviceId kTouchDevice = static_cast<DeviceId>(0x54533454);  // 'TS4T'
std::mutex g_touch_mutex;
X_INPUT_GAMEPAD g_touch{};

// Same 15 SDL gamepad button bits as NFSMW's TouchControllerBridge. Guide has no XInput bit.
constexpr uint16_t kButtons[] = {0x1000, 0x2000, 0x4000, 0x8000, 0x0020, 0,
                                0x0010, 0x0040, 0x0080, 0x0100, 0x0200,
                                0x0001, 0x0002, 0x0004, 0x0008};

constexpr uint16_t ButtonMask(uint32_t buttons) {
  uint16_t result = 0;
  for (size_t i = 0; i < std::size(kButtons); ++i) {
    if (buttons & (1u << i)) result |= kButtons[i];
  }
  return result;
}
static_assert(ButtonMask(1u) == X_INPUT_GAMEPAD_A);
static_assert(ButtonMask(1u << 6) == X_INPUT_GAMEPAD_START);
static_assert(ButtonMask(1u << 11) == X_INPUT_GAMEPAD_DPAD_UP);
static_assert(ButtonMask(1u << 5) == 0);

float Clamp(float value, float low, float high) {
  return std::isfinite(value) ? std::clamp(value, low, high) : 0.0f;
}

int16_t Stick(float value) {
  value = Clamp(value, -1.0f, 1.0f);
  return static_cast<int16_t>(value * (value < 0 ? 32768.0f : 32767.0f));
}

void SetTouchState(int buttons, float lx, float ly, float rx, float ry, float lt, float rt) {
  std::lock_guard lock(g_touch_mutex);
  g_touch = {};
  if (buttons < 0) return;  // Hidden, paused or disconnected: release axes as well as buttons.
  g_touch.buttons = ButtonMask(static_cast<uint32_t>(buttons));
  g_touch.thumb_lx = Stick(lx);
  g_touch.thumb_ly = Stick(-ly);  // SDL's Y points down; XInput's points up.
  g_touch.thumb_rx = Stick(rx);
  g_touch.thumb_ry = Stick(-ry);
  g_touch.left_trigger = static_cast<uint8_t>(Clamp(lt, 0, 1) * 255.0f);
  g_touch.right_trigger = static_cast<uint8_t>(Clamp(rt, 0, 1) * 255.0f);
}

class TouchController final : public InputDriver {
 public:
  explicit TouchController(std::unique_ptr<InputDriver> physical)
      : InputDriver(nullptr, 0), physical_(std::move(physical)) {}

  X_STATUS Setup() override {
    physical_->set_is_active_callback([this] { return is_active(); });
    return physical_->Setup();
  }

  void EnumerateDevices(std::vector<DeviceInfo>& out) override {
    std::vector<DeviceInfo> physical;
    physical_->EnumerateDevices(physical);
    {
      std::lock_guard lock(device_mutex_);
      first_ = physical.empty() ? std::nullopt : std::optional(physical.front().id);
    }
    DeviceInfo info;
    info.id = kTouchDevice;
    info.name = "Mando táctil";
    out.push_back(info);
    if (!physical.empty()) out.insert(out.end(), physical.begin() + 1, physical.end());
  }

  X_RESULT GetDeviceState(DeviceId id, X_INPUT_STATE* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceState(id, out);
    X_INPUT_STATE state{};
    if (const auto first = First()) {
      if (physical_->GetDeviceState(*first, &state) != X_ERROR_SUCCESS) state = {};
    }
    {
      std::lock_guard lock(g_touch_mutex);
      auto& pad = state.gamepad;
      pad.buttons = pad.buttons | g_touch.buttons;
      pad.left_trigger = std::max(pad.left_trigger, g_touch.left_trigger);
      pad.right_trigger = std::max(pad.right_trigger, g_touch.right_trigger);
      const auto mix = [](int16_t physical, int16_t touch) {
        return std::abs(int(touch)) > std::abs(int(physical)) ? touch : physical;
      };
      pad.thumb_lx = mix(pad.thumb_lx, g_touch.thumb_lx);
      pad.thumb_ly = mix(pad.thumb_ly, g_touch.thumb_ly);
      pad.thumb_rx = mix(pad.thumb_rx, g_touch.thumb_rx);
      pad.thumb_ry = mix(pad.thumb_ry, g_touch.thumb_ry);
      state.packet_number = ++packet_;
    }
    if (out) *out = state;
    return X_ERROR_SUCCESS;
  }

  X_RESULT GetDeviceCapabilities(DeviceId id, uint32_t flags, X_INPUT_CAPABILITIES* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceCapabilities(id, flags, out);
    if (out) {
      *out = {};
      out->type = 1;
      out->sub_type = 1;
      out->gamepad.buttons = ButtonMask(0x7FFF);
      out->gamepad.left_trigger = out->gamepad.right_trigger = 255;
      out->gamepad.thumb_lx = out->gamepad.thumb_ly = 32767;
      out->gamepad.thumb_rx = out->gamepad.thumb_ry = 32767;
    }
    return X_ERROR_SUCCESS;
  }

  X_RESULT SetDeviceVibration(DeviceId id, X_INPUT_VIBRATION* vibration) override {
    if (id != kTouchDevice) return physical_->SetDeviceVibration(id, vibration);
    const auto first = First();
    return first ? physical_->SetDeviceVibration(*first, vibration) : X_ERROR_SUCCESS;
  }

  X_RESULT GetDeviceKeystroke(DeviceId id, uint32_t flags, X_INPUT_KEYSTROKE* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceKeystroke(id, flags, out);
    if (!out) return X_ERROR_EMPTY;
    X_INPUT_STATE state{};
    GetDeviceState(id, &state);
    using Key = rex::ui::VirtualKey;
    constexpr Key keys[] = {Key::kXInputPadDpadUp, Key::kXInputPadDpadDown,
                            Key::kXInputPadDpadLeft, Key::kXInputPadDpadRight,
                            Key::kXInputPadStart, Key::kXInputPadBack,
                            Key::kXInputPadLThumbPress, Key::kXInputPadRThumbPress,
                            Key::kXInputPadLShoulder, Key::kXInputPadRShoulder,
                            Key::kNone, Key::kNone, Key::kXInputPadA, Key::kXInputPadB,
                            Key::kXInputPadX, Key::kXInputPadY};
    std::lock_guard lock(keys_mutex_);
    const uint16_t changed = sent_ ^ state.gamepad.buttons;
    for (bool down : {false, true}) {
      for (size_t i = 0; i < std::size(keys); ++i) {
        const uint16_t mask = uint16_t(1u << i);
        if (!(changed & mask) || bool(state.gamepad.buttons & mask) != down || keys[i] == Key::kNone) continue;
        sent_ ^= mask;
        *out = {};
        out->virtual_key = uint16_t(keys[i]);
        out->flags = down ? X_INPUT_KEYSTROKE_KEYDOWN : X_INPUT_KEYSTROKE_KEYUP;
        return X_ERROR_SUCCESS;
      }
    }
    return X_ERROR_EMPTY;
  }

  void OnWindowAvailable(rex::ui::Window* window) override {
    physical_->OnWindowAvailable(window);
  }

 private:
  std::optional<DeviceId> First() {
    std::lock_guard lock(device_mutex_);
    return first_;
  }
  std::unique_ptr<InputDriver> physical_;
  std::mutex device_mutex_;
  std::optional<DeviceId> first_;
  std::mutex keys_mutex_;
  uint16_t sent_ = 0;
  uint32_t packet_ = 0;
};

}  // namespace

std::unique_ptr<rex::input::InputDriver> WrapTouchController(
    std::unique_ptr<rex::input::InputDriver> physical) {
  return std::make_unique<TouchController>(std::move(physical));
}
}  // namespace topspin4

extern "C" JNIEXPORT void JNICALL Java_com_topspin4_recomp_TouchControllerBridge_setState(
    JNIEnv*, jclass, jint buttons, jfloat lx, jfloat ly, jfloat rx, jfloat ry,
    jfloat lt, jfloat rt) {
  topspin4::SetTouchState(buttons, lx, ly, rx, ry, lt, rt);
}

extern "C" JNIEXPORT void JNICALL Java_com_topspin4_recomp_TouchControllerBridge_resetState(
    JNIEnv*, jclass) {
  topspin4::SetTouchState(-1, 0, 0, 0, 0, 0, 0);
}
#endif
