#ifndef AMLA_SYSTEM_DSP_H
#define AMLA_SYSTEM_DSP_H

#include <atomic>
#include <cstdint>
#include <memory>
#include <vector>

#include "amla_engine.h"

namespace oboe { class AudioStream; }

/**
 * Opt-in system-capture DSP bridge.
 *
 * Input: MediaProjection AudioPlaybackCapture PCM (48 kHz stereo int16) pushed
 * from the capture thread. Output: Google Oboe (Apache-2.0) low-latency
 * AudioStream callback, which pulls from a lock-free ring buffer and runs the
 * same AmlaEngine/AmlaDsp described in amla_dsp.h. No allocations or locks in
 * the audio callback. Only started after explicit user consent.
 */
class AmlaSystemDsp {
public:
    static constexpr int kChannelCount = 2;
    static constexpr int kRingFrames = 8192; // ~170 ms at 48 kHz

    static AmlaSystemDsp& instance();

    bool start(int sampleRate, int dspMode, float strength,
               int eqCount, const float* eqFrequencies, const float* eqGains);
    void stop();
    void pushPcm(const int16_t* interleaved, int frames);

    bool active() const { return active_.load(std::memory_order_acquire); }
    int underruns() const { return underruns_.load(std::memory_order_relaxed); }
    int overruns() const { return overruns_.load(std::memory_order_relaxed); }
    int sampleRate() const { return sampleRate_.load(std::memory_order_relaxed); }

    AmlaSystemDsp(const AmlaSystemDsp&) = delete;
    AmlaSystemDsp& operator=(const AmlaSystemDsp&) = delete;

private:
    AmlaSystemDsp() = default;
    ~AmlaSystemDsp() { stop(); }

    void renderCallback(float* out, int frames);

    std::atomic<bool> active_{false};
    std::atomic<int> sampleRate_{48000};
    std::atomic<int> underruns_{0};
    std::atomic<int> overruns_{0};

    // Monotonic indices; single producer (capture) / single consumer (Oboe).
    std::atomic<uint64_t> read_{0};
    std::atomic<uint64_t> write_{0};
    std::vector<float> ring_; // [kRingFrames * kChannelCount]

    AmlaEngine engine_;
    struct OboeStream;
    std::unique_ptr<OboeStream> stream_;
    std::shared_ptr<oboe::AudioStream> activeStream_;
};

#endif // AMLA_SYSTEM_DSP_H
