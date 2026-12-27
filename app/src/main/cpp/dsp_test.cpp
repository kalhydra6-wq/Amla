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

bool gAmlaDspDebugConvolver = false;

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

    std::printf("\n=== Native graphic/parametric EQ accuracy ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        const float freqs[3] = {1000.0f, 1000.0f, 1000.0f};
        const float flat[3] = {0.0f, 0.0f, 0.0f};
        const float boost[3] = {6.0f, 0.0f, 0.0f};
        const float cut[3] = {-6.0f, 0.0f, 0.0f};
        dsp.setGraphicEq(3, freqs, flat, 1.4f);
        const Stats neutral = runTone(dsp, rate, 1000.0, 0.20);
        dsp.setGraphicEq(3, freqs, boost, 1.4f);
        const Stats up = runTone(dsp, rate, 1000.0, 0.20);
        dsp.setGraphicEq(3, freqs, cut, 1.4f);
        const Stats down = runTone(dsp, rate, 1000.0, 0.20);
        std::printf("1 kHz: flat=%+.2f dB, +6 dB band=%+.2f dB, -6 dB band=%+.2f dB\n",
                    neutral.gainDb, up.gainDb, down.gainDb);
        check(std::abs(up.gainDb - neutral.gainDb - 6.0) < 1.0, "Native EQ boost accuracy within 1 dB");
        check(std::abs(down.gainDb - neutral.gainDb + 6.0) < 1.0, "Native EQ cut accuracy within 1 dB");
        check(std::abs(neutral.gainDb) < 1.5, "Flat EQ response near unity");

        float thirtyOneFreq[31];
        float thirtyOneGain[31];
        for (int i = 0; i < 31; ++i) {
            thirtyOneFreq[i] = 20.0f * std::pow(1000.0f, i / 30.0f);
            thirtyOneGain[i] = 0.0f;
        }
        dsp.setGraphicEq(31, thirtyOneFreq, thirtyOneGain, 4.32f);
        const Stats wide = runTone(dsp, rate, 1000.0, 0.20, false, false, 2400, 4800);
        std::printf("31-band graphic EQ flat sweep at 1 kHz: %+.2f dB\n", wide.gainDb);
        check(std::isfinite(wide.gainDb), "31-band graphic EQ stable");
    }

    std::printf("\n=== Partitioned FFT convolution (headphone correction) ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.setStrength(0.0f); // isolate EQ/convolution from music enhancement
        dsp.setGraphicEq(0, nullptr, nullptr, 1.0f);

        const int irFrames = 512;
        std::vector<float> identity(irFrames * 2, 0.0f);
        identity[0] = identity[1] = 1.0f;
        {
            AmlaConvolver isolated;
            isolated.setImpulse(identity.data(), irFrames);
            std::vector<float> impulse(2048 * 2, 0.0f);
            impulse[0] = impulse[1] = 1.0f;
            isolated.process(impulse.data(), 2048);
            int peakIdx = 0;
            float peakVal = 0.0f;
            for (int i = 0; i < 2048; ++i) {
                if (std::abs(impulse[i * 2]) > peakVal) {
                    peakVal = std::abs(impulse[i * 2]);
                    peakIdx = i;
                }
            }
            std::printf("Isolated convolver identity: peak=%.4f at frame %d, out[0]=%.4f out[256]=%.4f\n",
                        peakVal, peakIdx, impulse[0], impulse[512]);
            std::vector<float> sine(50'000 * 2);
            for (int i = 0; i < 50'000; ++i) {
                sine[i * 2] = sine[i * 2 + 1] =
                    static_cast<float>(0.2 * std::sin(2.0 * kPi * 1000.0 * i / rate));
            }
            isolated.process(sine.data(), 50'000);
            int last = 49'000;
            int bad = 0, firstBad = -1;
            double finiteSum = 0.0;
            for (int i = 0; i < 50'000; ++i) {
                const float x = sine[i * 2];
                if (!std::isfinite(x)) { ++bad; if (firstBad < 0) firstBad = i; }
                else finiteSum += static_cast<double>(x) * x;
            }
            std::printf("Isolated convolver 1 kHz: in=%.4f out=%.4f nonfinite=%d first=%d finiteRms=%.4f\n",
                        sine[last * 2],
                        static_cast<float>(0.2 * std::sin(2.0 * kPi * 1000.0 * last / rate)),
                        bad, firstBad, std::sqrt(finiteSum / 50'000.0));
        }
        dsp.setConvolverImpulse(identity.data(), irFrames);
        {
            const int n = 50'000;
            std::vector<float> probe(n, 0.0f);
            for (int i = 0; i < n; ++i) probe[i] = static_cast<float>(0.2 * std::sin(2.0 * kPi * 1000.0 * i / rate));
            std::vector<float> stereo(n * 2);
            for (int i = 0; i < n; ++i) stereo[i * 2] = stereo[i * 2 + 1] = probe[i];
            dsp.process(stereo.data(), n);
            for (int idx : {500, 2000, 10000, 30000, 49000}) {
                std::printf("Debug identity IR frame %d: in=%.4f out=%.4f\n",
                            idx, probe[idx], stereo[idx * 2]);
            }
        }
        const Stats noConv = [&]() {
            dsp.clearConvolver();
            return runTone(dsp, rate, 1000.0, 0.20, false, false, 2048, 8192);
        }();
        std::printf("Strength=0 without convolution: 1 kHz gain=%+.2f dB\n", noConv.gainDb);
        gAmlaDspDebugConvolver = true;
        dsp.setConvolverImpulse(identity.data(), irFrames);
        const Stats id = runTone(dsp, rate, 1000.0, 0.20, false, false, 2048, 8192);
        gAmlaDspDebugConvolver = false;
        std::printf("Identity IR: 1 kHz gain=%+.2f dB, peak=%.4f, reported latency=%d frames\n",
                    id.gainDb, id.outputPeak, dsp.latencyFrames());
        check(std::abs(id.gainDb) < 1.0, "Identity IR preserves unity gain within 1 dB");

        std::vector<float> halfGain = identity;
        halfGain[0] = halfGain[1] = 0.5f;
        dsp.setConvolverImpulse(halfGain.data(), irFrames);
        const Stats half = runTone(dsp, rate, 1000.0, 0.20, false, false, 2048, 8192);
        std::printf("0.5x gain IR: measured 1 kHz gain=%+.2f dB (expected -6.02 dB)\n", half.gainDb);
        check(std::abs(half.gainDb + 6.02) < 1.0, "Convolution gain IR accurate within 1 dB");
        dsp.clearConvolver();
    }

    std::printf("\n=== Distortion (THD+N) and stereo correlation ===\n");
    {
        AmlaDsp dsp;
        dsp.configure(rate, 2);
        dsp.setMode(AmlaDsp::Mode::Powerful);
        dsp.reset();
        const int total = 48'000;
        std::vector<float> buf(static_cast<size_t>(total) * 2);
        for (int i = 0; i < total; ++i) {
            const float s = static_cast<float>(0.25 * std::sin(2.0 * kPi * 1000.0 * i / rate));
            buf[i * 2] = buf[i * 2 + 1] = s;
        }
        dsp.process(buf.data(), total);
        const int measured = 24'000;
        const int start = total - measured;
        auto magnitudeAt = [&](double hz) {
            double re = 0.0, im = 0.0;
            for (int i = 0; i < measured; ++i) {
                const double value = buf[(start + i) * 2];
                const double angle = 2.0 * kPi * hz * i / rate;
                re += value * std::cos(angle);
                im -= value * std::sin(angle);
            }
            return 2.0 * std::sqrt(re * re + im * im) / measured;
        };
        const double h1 = magnitudeAt(1000.0);
        double harmSq = 0.0;
        for (int h = 2; h <= 6; ++h) {
            const double m = magnitudeAt(1000.0 * h);
            harmSq += m * m;
        }
        const double thdPercent = 100.0 * std::sqrt(harmSq) / std::max(1e-9, h1);
        std::printf("1 kHz sine @ -12 dBFS, Powerful mode: THD (2-6th harmonics)=%.3f %%\n", thdPercent);
        check(thdPercent < 2.0, "Harmonic distortion under 2% on clean 1 kHz tone");

        // Stereo correlation for uncorrelated L/R noise-like input.
        dsp.reset();
        std::vector<float> stereo(static_cast<size_t>(total) * 2);
        double slr = 0.0, sll = 0.0, srr = 0.0;
        for (int i = 0; i < total; ++i) {
            const double l = 0.15 * std::sin(2.0 * kPi * 440.0 * i / rate);
            const double r = 0.15 * std::sin(2.0 * kPi * 660.0 * i / rate);
            stereo[i * 2] = static_cast<float>(l);
            stereo[i * 2 + 1] = static_cast<float>(r);
        }
        dsp.process(stereo.data(), total);
        for (int i = start; i < total; ++i) {
            const double l = stereo[i * 2], r = stereo[i * 2 + 1];
            slr += l * r; sll += l * l; srr += r * r;
        }
        const double corr = slr / std::max(1e-9, std::sqrt(sll * srr));
        std::printf("Stereo correlation (440 Hz L / 660 Hz R)=%.3f\n", corr);
        check(std::abs(corr) < 0.35, "Stereo channels stay decorrelated (<0.35 correlation)");
    }

    std::printf("\n%s (%d failures)\n", failures == 0 ? "ALL DSP CHECKS PASSED" : "DSP CHECKS FAILED", failures);
    return failures == 0 ? 0 : 1;
}
