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

    ring_.reset();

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
    if (!active_.load(std::memory_order_acquire)) return;
    ring_.push(interleaved, frames);
}

void AmlaSystemDsp::renderCallback(float* out, int frames) {
    float* buffer = engine_.scratchBuffer(frames * kChannelCount);
    if (buffer == nullptr) {
        std::memset(out, 0, static_cast<size_t>(frames) * kChannelCount * sizeof(float));
        return;
    }
    ring_.pull(buffer, frames);
    engine_.process(buffer, frames);
    std::memcpy(out, buffer, static_cast<size_t>(frames) * kChannelCount * sizeof(float));
}
