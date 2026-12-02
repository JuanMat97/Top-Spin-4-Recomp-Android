// The host rectangle of a guest clear, and whether it covers the whole target. A clear of the
// whole target is made as the pass's load operation (VK_ATTACHMENT_LOAD_OP_CLEAR), which AMD
// GPUs do as a fast clear; vkCmdClearAttachments inside the pass cleared every sample, ~1.6 ms per
// 8x MSAA target at 4x Resolution scale (RenderDoc; docs/research/native-draw-cost.md). Pure.

#pragma once

#include <algorithm>
#include <cstdint>

namespace topspin4::native {

struct ClearRect {
  int32_t x = 0, y = 0;
  uint32_t width = 0, height = 0;
  bool covers_target = false;

  // rect: the guest's left, top, right, bottom; scale2: the target's Resolution scale in
  // half-units (2 = 1x, 3 = 1.5x). Starts round down and ends up, so a scaled rectangle covers
  // every host pixel the guest one does. An empty or negative rectangle clears the whole target.
  static ClearRect Of(const int32_t rect[4], uint32_t scale2, uint32_t target_width,
                      uint32_t target_height) {
    const int64_t s = int64_t(scale2);
    const int32_t left = int32_t(int64_t(rect[0]) * s / 2), top = int32_t(int64_t(rect[1]) * s / 2);
    const int32_t right =
        int32_t(std::min<int64_t>((int64_t(rect[2]) * s + 1) / 2, int64_t(target_width)));
    const int32_t bottom =
        int32_t(std::min<int64_t>((int64_t(rect[3]) * s + 1) / 2, int64_t(target_height)));
    ClearRect r;
    if (right > left && bottom > top && left >= 0 && top >= 0) {
      r = {left, top, uint32_t(right - left), uint32_t(bottom - top)};
    } else {
      r = {0, 0, target_width, target_height};
    }
    r.covers_target = r.x == 0 && r.y == 0 && r.width == target_width && r.height == target_height;
    return r;
  }
};

}  // namespace topspin4::native
