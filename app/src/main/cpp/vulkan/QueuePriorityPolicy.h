#pragma once
#include <array>
#include <cstdint>

namespace rawrcam::vulkan {
struct QueuePriorityPolicy {
    uint32_t queueCount;
    std::array<float, 2> priorities;
    bool stillQueueLowPriority() const noexcept {
        return queueCount > 1 && priorities[1] < priorities[0];
    }
};

inline QueuePriorityPolicy queuePriorityPolicy(uint32_t vendorId, uint32_t familyQueues,
                                               bool legacyMaliPriority = false) noexcept {
    // A continuously busy preview at 1.0 can starve still compute at 0.0 on
    // Mali. Equal local priorities allow still work to progress; existing
    // bounded submissions limit preview stalls. On Adreno/other GPUs, keep
    // preview at normal priority (0.5) above low-priority still work (0.0) so
    // Vulkan preview does not outrank Android's UI RenderThread.
    const bool mali = vendorId == 0x13B5u;
    if (mali) {
        return {familyQueues >= 2 ? 2u : 1u, {1.0f, legacyMaliPriority ? 0.0f : 1.0f}};
    }
    return {familyQueues >= 2 ? 2u : 1u, {0.5f, 0.0f}};
}
}  // namespace rawrcam::vulkan
