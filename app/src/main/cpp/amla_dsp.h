#ifndef AMLA_DSP_H
#define AMLA_DSP_H

#include <array>
#include <atomic>

/**
 * Amla Music DSP Engine — pure C++17, no Android dependencies.
 *
 * Real-time stereo floating-point PCM pipeline:
 *   1. Linkwitz-Riley 4-way-cascade 3-band crossover (low / mid / high)
 *   2. Dynamic bass enhancement + transient punch + controlled harmonics
 *   3. Vocal presence / clarity dynamic EQ + mud reduction
 *   4. Instrument separation via mid/side width with mono-safe bass
 *   5. Treble detail dynamic shelf + sibilance control
 *   6. Independent 3-band RMS compressor
 *   7. Always-on peak limiter with soft ceiling
 *
 * Zero added latency (IIR + feedback limiter), no resampling, no allocations
 * in the audio callback. Modes and strength are atomic for lock-free updates.
 */
class AmlaDsp {
public:
    enum class Mode {
        Natural = 0,
        Powerful = 1,
        Studio = 2,
    };

    static constexpr int kMaxChannels = 8;

    AmlaDsp();

    void configure(int sampleRate, int channels);
    void setMode(Mode mode);
    /** 0.0 = neutral enhancement (EQ still active), 1.0 = full mode character. */
    void setStrength(float strength);
    void setBypass(bool bypass);
    void setRampMs(float ms);
    void reset();

    /** In-place interleaved float PCM [-1..1+headroom]. frames = sample frames. */
    void process(float* interleaved, int frames);

    float gainReductionDb() const { return gainReduction_.load(std::memory_order_relaxed); }
    int latencyFrames() const { return 0; }
    int sampleRate() const { return sampleRate_.load(std::memory_order_relaxed); }
    int channels() const { return channels_.load(std::memory_order_relaxed); }
    Mode mode() const { return static_cast<Mode>(mode_.load(std::memory_order_relaxed)); }

private:
    struct Biquad {
        double b0 = 1.0, b1 = 0.0, b2 = 0.0;
        double a1 = 0.0, a2 = 0.0;
        double z1 = 0.0, z2 = 0.0;

        void reset();
        double process(double x);
        void lowPass(double rate, double hz, double q = 0.70710678);
        void highPass(double rate, double hz, double q = 0.70710678);
        void peaking(double rate, double hz, double q, double gainDb);
        void highShelf(double rate, double hz, double gainDb);
    };

    struct Crossover {
        // Linkwitz-Riley 4th order = two cascaded Butterworth 2nd-order sections.
        std::array<Biquad, 2> low;
        std::array<Biquad, 2> high;
        void configure(double rate, double hz);
        void reset();
        double lowOut(double x);
        double highOut(double x);
    };

    struct Compressor {
        double envelope = 0.0;
        double gain = 1.0;
        void configure(double rate, double threshold, double ratio, double attackMs, double releaseMs);
        double process(double absLevel, double sampleRate);
        void reset();

    private:
        double threshold_ = 0.5;
        double ratio_ = 2.0;
        double attack_ = 0.002;
        double release_ = 0.06;
    };

    struct ModeParams {
        double bassDb;          // static low-band lift
        double bassDynDb;       // additional dynamic low-band lift
        double punchDb;         // transient kick lift
        double harmonic;        // subtle 2nd-harmonic excitation (0..0.25)
        double presenceHz;
        double presenceDb;
        double mudDb;           // cut around 300 Hz
        double trebleDb;
        double sideGain;        // stereo width (>1 widens)
        double sideHighPassHz;
        double lowThreshold, lowRatio;
        double midThreshold, midRatio;
        double highThreshold, highRatio;
        double limiterThreshold;
        double maxMasterDb;
    };

    static ModeParams paramsFor(Mode mode);

    std::atomic<int> sampleRate_{48000};
    std::atomic<int> channels_{2};
    std::atomic<int> mode_{static_cast<int>(Mode::Natural)};
    std::atomic<float> strength_{1.0f};
    std::atomic<bool> bypass_{false};
    std::atomic<float> rampMs_{60.0f};
    std::atomic<float> gainReduction_{0.0f};

    ModeParams active_{};
    ModeParams target_{};
    double blend_ = 1.0;

    // Per-channel filter state: never share biquad history between L and R.
    std::array<Crossover, kMaxChannels> crossLow_{};
    std::array<Crossover, kMaxChannels> crossHigh_{};
    std::array<Biquad, kMaxChannels> presence_{};
    std::array<Biquad, kMaxChannels> mud_{};
    std::array<Biquad, kMaxChannels> treble_{};
    Biquad sideHighPass_{};

    Compressor compLow_{};
    Compressor compMid_{};
    Compressor compHigh_{};

    double bassEnv_ = 0.0;
    double punchEnv_ = 0.0;
    double midEnv_ = 0.0;
    double highEnv_ = 0.0;
    double limiterGain_ = 1.0;
    double limiterAttack_ = 0.002;
    double limiterRelease_ = 0.12;

    void updateParams(int rate);
    void configureFilters(int rate);
};

#endif // AMLA_DSP_H
