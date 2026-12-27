#include "amla_system_dsp.h"

#include <algorithm>
#include <cmath>
#include <cstring>

#include <oboe/Oboe.h>

struct AmlaSystemDsp::OboeStream : oboe::AudioStreamCallback {
    AmlaSystemDsp* owner = nullptr;
    oboe::DataCallbackResult onAudioReady(
            oboe::AudioStream* /*stream*/, void* audioData, int32_t numFrames) override {
        if (owner == nullptr) return oboe::DataCallbackResult::Stop;
        owner->renderCallback(static_cast<float*>(audioData), numFrames);
        return oboe::DataCallbackResult::Continue;
    }
};

AmlaSystemDsp::AmlaSystemDsp() = default;
AmlaSystemDsp::~AmlaSystemDsp() { stop(); }

AmlaSystemDsp& AmlaSystemDsp::instance() {
    static AmlaSystemDsp singleton;
    return singleton;
}

bool AmlaSystemDsp::start(int sampleRate, int dspMode, float strength,
                          int eqCount, const float* eqFrequencies, const float* eqGains) {
    stop();
    if (sampleRate < 8'000 || sampleRate > 384'000) return false;

    ring_.assign(static_cast<size_t>(kRingFrames) * kChannelCount, 0.0f);
    read_.store(0, std::memory_order_release);
    write_.store(0, std::memory_order_release);
    underruns_.store(0, std::memory_order_relaxed);
    overruns_.store(0, std::memory_order_relaxed);

    engine_.configure(sampleRate, kChannelCount);
    engine_.setDspMode(dspMode);
    engine_.setEnhancementStrength(strength);
    engine_.setBypass(false);
    engine_.setDspBypass(false);
    if (eqCount > 0 && eqFrequencies != nullptr && eqGains != nullptr) {
        engine_.setEq(eqCount, eqFrequencies, eqGains, 1.4f);
    }

    auto callback = std::make_unique<OboeStream>();
    callback->owner = this;

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
           ->setSharingMode(oboe::SharingMode::Exclusive)
           ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
           ->setFormat(oboe::AudioFormat::Float)
           ->setChannelCount(kChannelCount)
           ->setSampleRate(sampleRate)
           ->setCallback(callback.get());

    std::shared_ptr<oboe::AudioStream> stream;
    const oboe::Result result = builder.openStream(stream);
    if (result != oboe::Result::OK || !stream) return false;

    const oboe::Result startResult = stream->requestStart();
    if (startResult != oboe::Result::OK) {
        stream->close();
        return false;
    }
    stream_ = std::move(callback);
    // Keep the stream alive via a second shared_ptr owned by the singleton.
    activeStream_ = std::move(stream);
    sampleRate_.store(sampleRate, std::memory_order_relaxed);
    active_.store(true, std::memory_order_release);
    return true;
}

void AmlaSystemDsp::stop() {
    active_.store(false, std::memory_order_release);
    if (activeStream_) {
        activeStream_->requestStop();
        activeStream_->close();
        activeStream_.reset();
    }
    stream_.reset();
}

void AmlaSystemDsp::pushPcm(const int16_t* interleaved, int frames) {
    if (!active_.load(std::memory_order_acquire) || interleaved == nullptr || frames <= 0) return;
    const uint64_t capacity = kRingFrames;
    const uint64_t r = read_.load(std::memory_order_acquire);
    uint64_t w = write_.load(std::memory_order_relaxed);
    if (w - r + static_cast<uint64_t>(frames) > capacity) {
        // Overrun: skip the oldest samples instead of growing latency forever.
        overruns_.fetch_add(1, std::memory_order_relaxed);
        write_.store(r, std::memory_order_release);
        w = r;
    }
    for (int i = 0; i < frames; ++i) {
        const size_t idx = static_cast<size_t>((w + static_cast<uint64_t>(i)) % capacity) * kChannelCount;
        ring_[idx] = static_cast<float>(interleaved[i * kChannelCount]) / 32768.0f;
        ring_[idx + 1] = static_cast<float>(interleaved[i * kChannelCount + 1]) / 32768.0f;
    }
    write_.store(w + static_cast<uint64_t>(frames), std::memory_order_release);
}

void AmlaSystemDsp::renderCallback(float* out, int frames) {
    const uint64_t capacity = kRingFrames;
    uint64_t r = read_.load(std::memory_order_relaxed);
    const uint64_t w = write_.load(std::memory_order_acquire);
    const uint64_t available = w - r;
    float* buffer = engine_.scratchBuffer(frames * kChannelCount);
    if (buffer == nullptr) {
        std::memset(out, 0, static_cast<size_t>(frames) * kChannelCount * sizeof(float));
        return;
    }
    if (available < static_cast<uint64_t>(frames)) {
        underruns_.fetch_add(1, std::memory_order_relaxed);
        std::memset(buffer, 0, static_cast<size_t>(frames) * kChannelCount * sizeof(float));
        // Consume what is available so the ring stays aligned.
        r += available;
    } else {
        for (int i = 0; i < frames; ++i) {
            const size_t idx = static_cast<size_t>((r + static_cast<uint64_t>(i)) % capacity) * kChannelCount;
            buffer[i * kChannelCount] = ring_[idx];
            buffer[i * kChannelCount + 1] = ring_[idx + 1];
        }
        r += static_cast<uint64_t>(frames);
    }
    read_.store(r, std::memory_order_release);
    engine_.process(buffer, frames);
    std::memcpy(out, buffer, static_cast<size_t>(frames) * kChannelCount * sizeof(float));
}
