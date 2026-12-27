#ifndef AMLA_CONVOLVER_H
#define AMLA_CONVOLVER_H

#include <atomic>
#include <complex>
#include <vector>

/**
 * Clean-room uniform partitioned FFT convolver (overlap-add) for stereo PCM
 * headphone correction and user-supplied impulse responses.
 *
 * Partition = 256 samples, FFT = 512, up to 128 partitions (~0.68 s at 48 kHz).
 * Handles arbitrary Media3 buffer sizes via persistent per-channel FIFOs;
 * buffering latency is at most one partition (5.3 ms at 48 kHz).
 * IR loading is off the RT path; processing uses no locks or allocations.
 */
class AmlaConvolver {
public:
    static constexpr int kPartition = 256;
    static constexpr int kFftSize = kPartition * 2;
    static constexpr int kMaxPartitions = 128;

    AmlaConvolver();

    /** Interleaved stereo impulse response float samples. */
    bool setImpulse(const float* interleavedIr, int frames);
    void clear();
    void setMix(float mix);
    void setBypass(bool bypass);
    bool isActive() const {
        return active_.load(std::memory_order_relaxed) &&
            !bypass_.load(std::memory_order_relaxed);
    }
    int irFrames() const { return irFrames_.load(std::memory_order_relaxed); }
    int bufferingLatencyFrames() const { return kPartition; }

    void process(float* interleaved, int frames);

private:
    using Complex = std::complex<double>;

    struct Bank {
        bool ready = false;
        int partitions = 0;
        std::vector<std::vector<Complex>> spectra[2]; // [channel][partition]
    };
    struct ChannelState {
        std::vector<float> inputFifo;
        std::vector<float> outputFifo;
        std::vector<std::vector<Complex>> ring; // P x kFftSize
        std::vector<float> tail;
        int writeIdx = 0;
    };

    static void fft(std::vector<Complex>& data, bool inverse);
    static std::vector<Complex> fftOf(const float* input, int count);
    void convolveBlock(int channel, const float* block);
    void resetState();

    std::atomic<bool> active_{false};
    std::atomic<bool> bypass_{true};
    std::atomic<float> mix_{1.0f};
    std::atomic<float> mixSmooth_{0.0f};
    std::atomic<int> irFrames_{0};

    Bank banks_[2];
    int currentBank_ = 0;
    ChannelState state_[2];
    std::vector<Complex> scratch_;
    float blockOut_[2][kPartition]{};
};

#endif // AMLA_CONVOLVER_H
