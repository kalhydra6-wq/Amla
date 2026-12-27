#include "amla_dsp.h"

#include <algorithm>
#include <cmath>
#include <cstdio>

namespace {

constexpr double kPi = 3.14159265358979323846;
constexpr double kEpsilon = 1e-9;

inline double clamp(double v, double lo, double hi) {
    return std::max(lo, std::min(v, hi));
}

inline double dbToLinear(double db) {
    return std::pow(10.0, db / 20.0);
}

inline double coeff(double seconds, double rate) {
    return 1.0 - std::exp(-1.0 / std::max(1e-6, seconds * rate));
}

} // namespace

void AmlaDsp::Biquad::reset() {
    z1 = 0.0;
    z2 = 0.0;
}

double AmlaDsp::Biquad::process(double x) {
    const double y = b0 * x + z1;
    z1 = b1 * x - a1 * y + z2;
    z2 = b2 * x - a2 * y;
    return y;
}

void AmlaDsp::Biquad::lowPass(double rate, double hz, double q) {
    const double w = 2.0 * kPi * clamp(hz, 20.0, rate * 0.45) / rate;
    const double alpha = std::sin(w) / (2.0 * clamp(q, 0.2, 4.0));
    const double cosw = std::cos(w);
    const double a0 = 1.0 + alpha;
    b0 = ((1.0 - cosw) * 0.5) / a0;
    b1 = (1.0 - cosw) / a0;
    b2 = b0;
    a1 = (-2.0 * cosw) / a0;
    a2 = (1.0 - alpha) / a0;
}

void AmlaDsp::Biquad::highPass(double rate, double hz, double q) {
    const double w = 2.0 * kPi * clamp(hz, 20.0, rate * 0.45) / rate;
    const double alpha = std::sin(w) / (2.0 * clamp(q, 0.2, 4.0));
    const double cosw = std::cos(w);
    const double a0 = 1.0 + alpha;
    b0 = ((1.0 + cosw) * 0.5) / a0;
    b1 = -(1.0 + cosw) / a0;
    b2 = b0;
    a1 = (-2.0 * cosw) / a0;
    a2 = (1.0 - alpha) / a0;
}

void AmlaDsp::Biquad::peaking(double rate, double hz, double q, double gainDb) {
    const double w = 2.0 * kPi * clamp(hz, 20.0, rate * 0.45) / rate;
    const double A = std::pow(10.0, clamp(gainDb, -18.0, 18.0) / 40.0);
    const double alpha = std::sin(w) / (2.0 * clamp(q, 0.2, 10.0));
    const double cosw = std::cos(w);
    const double a0 = 1.0 + alpha / A;
    b0 = (1.0 + alpha * A) / a0;
    b1 = (-2.0 * cosw) / a0;
    b2 = (1.0 - alpha * A) / a0;
    a1 = (-2.0 * cosw) / a0;
    a2 = (1.0 - alpha / A) / a0;
}

void AmlaDsp::Biquad::highShelf(double rate, double hz, double gainDb) {
    const double w = 2.0 * kPi * clamp(hz, 20.0, rate * 0.45) / rate;
    const double A = std::pow(10.0, clamp(gainDb, -18.0, 18.0) / 40.0);
    const double alpha = 0.5 * std::sin(w) * std::sqrt((A + 1.0 / A) + 1.0);
    const double cosw = std::cos(w);
    const double beta = 2.0 * std::sqrt(A) * alpha;
    const double a0 = (A + 1.0) - (A - 1.0) * cosw + beta;
    b0 = (A * ((A + 1.0) + (A - 1.0) * cosw + beta)) / a0;
    b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cosw)) / a0;
    b2 = (A * ((A + 1.0) + (A - 1.0) * cosw - beta)) / a0;
    a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cosw)) / a0;
    a2 = ((A + 1.0) - (A - 1.0) * cosw - beta) / a0;
}

void AmlaDsp::Crossover::configure(double rate, double hz) {
    // Two cascaded Q=0.7071 Butterworth sections => Linkwitz-Riley 4th order;
    // lowOut + highOut is phase-coherent and magnitude-flat at the split.
    for (auto& section : low) section.lowPass(rate, hz, 0.70710678);
    for (auto& section : high) section.highPass(rate, hz, 0.70710678);
}

void AmlaDsp::Crossover::reset() {
    for (auto& section : low) section.reset();
    for (auto& section : high) section.reset();
}

double AmlaDsp::Crossover::lowOut(double x) {
    return low[1].process(low[0].process(x));
}

double AmlaDsp::Crossover::highOut(double x) {
    return high[1].process(high[0].process(x));
}

void AmlaDsp::Compressor::configure(double rate, double threshold, double ratio,
                                    double attackMs, double releaseMs) {
    threshold_ = clamp(threshold, 0.02, 1.0);
    ratio_ = clamp(ratio, 1.0, 12.0);
    attack_ = coeff(attackMs / 1000.0, rate);
    release_ = coeff(releaseMs / 1000.0, rate);
}

void AmlaDsp::Compressor::reset() {
    envelope = 0.0;
    gain = 1.0;
}

double AmlaDsp::Compressor::process(double absLevel, double /*sampleRate*/) {
    const double c = absLevel >= envelope ? attack_ : release_;
    envelope += (absLevel - envelope) * c;
    double wanted = 1.0;
    if (envelope > threshold_) {
        const double overDb = 20.0 * std::log10(envelope / threshold_);
        const double reducedDb = overDb / ratio_ - overDb;
        wanted = dbToLinear(clamp(reducedDb, -18.0, 0.0));
    }
    const double smooth = absLevel >= envelope ? attack_ : release_;
    gain += (wanted - gain) * smooth;
    return gain;
}

AmlaDsp::ModeParams AmlaDsp::paramsFor(Mode mode) {
    switch (mode) {
        case Mode::Powerful:
            return {
                2.8, 3.6, 2.4, 0.14,
                3000.0, 2.6, -2.0, 2.2, 1.35, 140.0,
                0.42, 3.2, 0.55, 1.8, 0.55, 1.8,
                0.86, -1.2,
            };
        case Mode::Studio:
            return {
                0.6, 0.8, 0.7, 0.02,
                3400.0, 1.6, -1.6, 2.0, 1.08, 110.0,
                0.50, 3.0, 0.50, 2.5, 0.48, 2.2,
                0.90, -0.8,
            };
        case Mode::Natural:
        default:
            return {
                1.4, 1.6, 1.0, 0.05,
                2800.0, 1.8, -1.2, 1.4, 1.18, 120.0,
                0.60, 2.0, 0.62, 1.6, 0.60, 1.6,
                0.89, -0.6,
            };
    }
}

AmlaDsp::AmlaDsp() {
    active_ = paramsFor(Mode::Natural);
    target_ = active_;
    configure(48000, 2);
}

void AmlaDsp::configure(int sampleRate, int channels) {
    const int rate = static_cast<int>(clamp(static_cast<double>(sampleRate), 8000.0, 384000.0));
    const int count = static_cast<int>(clamp(static_cast<double>(channels), 1.0, kMaxChannels));
    sampleRate_.store(rate, std::memory_order_relaxed);
    channels_.store(count, std::memory_order_relaxed);
    configureFilters(rate);
    for (int ch = 0; ch < kMaxChannels; ++ch) {
        for (int i = 0; i < eqCount_; ++i) {
            eqFilters_[ch][i].peaking(
                rate,
                eqParams_[i].frequency.load(std::memory_order_relaxed),
                eqParams_[i].q.load(std::memory_order_relaxed),
                0.0);
        }
    }
    reset();
}

void AmlaDsp::setMode(Mode mode) {
    mode_.store(static_cast<int>(mode), std::memory_order_relaxed);
    target_ = paramsFor(mode);
    configureFilters(sampleRate_.load(std::memory_order_relaxed));
}

void AmlaDsp::setStrength(float strength) {
    strength_.store(clamp(static_cast<double>(strength), 0.0, 1.0), std::memory_order_relaxed);
}

void AmlaDsp::setBypass(bool bypass) {
    bypass_.store(bypass, std::memory_order_relaxed);
}

void AmlaDsp::setRampMs(float ms) {
    rampMs_.store(clamp(static_cast<float>(ms), 10.0f, 1000.0f), std::memory_order_relaxed);
}

void AmlaDsp::setGraphicEq(int bandCount, const float* frequenciesHz,
                           const float* gainsDb, float q) {
    const int count = static_cast<int>(clamp(static_cast<double>(bandCount), 0.0, kMaxBands));
    eqCount_ = count;
    if (frequenciesHz == nullptr || gainsDb == nullptr) return;
    const float resonance = clamp(static_cast<float>(q), 0.2f, 10.0f);
    for (int i = 0; i < count; ++i) {
        eqParams_[i].frequency.store(clamp(frequenciesHz[i], 20.0f, 20'000.0f), std::memory_order_relaxed);
        eqParams_[i].gainDb.store(clamp(gainsDb[i], -15.0f, 15.0f), std::memory_order_relaxed);
        eqParams_[i].q.store(resonance, std::memory_order_relaxed);
        for (int ch = 0; ch < kMaxChannels; ++ch) {
            eqFilters_[ch][i].peaking(
                sampleRate_.load(std::memory_order_relaxed),
                frequenciesHz[i], resonance, 0.0);
        }
    }
}

void AmlaDsp::setGraphicEqQ(int bandCount, const float* q) {
    if (q == nullptr) return;
    const int count = static_cast<int>(clamp(static_cast<double>(bandCount), 0.0, kMaxBands));
    for (int i = 0; i < count; ++i) {
        eqParams_[i].q.store(clamp(q[i], 0.2f, 10.0f), std::memory_order_relaxed);
    }
}

bool AmlaDsp::setConvolverImpulse(const float* ir, int frames) {
    return convolver_.setImpulse(ir, frames);
}

void AmlaDsp::clearConvolver() {
    convolver_.clear();
}

void AmlaDsp::setConvolverMix(float mix) {
    convolver_.setMix(mix);
}

void AmlaDsp::reset() {
    for (int ch = 0; ch < kMaxChannels; ++ch) {
        crossLow_[ch].reset();
        crossHigh_[ch].reset();
        presence_[ch].reset();
        mud_[ch].reset();
        treble_[ch].reset();
        for (int i = 0; i < kMaxBands; ++i) eqFilters_[ch][i].reset();
    }
    sideHighPass_.reset();
    compLow_.reset();
    compMid_.reset();
    compHigh_.reset();
    bassEnv_ = 0.0;
    punchEnv_ = 0.0;
    midEnv_ = 0.0;
    highEnv_ = 0.0;
    limiterGain_ = 1.0;
    gainReduction_.store(0.0f, std::memory_order_relaxed);
}

void AmlaDsp::updateParams(int rate) {
    const double rampMs = clamp(rampMs_.load(std::memory_order_relaxed), 10.0f, 1000.0f);
    blend_ = coeff(rampMs / 1000.0, rate);
}

void AmlaDsp::configureFilters(int rate) {
    const ModeParams& p = target_;
    for (int ch = 0; ch < kMaxChannels; ++ch) {
        crossLow_[ch].configure(rate, 180.0);
        crossHigh_[ch].configure(rate, 2500.0);
        presence_[ch].peaking(rate, p.presenceHz, 1.1, 3.0);
        mud_[ch].peaking(rate, 320.0, 1.0, -2.5);
        treble_[ch].highShelf(rate, 7000.0, 3.0);
    }
    sideHighPass_.highPass(rate, p.sideHighPassHz, 0.70710678);
    compLow_.configure(rate, p.lowThreshold, p.lowRatio, 12.0, 120.0);
    compMid_.configure(rate, p.midThreshold, p.midRatio, 8.0, 100.0);
    compHigh_.configure(rate, p.highThreshold, p.highRatio, 6.0, 90.0);
    limiterAttack_ = coeff(0.002, rate);
    limiterRelease_ = coeff(0.12, rate);
    updateParams(rate);
}

void AmlaDsp::process(float* interleaved, int frames) {
    if (interleaved == nullptr || frames <= 0) return;

    const int rate = sampleRate_.load(std::memory_order_relaxed);
    const int channelCount = channels_.load(std::memory_order_relaxed);
    const bool bypass = bypass_.load(std::memory_order_relaxed);
    const double strength = clamp(strength_.load(std::memory_order_relaxed), 0.0, 1.0);

    if (bypass) {
        gainReduction_.store(0.0f, std::memory_order_relaxed);
        return;
    }

    // Smooth mode transitions once per audio block (rampMs wall-clock time),
    // so the ramp is independent of buffer size and never clicks.
    const double rampSeconds = std::max(0.01, clamp(rampMs_.load(std::memory_order_relaxed), 10.0f, 1000.0f) / 1000.0);
    blend_ = 1.0 - std::exp(-static_cast<double>(frames) / std::max(1.0, rate * rampSeconds));
    const auto blendField = [this](double& current, double wanted) {
        current += (wanted - current) * blend_;
    };
    blendField(active_.bassDb, target_.bassDb);
    blendField(active_.bassDynDb, target_.bassDynDb);
    blendField(active_.punchDb, target_.punchDb);
    blendField(active_.harmonic, target_.harmonic);
    blendField(active_.presenceHz, target_.presenceHz);
    blendField(active_.presenceDb, target_.presenceDb);
    blendField(active_.mudDb, target_.mudDb);
    blendField(active_.trebleDb, target_.trebleDb);
    blendField(active_.sideGain, target_.sideGain);
    blendField(active_.sideHighPassHz, target_.sideHighPassHz);
    blendField(active_.lowThreshold, target_.lowThreshold);
    blendField(active_.lowRatio, target_.lowRatio);
    blendField(active_.midThreshold, target_.midThreshold);
    blendField(active_.midRatio, target_.midRatio);
    blendField(active_.highThreshold, target_.highThreshold);
    blendField(active_.highRatio, target_.highRatio);
    blendField(active_.limiterThreshold, target_.limiterThreshold);
    blendField(active_.maxMasterDb, target_.maxMasterDb);
    const ModeParams& p = active_;

    // Smooth native graphic/parametric EQ gains per block (click-free).
    for (int i = 0; i < eqCount_; ++i) {
        const double freq = eqParams_[i].frequency.load(std::memory_order_relaxed);
        const double q = eqParams_[i].q.load(std::memory_order_relaxed);
        const double target = eqParams_[i].gainDb.load(std::memory_order_relaxed);
        eqCurrent_[i] += (target - eqCurrent_[i]) * blend_;
        if (std::abs(eqCurrent_[i] - cachedEqGain_[i]) > 0.001 ||
            freq != cachedEqFreq_[i] || q != cachedEqQ_[i]) {
            for (int ch = 0; ch < channelCount; ++ch) {
                eqFilters_[ch][i].peaking(rate, freq, q, eqCurrent_[i]);
            }
            cachedEqGain_[i] = eqCurrent_[i];
            cachedEqFreq_[i] = freq;
            cachedEqQ_[i] = q;
        }
    }

    const double bassAttack = coeff(0.004, rate);
    const double bassRelease = coeff(0.075, rate);
    const double punchAttack = coeff(0.002, rate);
    const double punchRelease = coeff(0.085, rate);
    const double midSmooth = coeff(0.020, rate);
    const double highSmooth = coeff(0.015, rate);
    const double masterGain = dbToLinear(p.maxMasterDb * strength);

    for (int frame = 0; frame < frames; ++frame) {
        const int base = frame * channelCount;
        double bands[kMaxChannels][3];
        double bassMono = 0.0;

        for (int ch = 0; ch < channelCount; ++ch) {
            double input = interleaved[base + ch];
            for (int i = 0; i < eqCount_; ++i) {
                input = eqFilters_[ch][i].process(input);
            }
            const double upper = crossLow_[ch].highOut(input);
            bands[ch][0] = crossLow_[ch].lowOut(input);
            bands[ch][1] = crossHigh_[ch].lowOut(upper);
            bands[ch][2] = crossHigh_[ch].highOut(upper);
            if (ch < 2) bassMono += bands[ch][0] * 0.5;
        }
        if (channelCount == 1) bassMono = bands[0][0];

        const double bassLevel = std::abs(bassMono);
        bassEnv_ += (bassLevel - bassEnv_) * (bassLevel >= bassEnv_ ? bassAttack : bassRelease);
        const double punchTarget = std::max(0.0, bassLevel - bassEnv_ * 1.35);
        punchEnv_ += (punchTarget - punchEnv_) *
                     (punchTarget >= punchEnv_ ? punchAttack : punchRelease);
        const double midLevel = std::abs(bands[0][1]);
        midEnv_ += (midLevel - midEnv_) * (midLevel >= midEnv_ ? midSmooth * 2.0 : midSmooth);
        const double highLevel = std::abs(bands[0][2]);
        highEnv_ += (highLevel - highEnv_) * (highLevel >= highEnv_ ? highSmooth * 2.0 : highSmooth);

        const double dynamicBass = dbToLinear(
            (p.bassDb + p.bassDynDb * clamp(bassEnv_ * 2.5, 0.0, 1.0) +
             p.punchDb * clamp(punchEnv_ * 4.0, 0.0, 1.0)) * strength);
        const double presenceMix = clamp((p.presenceDb * strength *
            (0.45 + 0.55 * clamp(midEnv_ * 3.0, 0.0, 1.0))) / 3.0, 0.0, 1.0);
        const double mudMix = clamp((-p.mudDb * strength) / 2.5, 0.0, 1.0);
        const double deEsser = 1.0 - 0.30 * strength * clamp((highEnv_ - 0.30) * 3.0, 0.0, 1.0);
        const double trebleGain = dbToLinear(p.trebleDb * strength) * deEsser;
        const double trebleMix = clamp((p.trebleDb * strength * deEsser) / 3.0, 0.0, 1.0);

        for (int ch = 0; ch < channelCount; ++ch) {
            // Bass: dynamic lift + controlled second-harmonic excitation.
            double bass = bands[ch][0] * dynamicBass;
            if (p.harmonic > 0.0 && strength > 0.0) {
                bass += p.harmonic * strength * std::tanh(3.0 * bass) *
                        (0.25 + 0.75 * clamp(bassEnv_ * 3.0, 0.0, 1.0));
            }
            bass *= compLow_.process(std::abs(bass), rate);

            // Mid: vocal clarity (dynamic presence) + mud reduction.
            double mid = bands[ch][1];
            const double presenceOut = presence_[ch].process(mid);
            mid += (presenceOut - mid) * presenceMix;
            const double mudOut = mud_[ch].process(mid);
            mid += (mudOut - mid) * mudMix;
            mid *= compMid_.process(std::abs(mid), rate);

            // Treble: detail shelf with sibilance guard.
            double treble = bands[ch][2] * trebleGain;
            const double shelfOut = treble_[ch].process(treble);
            treble += (shelfOut - treble) * trebleMix * 0.35;
            treble *= compHigh_.process(std::abs(treble), rate);

            bands[ch][0] = bass;
            bands[ch][1] = mid;
            bands[ch][2] = treble;
        }

        // Recombine bands, then mid/side stereo width (bass kept mono).
        double left = 0.0, right = 0.0;
        for (int ch = 0; ch < channelCount; ++ch) {
            const double sum = bands[ch][0] + bands[ch][1] + bands[ch][2];
            if (ch == 0) left = sum;
            else if (ch == 1) right = sum;
        }
        if (channelCount >= 2) {
            const double mid = (left + right) * 0.5;
            double side = (left - right) * 0.5;
            side = sideHighPass_.process(side);
            side *= 1.0 + (p.sideGain - 1.0) * strength;
            left = (mid + side) * masterGain;
            right = (mid - side) * masterGain;
            interleaved[base] = static_cast<float>(left);
            interleaved[base + 1] = static_cast<float>(right);
            for (int ch = 2; ch < channelCount; ++ch) {
                interleaved[base + ch] = static_cast<float>((bands[ch][0] + bands[ch][1] + bands[ch][2]) * masterGain);
            }
        } else {
            interleaved[base] = static_cast<float>(left * masterGain);
        }

        // Always-on peak limiter + soft ceiling (no clipping).
        double peak = 0.0;
        for (int ch = 0; ch < channelCount; ++ch) {
            peak = std::max(peak, std::abs(static_cast<double>(interleaved[base + ch])));
        }
        const double target = peak > p.limiterThreshold ? p.limiterThreshold / peak : 1.0;
        if (target < limiterGain_) {
            limiterGain_ = std::max(target, limiterGain_ - limiterAttack_);
        } else {
            limiterGain_ = std::min(1.0, limiterGain_ + limiterRelease_);
        }
        for (int ch = 0; ch < channelCount; ++ch) {
            double out = interleaved[base + ch] * limiterGain_;
            if (std::abs(out) > p.limiterThreshold) {
                out = p.limiterThreshold * std::tanh(out / p.limiterThreshold);
            }
            interleaved[base + ch] = static_cast<float>(clamp(out, -1.0, 1.0));
        }
    }

    // Optional partitioned FFT convolution (headphone / room IR correction).
    // Soft ceiling afterwards prevents convolution overshoot from clipping.
    if (convolver_.isActive()) {
        extern bool gAmlaDspDebugConvolver;
        double before = 0.0;
        if (gAmlaDspDebugConvolver) {
            for (int i = 0; i < frames * channelCount; ++i) before += interleaved[i] * interleaved[i];
        }
        convolver_.process(interleaved, frames);
        if (gAmlaDspDebugConvolver) {
            double after = 0.0;
            for (int i = 0; i < frames * channelCount; ++i) after += interleaved[i] * interleaved[i];
            std::printf("AmlaDsp convolver: beforeRms=%.4f afterRms=%.4f frames=%d\n",
                        std::sqrt(before / std::max(1, frames * channelCount)),
                        std::sqrt(after / std::max(1, frames * channelCount)), frames);
        }
        for (int i = 0; i < frames * channelCount; ++i) {
            double v = interleaved[i];
            if (std::abs(v) > 0.95) v = 0.95 * std::tanh(v / 0.95);
            interleaved[i] = static_cast<float>(clamp(v, -1.0, 1.0));
        }
    }

    gainReduction_.store(static_cast<float>(-20.0 * std::log10(std::max(limiterGain_, 1e-6))),
                         std::memory_order_relaxed);
}
