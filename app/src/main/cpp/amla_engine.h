#ifndef AMLA_ENGINE_H
#define AMLA_ENGINE_H

#include <array>
#include <atomic>
#include <vector>

#include "amla_dsp.h"

/**
 * Amla Engine — pure C++ DSP core.
 *
 * No Android dependencies here so the DSP can be tested and reused on its own.
 * The limiter is always active. EQ parameters are thread-safe and smoothed to
 * avoid clicks when the UI changes a band.
 */
class AmlaEngine {
public:
    static constexpr int kMaxBands = 31;

    AmlaEngine();

    void configure(int sampleRate, int channels);
    void setEq(int bandCount, const float* frequenciesHz, const float* gainsDb, float q);
    /** Per-band Q used by the PA-CEQ parametric curve. */
    void setQ(int bandCount, const float* q);
    void setBypass(bool bypass);
    void setRampMs(float ms);
    /** Smart enhancement mode: 0=Natural, 1=Powerful, 2=Studio. */
    void setDspMode(int mode);
    void setEnhancementStrength(float strength);
    void setDspBypass(bool bypass);
    void setDspRampMs(float ms);
    bool setConvolverImpulse(const float* interleavedIr, int frames);
    void clearConvolver();
    void setConvolverMix(float mix);
    void process(float* interleaved, int frames);
    /** Reusable scratch buffer for the JNI bridge; avoids per-buffer allocation. */
    float* scratchBuffer(int samples);

    int channels() const { return channels_.load(std::memory_order_relaxed); }
    int latencyFrames() const { return dspBypassed_.load(std::memory_order_relaxed) ? 0 : dsp_.latencyFrames(); }
    float gainReductionDb() const { return gainReduction_.load(std::memory_order_relaxed); }

private:
    struct Biquad {
        double b0 = 1.0, b1 = 0.0, b2 = 0.0;
        double a1 = 0.0, a2 = 0.0;
        double z1 = 0.0, z2 = 0.0;

        void reset();
        double process(double input);
        void designPeaking(double sampleRate, double frequencyHz, double q, double gainDb);
    };

    struct BandParams {
        std::atomic<float> frequency{1000.0f};
        std::atomic<float> q{1.0f};
        std::atomic<float> gainDb{0.0f};
    };

    std::atomic<int> sampleRate_{48000};
    std::atomic<int> channels_{2};
    std::atomic<int> bandCount_{0};
    std::atomic<bool> bypass_{false};
    std::atomic<float> rampMs_{80.0f};
    std::atomic<float> gainReduction_{0.0f};

    std::array<BandParams, kMaxBands> params_{};
    std::array<Biquad, kMaxBands> filters_{};
    std::array<double, kMaxBands> currentGain_{};
    std::array<double, kMaxBands> cachedGain_{};
    std::array<float, kMaxBands> cachedFrequency_{};
    std::array<float, kMaxBands> cachedQ_{};
    std::vector<float> scratch_;
    AmlaDsp dsp_;
    std::atomic<bool> dspBypassed_{false};

    double limiterGain_ = 1.0;
    double attackCoefficient_ = 0.05;
    double releaseCoefficient_ = 0.001;
};

#endif // AMLA_ENGINE_H
