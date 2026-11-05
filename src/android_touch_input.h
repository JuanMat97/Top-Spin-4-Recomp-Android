#pragma once

#if defined(__ANDROID__)
#include <memory>
#include <rex/input/input_driver.h>

namespace topspin4 {

// Player 1 is one device: the first physical controller mixed with the touch state.
std::unique_ptr<rex::input::InputDriver> WrapTouchController(
    std::unique_ptr<rex::input::InputDriver> physical);

}  // namespace topspin4
#endif
