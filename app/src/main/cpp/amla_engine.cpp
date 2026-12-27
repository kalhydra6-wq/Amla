#include "amla_engine.h"

#include <algorithm>
#include <cmath>

namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr double kMinGainDb = -15.0;
constexpr double kMaxGainDb = 15.0;
// -1 dBFS: the limiter is always engaged before the output is clamped.
constexpr double kLimiterThreshold = 0.8912509381337456;

double clampDouble(double value, double low, double high) {
    return std::max(low, std::min(value, high));
}

float clampFloat(float value, float low, float high) {
    return std::max(low, std::min(value, high));
}

} // namespace

AmlaEngine::AmlaEngine() {
    for (int i = 0; i < kMaxBands; ++i) {
        filters_[i].reset();
    }
}

void AmlaEngine::Biquad::reset() {
    z1 = 0.0;
    z2 = 0.0;
}

double AmlaEngine::Biquad::process(double input) {
    // Transposed direct form II.
    const double output = b0 * input + z1;
    z1 = b1 * input - a1 * output + z2;
    z2 = b2 * input - a2 * output;
    return output;
}

void AmlaEngine::Biquad::designPeaking(double sampleRate, double frequencyHz, double q, double gainDb) {
    const double rate = clampDouble(sampleRate, 8000.0, 384000.0);
    const double frequency = clampDouble(frequencyHz, 20.0, std::min(20000.0, rate * 0.45));
    const double resonance = clampDouble(q, 0.1, 10.0);
    const double gain = clampDouble(gainDb, kMinGainDb, kMaxGainDb);

    const double a = std::pow(10.0, gain / 40.0);
    const double omega = 2.0 * kPi * frequency / rate;
    const double alpha = std::sin(omega) / (2.0 * resonance);
    const double cosine = std::cos(omega);
    const double a0 = 1.0 + alpha / a;

    b0 = (1.0 + alpha * a) / a0;
    b1 = (-2.0 * cosine) / a0;
    b2 = (1.0 - alpha * a) / a0;
    a1 = (-2.0 * cosine) / a0;
    a2 = (1.0 - alpha / a) / a0;
    // Do NOT clear filter history here: gain/frequency redesigns happen while
    // audio is flowing, and zeroing the state creates audible clicks.
}

void AmlaEngine::configure(int sampleRate, int channels) {
    const int rate = static_cast<int>(clampDouble(static_cast<double>(sampleRate), 8000.0, 384000.0));
    const int count = static_cast<int>(clampDouble(static_cast<double>(channels), 1.0, 8.0));
    sampleRate_.store(rate, std::memory_order_relaxed);
    channels_.store(count, std::memory_order_relaxed);

    for (int i = 0; i < kMaxBands; ++i) {
        filters_[i].reset();
        currentGain_[i] = 0.0;
        cachedGain_[i] = 0.0;
        cachedFrequency_[i] = 0.0f;
        cachedQ_[i] = 0.0f;
    }

    const double attackSeconds = 0.002;
    const double releaseSeconds = 0.15;
    attackCoefficient_ = 1.0 - std::exp(-1.0 / (attackSeconds * rate));
    releaseCoefficient_ = 1.0 - std::exp(-1.0 / (releaseSeconds * rate));
    limiterGain_ = 1.0;
    gainReduction_.store(0.0f, std::memory_order_relaxed);
    dsp_.configure(rate, count);
    dsp_.setRampMs(rampMs_.load(std::memory_order_relaxed));
    dsp_.setBypass(dspBypassed_.load(std::memory_order_relaxed));
}

void AmlaEngine::setDspMode(int mode) {
    const int safe = std::max(0, std::min(2, mode));
    dsp_.setMode(static_cast<AmlaDsp::Mode>(safe));
}

void AmlaEngine::setEnhancementStrength(float strength) {
    dsp_.setStrength(strength);
}

void AmlaEngine::setDspBypass(bool bypass) {
    dspBypassed_.store(bypass, std::memory_order_relaxed);
    dsp_.setBypass(bypass);
}

void AmlaEngine::setDspRampMs(float ms) {
    dsp_.setRampMs(ms);
}

bool AmlaEngine::setConvolverImpulse(const float* ir, int frames) {
    return dsp_.setConvolverImpulse(ir, frames);
}

void AmlaEngine::clearConvolver() {
    dsp_.clearConvolver();
}

void AmlaEngine::setConvolverMix(float mix) {
    dsp_.setConvolverMix(mix);
}

void AmlaEngine::setEq(int bandCount, const float* frequenciesHz, const float* gainsDb, float q) {
    const int count = static_cast<int>(clampDouble(static_cast<double>(bandCount), 0.0, kMaxBands));
    const int previous = bandCount_.exchange(count, std::memory_order_acq_rel);
    if (previous != count) {
        for (int i = 0; i < kMaxBands; ++i) {
            filters_[i].reset();
        }
    }
    if (frequenciesHz == nullptr || gainsDb == nullptr) return;

    const float resonance = clampFloat(q, 0.1f, 10.0f);
    for (int i = 0; i < count; ++i) {
        params_[i].frequency.store(clampFloat(frequenciesHz[i], 20.0f, 20000.0f), std::memory_order_relaxed);
        params_[i].q.store(resonance, std::memory_order_relaxed);
        params_[i].gainDb.store(clampFloat(gainsDb[i], -15.0f, 15.0f), std::memory_order_relaxed);
    }
    // Native music DSP owns EQ when active; avoid applying the curve twice.
    dsp_.setGraphicEq(count, frequenciesHz, gainsDb, resonance);
}

void AmlaEngine::setQ(int bandCount, const float* q) {
    if (q == nullptr) return;
    const int count = static_cast<int>(clampDouble(static_cast<double>(bandCount), 0.0, kMaxBands));
    for (int i = 0; i < count; ++i) {
        params_[i].q.store(clampFloat(q[i], 0.1f, 10.0f), std::memory_order_relaxed);
    }
    dsp_.setGraphicEqQ(count, q);
}

void AmlaEngine::setBypass(bool bypass) {
    bypass_.store(bypass, std::memory_order_relaxed);
}

void AmlaEngine::setRampMs(float ms) {
    rampMs_.store(clampFloat(ms, 10.0f, 1000.0f), std::memory_order_relaxed);
}

float* AmlaEngine::scratchBuffer(int samples) {
    if (samples <= 0) return nullptr;
    if (static_cast<int>(scratch_.size()) < samples) {
        scratch_.resize(static_cast<size_t>(samples));
    }
    return scratch_.data();
}

void AmlaEngine::process(float* interleaved, int frames) {
    if (interleaved == nullptr || frames <= 0) return;

    const int rate = sampleRate_.load(std::memory_order_relaxed);
    const int channelCount = channels_.load(std::memory_order_relaxed);
    const int count = bandCount_.load(std::memory_order_relaxed);
    const bool bypass = bypass_.load(std::memory_order_relaxed);
    const float ramp = clampFloat(rampMs_.load(std::memory_order_relaxed), 10.0f, 1000.0f);

    const double rampFrames = std::max(1.0, rate * static_cast<double>(ramp) / 1000.0);
    const double blend = clampDouble(static_cast<double>(frames) / rampFrames, 0.0, 1.0);

    // Fallback peaking chain runs only when the music DSP is explicitly bypassed;
    // otherwise AmlaDsp applies the same curve before its multiband dynamics.
    if (!bypass && count > 0 && dspBypassed_.load(std::memory_order_relaxed)) {
        for (int band = 0; band < count; ++band) {
            const float frequency = params_[band].frequency.load(std::memory_order_relaxed);
            const float q = params_[band].q.load(std::memory_order_relaxed);
            const float target = params_[band].gainDb.load(std::memory_order_relaxed);
            currentGain_[band] += (static_cast<double>(target) - currentGain_[band]) * blend;
            if (frequency != cachedFrequency_[band] || q != cachedQ_[band] ||
                std::abs(currentGain_[band] - cachedGain_[band]) > 0.0001) {
                filters_[band].designPeaking(rate, frequency, q, currentGain_[band]);
                cachedFrequency_[band] = frequency;
                cachedQ_[band] = q;
                cachedGain_[band] = currentGain_[band];
            }
        }

        for (int frame = 0; frame < frames; ++frame) {
            const int base = frame * channelCount;
            for (int channel = 0; channel < channelCount; ++channel) {
                double value = interleaved[base + channel];
                for (int band = 0; band < count; ++band) {
                    value = filters_[band].process(value);
                }
                interleaved[base + channel] = static_cast<float>(clampDouble(value, -4.0, 4.0));
            }
        }
    }

    if (!dspBypassed_.load(std::memory_order_relaxed)) {
        // Dedicated multiband music DSP + always-on peak limiter.
        dsp_.process(interleaved, frames);
        gainReduction_.store(dsp_.gainReductionDb(), std::memory_order_relaxed);
        return;
    }

    // Fallback limiter when the music DSP is explicitly bypassed.
    for (int frame = 0; frame < frames; ++frame) {
        const int base = frame * channelCount;
        double peak = 0.0;
        for (int channel = 0; channel < channelCount; ++channel) {
            peak = std::max(peak, std::abs(static_cast<double>(interleaved[base + channel])));
        }
        const double target = peak > kLimiterThreshold ? kLimiterThreshold / peak : 1.0;
        if (target < limiterGain_) {
            limiterGain_ = std::max(target, limiterGain_ - attackCoefficient_);
        } else {
            limiterGain_ = std::min(1.0, limiterGain_ + releaseCoefficient_);
        }
        for (int channel = 0; channel < channelCount; ++channel) {
            interleaved[base + channel] = static_cast<float>(
                clampDouble(interleaved[base + channel] * limiterGain_, -1.0, 1.0));
        }
    }

    gainReduction_.store(static_cast<float>(-20.0 * std::log10(std::max(limiterGain_, 1e-6))),
                         std::memory_order_relaxed);
}
