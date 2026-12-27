#include "amla_convolver.h"

#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>

extern bool gAmlaDspDebugConvolver;

namespace {
constexpr double kPi = 3.14159265358979323846;
}

AmlaConvolver::AmlaConvolver() {
    scratch_.resize(kFftSize);
    for (int ch = 0; ch < 2; ++ch) {
        state_[ch].tail.assign(kFftSize * 2, 0.0f);
    }
}

void AmlaConvolver::fft(std::vector<Complex>& data, bool inverse) {
    const int n = static_cast<int>(data.size());
    for (int i = 1, j = 0; i < n; ++i) {
        int bit = n >> 1;
        for (; j & bit; bit >>= 1) j ^= bit;
        j ^= bit;
        if (i < j) std::swap(data[i], data[j]);
    }
    for (int len = 2; len <= n; len <<= 1) {
        const double angle = (inverse ? 2.0 : -2.0) * kPi / len;
        const Complex wlen(std::cos(angle), std::sin(angle));
        for (int i = 0; i < n; i += len) {
            Complex w(1.0, 0.0);
            for (int k = 0; k < len / 2; ++k) {
                const Complex u = data[i + k];
                const Complex v = data[i + k + len / 2] * w;
                data[i + k] = u + v;
                data[i + k + len / 2] = u - v;
                w *= wlen;
            }
        }
    }
    if (inverse) {
        for (auto& sample : data) sample /= static_cast<double>(n);
    }
}

std::vector<AmlaConvolver::Complex> AmlaConvolver::fftOf(const float* input, int count) {
    std::vector<Complex> out(kFftSize, Complex(0.0, 0.0));
    const int n = std::min(count, kFftSize);
    for (int i = 0; i < n; ++i) out[i] = Complex(input[i], 0.0);
    fft(out, false);
    return out;
}

bool AmlaConvolver::setImpulse(const float* ir, int frames) {
    if (ir == nullptr || frames <= 0) return false;
    const int partitions = (frames + kPartition - 1) / kPartition;
    if (partitions > kMaxPartitions) return false;

    Bank& bank = banks_[1 - currentBank_];
    for (int ch = 0; ch < 2; ++ch) {
        bank.spectra[ch].assign(partitions, std::vector<Complex>(kFftSize));
        for (int p = 0; p < partitions; ++p) {
            float block[kFftSize]{};
            const int start = p * kPartition;
            const int count = std::min(kPartition, frames - start);
            for (int i = 0; i < count; ++i) block[i] = ir[(start + i) * 2 + ch];
            bank.spectra[ch][p] = fftOf(block, kFftSize);
        }
    }
    bank.ready = true;
    bank.partitions = partitions;
    currentBank_ = 1 - currentBank_;
    irFrames_.store(frames, std::memory_order_relaxed);
    active_.store(true, std::memory_order_relaxed);
    bypass_.store(false, std::memory_order_relaxed);
    mixSmooth_.store(0.0f, std::memory_order_relaxed);
    resetState();
    return true;
}

void AmlaConvolver::clear() {
    active_.store(false, std::memory_order_relaxed);
    banks_[0].ready = false;
    banks_[1].ready = false;
    irFrames_.store(0, std::memory_order_relaxed);
    mixSmooth_.store(0.0f, std::memory_order_relaxed);
    resetState();
}

void AmlaConvolver::setMix(float mix) {
    mix_.store(std::max(0.0f, std::min(1.0f, mix)), std::memory_order_relaxed);
}

void AmlaConvolver::setBypass(bool bypass) {
    bypass_.store(bypass, std::memory_order_relaxed);
}

void AmlaConvolver::resetState() {
    for (int ch = 0; ch < 2; ++ch) {
        auto& st = state_[ch];
        st.inputFifo.clear();
        st.outputFifo.clear();
        st.ring.clear();
        std::fill(st.tail.begin(), st.tail.end(), 0.0f);
        st.writeIdx = 0;
    }
}

void AmlaConvolver::convolveBlock(int channel, const float* block) {
    if (gAmlaDspDebugConvolver) {
        for (int i = 0; i < kPartition; ++i) {
            if (!std::isfinite(block[i])) {
                std::printf("BLOCK NaN: ch=%d i=%d val=%g\n", channel, i, static_cast<double>(block[i]));
                break;
            }
        }
    }
    auto& st = state_[channel];
    const Bank& bank = banks_[currentBank_];
    const int partitions = bank.partitions;
    if (st.ring.size() != static_cast<size_t>(partitions)) {
        st.ring.assign(partitions, std::vector<Complex>(kFftSize, Complex(0.0, 0.0)));
        st.writeIdx = 0;
    }
    std::fill(st.tail.begin(), st.tail.end(), 0.0f);

    st.ring[st.writeIdx] = fftOf(block, kFftSize);
    for (int p = 0; p < partitions; ++p) {
        const int idx = (st.writeIdx - p + partitions) % partitions;
        const auto& X = st.ring[idx];
        const auto& H = bank.spectra[channel][p];
        for (int k = 0; k < kFftSize; ++k) scratch_[k] = X[k] * H[k];
        fft(scratch_, true);
        const int base = p * kPartition;
        for (int k = 0; k < kFftSize; ++k) {
            st.tail[base + k] += static_cast<float>(scratch_[k].real());
        }
        if (gAmlaDspDebugConvolver) {
            for (int k = 0; k < kFftSize; ++k) {
                if (!std::isfinite(scratch_[k].real())) {
                    std::printf("Convolver NaN: ch=%d p=%d k=%d idx=%d partitions=%d H=(%g,%g) X=(%g,%g) block0=%g b1=%g b2=%g\n",
                                channel, p, k, st.writeIdx, partitions,
                                static_cast<double>(bank.spectra[channel][p][k].real()),
                                static_cast<double>(bank.spectra[channel][p][k].imag()),
                                static_cast<double>(st.ring[(st.writeIdx - p + partitions) % partitions][k].real()),
                                static_cast<double>(st.ring[(st.writeIdx - p + partitions) % partitions][k].imag()),
                                static_cast<double>(block[0]),
                                static_cast<double>(block[1]),
                                static_cast<double>(block[2]));
                    break;
                }
            }
        }
    }
    if (gAmlaDspDebugConvolver) {
        for (int k = 0; k < kPartition; ++k) {
            if (!std::isfinite(st.tail[k])) {
                std::printf("Tail NaN: ch=%d k=%d idx=%d partitions=%d tailSize=%zu\n",
                            channel, k, st.writeIdx, partitions, st.tail.size());
                break;
            }
        }
    }
    const float targetMix = mix_.load(std::memory_order_relaxed);
    float smooth = mixSmooth_.load(std::memory_order_relaxed);
    smooth += (targetMix - smooth) * 0.25f;
    mixSmooth_.store(smooth, std::memory_order_relaxed);
    for (int i = 0; i < kPartition; ++i) {
        blockOut_[channel][i] = block[i] * (1.0f - smooth) + st.tail[i] * smooth;
    }
    st.writeIdx = (st.writeIdx + 1) % partitions;
}

void AmlaConvolver::process(float* interleaved, int frames) {
    if (interleaved == nullptr || frames <= 0) return;
    if (!active_.load(std::memory_order_relaxed) ||
        bypass_.load(std::memory_order_relaxed) ||
        !banks_[currentBank_].ready) return;

    for (int i = 0; i < frames; ++i) {
        state_[0].inputFifo.push_back(interleaved[i * 2]);
        state_[1].inputFifo.push_back(interleaved[i * 2 + 1]);
    }
    while (state_[0].inputFifo.size() >= static_cast<size_t>(kPartition) &&
           state_[1].inputFifo.size() >= static_cast<size_t>(kPartition)) {
        float block[2][kPartition];
        for (int i = 0; i < kPartition; ++i) {
            block[0][i] = state_[0].inputFifo[i];
            block[1][i] = state_[1].inputFifo[i];
        }
        state_[0].inputFifo.erase(state_[0].inputFifo.begin(), state_[0].inputFifo.begin() + kPartition);
        state_[1].inputFifo.erase(state_[1].inputFifo.begin(), state_[1].inputFifo.begin() + kPartition);
        convolveBlock(0, block[0]);
        convolveBlock(1, block[1]);
        for (int i = 0; i < kPartition; ++i) {
            state_[0].outputFifo.push_back(blockOut_[0][i]);
            state_[1].outputFifo.push_back(blockOut_[1][i]);
        }
    }
    const int ready = std::min(frames, static_cast<int>(state_[0].outputFifo.size()));
    for (int i = 0; i < ready; ++i) {
        interleaved[i * 2] = state_[0].outputFifo[i];
        interleaved[i * 2 + 1] = state_[1].outputFifo[i];
    }
    state_[0].outputFifo.erase(state_[0].outputFifo.begin(), state_[0].outputFifo.begin() + ready);
    state_[1].outputFifo.erase(state_[1].outputFifo.begin(), state_[1].outputFifo.begin() + ready);
    for (int i = ready; i < frames; ++i) {
        interleaved[i * 2] = 0.0f;
        interleaved[i * 2 + 1] = 0.0f;
    }
}
