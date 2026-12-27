// Standalone native DSP measurement harness (no Android runtime required).
// Build: g++ -std=c++17 -O2 -I app/src/main/cpp app/src/main/cpp/amla_dsp.cpp app/src/main/cpp/dsp_test.cpp -o /tmp/amla_dsp_test
#include "amla_dsp.h"

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <string>
#include <vector>

namespace {

constexpr double kPi = 3.14159265358979323846;

struct Stats {
    double inputRms = 0.0;
    double outputRms = 0.0;
    double inputPeak = 0.0;
    double outputPeak = 0.0;
    double gainDb = 0.0;
    int clipped = 0;
    double reductionDb = 0.0;
};

double rms(const std::vector<float>& v) {
    double sum = 0.0;
    for (float x : v) sum += static_cast<double>(x) * x;
    return v.empty() ? 0.0 : std::sqrt(sum / v.size());
}

double peak(const std::vector<float>& v) {
    double p = 0.0;
    for (float x : v) p = std::max(p, std::abs(static_cast<double>(x)));
    return p;
}

// Same input samples are given to both the unprocessed reference and the DSP.
Stats runTone(AmlaDsp& dsp, int rate, double hz, double amp,
              bool leftOnly = false, bool pureSide = false,
              int warmupFrames = 24000, int measureFrames = 48000) {
    dsp.reset();
    const int total = warmupFrames + measureFrames;
    std::vector<float> buffer(static_cast<size_t>(total) * 2);
    for (int i = 0; i < total; ++i) {
        const double s = amp * std::sin(2.0 * kPi * hz * i / rate);
        buffer[i * 2] = static_cast<float>(leftOnly ? s : (pureSide ? s : s));
        buffer[i * 2 + 1] = static_cast<float>(leftOnly ? 0.0 : (pureSide ? -s : s));
    }
    std::vector<float> original(buffer.begin() +
        static_cast<size_t>(warmupFrames) * 2, buffer.end());
    dsp.process(buffer.data(), total);
    std::vector<float> processed(buffer.begin() +
        static_cast<size_t>(warmupFrames) * 2, buffer.end());

    Stats st;
    st.inputRms = rms(original);
    st.outputRms = rms(processed);
    st.inputPeak = peak(original);
    st.outputPeak = peak(processed);
    st.gainDb = 20.0 * std::log10(std::max(1e-9, st.outputRms / std::max(1e-9, st.inputRms)));
    for (float x : processed) if (std::abs(x) >= 0.9999f) ++st.clipped;
    st.reductionDb = dsp.gainReductionDb();
    return st;
}

int failures = 0;
void check(bool ok, const std::string& message) {
    std::printf("[%s] %s\n", ok ? "PASS" : "FAIL", message.c_str());
    if (!ok) ++failures;
}

} // namespace

int main() {
    const int rate = 48'000;
    const std::vector<int> freqs = {60, 80, 120, 300, 1000, 3000, 8000, 12000};
    const std::vector<AmlaDsp::Mode> modes = {
        AmlaDsp::Mode::Natural, AmlaDsp::Mode::Powerful, AmlaDsp::Mode::Studio,
    };
    const char* modeNames[] = {"Natural", "Powerful", "Studio"};

    std::printf("=== AMLA native music DSP measurements (48 kHz stereo, sine amp=0.20) ===\n");
    std::printf("%-10s", "Mode");
    for (int hz : freqs) std::printf(" %8s", (std::to_string(hz) + "Hz").c_str());
    std::printf("\n");

    double bass80[3] = {};
    double vocal3k[3] = {};
    double mud300[3] = {};
    for (int m = 0; m < 3; ++m) {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.setMode(modes[m]);
        dsp.setStrength(1.0f);
        std::printf("%-10s", modeNames[m]);
        for (int hz : freqs) {
            const Stats st = runTone(dsp, rate, static_cast<double>(hz), 0.20);
            std::printf(" %+7.2f", st.gainDb);
            if (hz == 80) bass80[m] = st.gainDb;
            if (hz == 300) mud300[m] = st.gainDb;
            if (hz == 3000) vocal3k[m] = st.gainDb;
        }
        std::printf("\n");
    }

    std::printf("\n=== Frequency-response assertions (dB gain vs identical input) ===\n");
    check(bass80[1] > 2.0, "Powerful bass lift at 80 Hz > +2.0 dB (measured " +
          std::to_string(bass80[1]) + ")");
    check(bass80[1] > bass80[2] + 1.5, "Powerful bass > Studio bass by > 1.5 dB");
    for (int m = 0; m < 3; ++m) {
        check(vocal3k[m] > mud300[m] + 1.0,
              std::string(modeNames[m]) + " vocal 3 kHz > 300 Hz mud by > 1 dB");
        check(vocal3k[m] > 0.0,
              std::string(modeNames[m]) + " vocal presence > 0 dB (measured " +
              std::to_string(vocal3k[m]) + ")");
    }

    std::printf("\n=== Stereo channel behavior ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.setMode(AmlaDsp::Mode::Powerful);
        // Left-only input at 1 kHz: right channel must stay much quieter (no downmix).
        const int total = 48'000;
        std::vector<float> buf(static_cast<size_t>(total) * 2, 0.0f);
        for (int i = 0; i < total; ++i) {
            buf[i * 2] = static_cast<float>(0.25 * std::sin(2.0 * kPi * 1000.0 * i / rate));
        }
        std::vector<float> left(buf.begin(), buf.end());
        dsp.process(buf.data(), total);
        std::vector<float> lCh, rCh;
        for (int i = 0; i < total; ++i) {
            lCh.push_back(buf[i * 2]);
            rCh.push_back(buf[i * 2 + 1]);
        }
        std::printf("Left-only 1 kHz: L rms=%.5f, R rms=%.5f\n", rms(lCh), rms(rCh));
        check(rms(lCh) > rms(rCh) * 4.0, "Left/right separation preserved (>4:1)");

        // Pure stereo difference (L = -R) should be widened in Powerful mode.
        const Stats side = runTone(dsp, rate, 1000.0, 0.12, false, true);
        std::printf("Pure side L=-R: input rms=%.5f, output rms=%.5f (%+.2f dB)\n",
                    side.inputRms, side.outputRms, side.gainDb);
        check(side.gainDb > 0.8, "Stereo side signal widened (> +0.8 dB)");
    }

    std::printf("\n=== Peak levels, clipping and limiter ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.setMode(AmlaDsp::Mode::Powerful);
        dsp.reset();
        const int total = 48'000;
        std::vector<float> buf(static_cast<size_t>(total) * 2);
        for (int i = 0; i < total; ++i) {
            const double t = static_cast<double>(i) / rate;
            const double s = 0.70 * std::sin(2.0 * kPi * 80.0 * t) +
                             0.55 * std::sin(2.0 * kPi * 1000.0 * t);
            buf[i * 2] = buf[i * 2 + 1] = static_cast<float>(s);
        }
        const double inputPeak = peak(buf);
        dsp.process(buf.data(), total);
        int clipped = 0;
        for (float x : buf) if (std::abs(x) >= 0.9999f) ++clipped;
        std::printf("Hot mixed input peak=%.4f -> output peak=%.4f, clipped=%d, limiter GR=%.2f dB\n",
                    inputPeak, peak(buf), clipped, dsp.gainReductionDb());
        check(peak(buf) <= 1.0, "Output peak <= 1.0 (no hard clipping)");
        check(clipped == 0, "Zero full-scale clipped samples");
        check(dsp.gainReductionDb() > 0.0, "Peak limiter engaged (gain reduction > 0 dB)");
    }

    std::printf("\n=== Processing latency (impulse timing) ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.reset();
        const int total = 4'096;
        std::vector<float> buf(static_cast<size_t>(total) * 2, 0.0f);
        buf[1000 * 2] = buf[1000 * 2 + 1] = 0.5f;
        dsp.process(buf.data(), total);
        int maxFrame = 0;
        double maxAbs = 0.0;
        for (int i = 0; i < total; ++i) {
            const double a = std::abs(static_cast<double>(buf[i * 2]));
            if (a > maxAbs) { maxAbs = a; maxFrame = i; }
        }
        std::printf("Impulse at frame 1000 -> output peak at frame %d (latency=%d frames, %.2f ms)\n",
                    maxFrame, maxFrame - 1000, (maxFrame - 1000) * 1000.0 / rate);
        check(maxFrame - 1000 <= 1, "No buffering latency (<=1 sample / 0.02 ms causal IIR)");
        check(dsp.latencyFrames() == 0, "Reported latencyFrames() == 0");
    }

    std::printf("\n=== Sample rates, mono safety and bypass ===\n");
    {
        AmlaDsp dsp;
        for (int r : {44'100, 48'000, 96'000}) {
            dsp.configure(r, 2);
            const Stats st = runTone(dsp, r, 1000.0, 0.20, false, false, 4096, 8192);
            std::printf("rate=%d Hz: 1 kHz gain=%+.2f dB, peak=%.4f\n", r, st.gainDb, st.outputPeak);
            check(std::isfinite(st.outputRms) && st.outputPeak <= 1.0,
                  "Stable finite output at " + std::to_string(r) + " Hz");
        }
        dsp.configure(rate, 1);
        std::vector<float> mono(4096, 0.0f);
        for (int i = 0; i < 4096; ++i) mono[i] = static_cast<float>(0.2 * std::sin(2.0 * kPi * 200.0 * i / rate));
        dsp.process(mono.data(), 4096);
        check(std::isfinite(peak(mono)) && peak(mono) <= 1.0, "Mono PCM processed safely");

        std::vector<float> bypassBuf(1024, 0.37f);
        dsp.setBypass(true);
        dsp.process(bypassBuf.data(), 1024);
        check(std::all_of(bypassBuf.begin(), bypassBuf.end(),
                          [](float x) { return std::abs(x - 0.37f) < 1e-6f; }),
              "Bypass is bit-identical");
    }

    std::printf("\n=== CPU usage (48 kHz stereo, 20 x 1 s blocks) ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        std::vector<float> buf(static_cast<size_t>(rate) * 2);
        for (int i = 0; i < rate * 2; ++i) {
            buf[static_cast<size_t>(i)] = static_cast<float>(0.2 * std::sin(0.03 * i));
        }
        const auto start = std::chrono::steady_clock::now();
        for (int repeat = 0; repeat < 20; ++repeat) {
            std::vector<float> work = buf;
            dsp.process(work.data(), rate);
        }
        const auto elapsed = std::chrono::duration<double>(
            std::chrono::steady_clock::now() - start).count();
        const double usPerFrame = elapsed * 1e6 / (20.0 * rate);
        const double cpuPercent = usPerFrame * rate / 1e4;
        std::printf("Average %.2f us/frame (%.1f%% of one 48 kHz real-time core on this host)\n",
                    usPerFrame, cpuPercent);
        check(usPerFrame < 50.0, "Processing under 50 us/frame on CI host");
    }

    std::printf("\n%s (%d failures)\n", failures == 0 ? "ALL DSP CHECKS PASSED" : "DSP CHECKS FAILED", failures);
    return failures == 0 ? 0 : 1;
}
