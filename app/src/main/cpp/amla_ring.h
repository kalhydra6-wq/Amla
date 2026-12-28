#ifndef AMLA_RING_H
#define AMLA_RING_H

#include <atomic>
#include <cstdint>
#include <vector>

/**
 * Single-producer / single-consumer lock-free PCM ring.
 * Producer pushes int16 interleaved frames; consumer pulls float interleaved
 * frames. Overruns drop the oldest samples rather than growing latency.
 */
class PcmRing {
public:
    static constexpr int kChannels = 2;

    explicit PcmRing(int capacityFrames)
        : capacity_(static_cast<uint64_t>(capacityFrames > 0 ? capacityFrames : 1)),
          data_(static_cast<size_t>(capacity_) * kChannels, 0.0f) {}

    void reset() {
        read_.store(0, std::memory_order_release);
        write_.store(0, std::memory_order_release);
        underruns_.store(0, std::memory_order_relaxed);
        overruns_.store(0, std::memory_order_relaxed);
    }

    void push(const int16_t* interleaved, int frames) {
        if (interleaved == nullptr || frames <= 0) return;
        const uint64_t r = read_.load(std::memory_order_acquire);
        uint64_t w = write_.load(std::memory_order_relaxed);
        if (w - r + static_cast<uint64_t>(frames) > capacity_) {
            overruns_.fetch_add(1, std::memory_order_relaxed);
            write_.store(r, std::memory_order_release);
            w = r;
        }
        for (int i = 0; i < frames; ++i) {
            const size_t idx = static_cast<size_t>((w + static_cast<uint64_t>(i)) % capacity_) * kChannels;
            data_[idx] = static_cast<float>(interleaved[i * kChannels]) / 32768.0f;
            data_[idx + 1] = static_cast<float>(interleaved[i * kChannels + 1]) / 32768.0f;
        }
        write_.store(w + static_cast<uint64_t>(frames), std::memory_order_release);
    }

    /** Returns false on underrun (caller should output silence). */
    bool pull(float* out, int frames) {
        const uint64_t r = read_.load(std::memory_order_relaxed);
        const uint64_t w = write_.load(std::memory_order_acquire);
        const uint64_t available = w - r;
        if (available < static_cast<uint64_t>(frames)) {
            underruns_.fetch_add(1, std::memory_order_relaxed);
            for (int i = 0; i < frames * kChannels; ++i) out[i] = 0.0f;
            read_.store(r + available, std::memory_order_release);
            return false;
        }
        for (int i = 0; i < frames; ++i) {
            const size_t idx = static_cast<size_t>((r + static_cast<uint64_t>(i)) % capacity_) * kChannels;
            out[i * kChannels] = data_[idx];
            out[i * kChannels + 1] = data_[idx + 1];
        }
        read_.store(r + static_cast<uint64_t>(frames), std::memory_order_release);
        return true;
    }

    int underruns() const { return underruns_.load(std::memory_order_relaxed); }
    int overruns() const { return overruns_.load(std::memory_order_relaxed); }

private:
    uint64_t capacity_;
    std::vector<float> data_;
    std::atomic<uint64_t> read_{0};
    std::atomic<uint64_t> write_{0};
    std::atomic<int> underruns_{0};
    std::atomic<int> overruns_{0};
};

#endif // AMLA_RING_H
