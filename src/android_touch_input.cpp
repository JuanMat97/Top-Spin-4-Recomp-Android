#include "android_touch_input.h"

#if defined(__ANDROID__)
#include <algorithm>
#include <array>
#include <chrono>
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
  X_INPUT_GAMEPAD touch{};
  if (buttons >= 0) {
    touch.buttons = ButtonMask(static_cast<uint32_t>(buttons));
    touch.thumb_lx = Stick(lx);
    touch.thumb_ly = Stick(-ly);  // SDL's Y points down; XInput's points up.
    touch.thumb_rx = Stick(rx);
    touch.thumb_ry = Stick(-ry);
    touch.left_trigger = static_cast<uint8_t>(Clamp(lt, 0, 1) * 255.0f);
    touch.right_trigger = static_cast<uint8_t>(Clamp(rt, 0, 1) * 255.0f);
  }
  std::lock_guard lock(g_touch_mutex);
  g_touch = touch;  // Hidden, paused or disconnected: release axes as well as buttons.
}

uint64_t Keyfield(const X_INPUT_GAMEPAD& pad) {
  uint64_t keys = static_cast<uint16_t>(pad.buttons);
  // Match SDL's analog thresholds and its eight exclusive directions per stick.
  keys |= uint64_t(pad.left_trigger > 0x1F) << 16;
  keys |= uint64_t(pad.right_trigger > 0x1F) << 17;
  const auto stick = [&keys](int16_t x, int16_t y, unsigned offset) {
    const bool up = y > 0x4E00, down = y < ~0x4E00;
    const bool right = x > 0x4E00, left = x < ~0x4E00;
    if (up) keys |= uint64_t(1) << (offset + (left ? 4 : right ? 5 : 0));
    else if (down) keys |= uint64_t(1) << (offset + (right ? 6 : left ? 7 : 1));
    else if (right || left) keys |= uint64_t(1) << (offset + (right ? 2 : 3));
  };
  stick(pad.thumb_lx, pad.thumb_ly, 18);
  stick(pad.thumb_rx, pad.thumb_ry, 26);
  return keys;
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
    std::optional<DeviceId> first;
    {
      std::lock_guard lock(device_mutex_);
      if (first_ && std::none_of(physical.begin(), physical.end(),
                                [&](const DeviceInfo& info) { return info.id == *first_; })) {
        first_.reset();
      }
      // Only a newly connected pad may take the vacant slot, never an existing user 1-3.
      if (!first_) {
        for (const auto& info : physical) {
          if (std::find(known_.begin(), known_.end(), info.id) == known_.end()) {
            first_ = info.id;
            break;
          }
        }
      }
      known_.clear();
      for (const auto& info : physical) known_.push_back(info.id);
      first = first_;
    }
    if (first) {
      const auto device = std::find_if(physical.begin(), physical.end(),
                                       [&](const DeviceInfo& info) { return info.id == *first; });
      out.push_back(*device);
      std::lock_guard lock(keys_mutex_);
      sent_ = 0;
      repeat_ = -1;
    } else {
      DeviceInfo info;
      info.id = kTouchDevice;
      info.name = "Mando táctil";
      out.push_back(info);
    }
    for (const auto& device : physical) {
      if (!first || device.id != *first) out.push_back(device);
    }
  }

  X_RESULT GetDeviceState(DeviceId id, X_INPUT_STATE* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceState(id, out);
    if (First()) return X_ERROR_DEVICE_NOT_CONNECTED;
    X_INPUT_STATE state{};
    if (is_active()) {
      std::lock_guard lock(g_touch_mutex);
      state.gamepad = g_touch;
    }
    {
      std::lock_guard lock(state_mutex_);
      const auto& pad = state.gamepad;
      const auto& last = last_state_.gamepad;
      if (pad.buttons != last.buttons || pad.left_trigger != last.left_trigger ||
          pad.right_trigger != last.right_trigger || pad.thumb_lx != last.thumb_lx ||
          pad.thumb_ly != last.thumb_ly || pad.thumb_rx != last.thumb_rx || pad.thumb_ry != last.thumb_ry) {
        ++packet_;
      }
      state.packet_number = packet_;
      last_state_ = state;
    }
    if (out) *out = state;
    return X_ERROR_SUCCESS;
  }

  X_RESULT GetDeviceCapabilities(DeviceId id, uint32_t flags, X_INPUT_CAPABILITIES* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceCapabilities(id, flags, out);
    if (First()) return X_ERROR_DEVICE_NOT_CONNECTED;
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
    return First() ? X_ERROR_DEVICE_NOT_CONNECTED : X_ERROR_SUCCESS;
  }

  X_RESULT GetDeviceKeystroke(DeviceId id, uint32_t flags, X_INPUT_KEYSTROKE* out) override {
    if (id != kTouchDevice) return physical_->GetDeviceKeystroke(id, flags, out);
    if (!out) return X_ERROR_BAD_ARGUMENTS;
    std::lock_guard lock(keys_mutex_);
    X_INPUT_STATE state{};
    const auto result = GetDeviceState(id, &state);
    if (result != X_ERROR_SUCCESS) return result;
    using Key = rex::ui::VirtualKey;
    constexpr Key keys[] = {Key::kXInputPadDpadUp, Key::kXInputPadDpadDown,
                            Key::kXInputPadDpadLeft, Key::kXInputPadDpadRight,
                            Key::kXInputPadStart, Key::kXInputPadBack,
                            Key::kXInputPadLThumbPress, Key::kXInputPadRThumbPress,
                            Key::kXInputPadLShoulder, Key::kXInputPadRShoulder,
                            Key::kNone, Key::kNone, Key::kXInputPadA, Key::kXInputPadB,
                            Key::kXInputPadX, Key::kXInputPadY,
                            Key::kXInputPadLTrigger, Key::kXInputPadRTrigger,
                            Key::kXInputPadLThumbUp, Key::kXInputPadLThumbDown,
                            Key::kXInputPadLThumbRight, Key::kXInputPadLThumbLeft,
                            Key::kXInputPadLThumbUpLeft, Key::kXInputPadLThumbUpRight,
                            Key::kXInputPadLThumbDownRight, Key::kXInputPadLThumbDownLeft,
                            Key::kXInputPadRThumbUp, Key::kXInputPadRThumbDown,
                            Key::kXInputPadRThumbRight, Key::kXInputPadRThumbLeft,
                            Key::kXInputPadRThumbUpLeft, Key::kXInputPadRThumbUpRight,
                            Key::kXInputPadRThumbDownRight, Key::kXInputPadRThumbDownLeft};
    const uint64_t current = Keyfield(state.gamepad);
    const uint64_t changed = sent_ ^ current;
    const auto now = std::chrono::steady_clock::now();
    for (bool down : {false, true}) {
      for (size_t i = 0; i < std::size(keys); ++i) {
        const uint64_t mask = uint64_t(1) << i;
        if (!(changed & mask) || bool(current & mask) != down || keys[i] == Key::kNone) continue;
        sent_ ^= mask;
        if (down) {
          repeat_ = int(i);
          repeat_time_ = now + std::chrono::milliseconds(400);
        } else if (repeat_ == int(i)) {
          repeat_ = -1;
        }
        *out = {};
        out->virtual_key = uint16_t(keys[i]);
        out->flags = down ? X_INPUT_KEYSTROKE_KEYDOWN : X_INPUT_KEYSTROKE_KEYUP;
        return X_ERROR_SUCCESS;
      }
    }
    if (repeat_ >= 0 && (current & (uint64_t(1) << repeat_)) && now >= repeat_time_) {
      *out = {};
      out->virtual_key = uint16_t(keys[repeat_]);
      out->flags = X_INPUT_KEYSTROKE_KEYDOWN | X_INPUT_KEYSTROKE_REPEAT;
      repeat_time_ = now + std::chrono::milliseconds(100);
      return X_ERROR_SUCCESS;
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
  std::vector<DeviceId> known_;
  std::mutex keys_mutex_;
  uint64_t sent_ = 0;
  int repeat_ = -1;
  std::chrono::steady_clock::time_point repeat_time_{};
  std::mutex state_mutex_;
  X_INPUT_STATE last_state_{};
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
