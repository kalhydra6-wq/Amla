#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <vector>

#include "amla_engine.h"
#include "amla_system_dsp.h"

namespace {

AmlaEngine* engineFrom(jlong handle) {
    return reinterpret_cast<AmlaEngine*>(handle);
}

int16_t floatToPcm16(float value) {
    const double clamped = std::max(-1.0, std::min(1.0, static_cast<double>(value)));
    return static_cast<int16_t>(std::lround(clamped * 32767.0));
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeCreate(JNIEnv*, jclass) {
    return reinterpret_cast<jlong>(new AmlaEngine());
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeRelease(JNIEnv*, jclass, jlong handle) {
    delete engineFrom(handle);
}

JNIEXPORT jint JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeChannels(JNIEnv*, jclass, jlong handle) {
    AmlaEngine* engine = engineFrom(handle);
    return engine == nullptr ? 0 : static_cast<jint>(engine->channels());
}

JNIEXPORT jfloat JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeGainReductionDb(JNIEnv*, jclass, jlong handle) {
    AmlaEngine* engine = engineFrom(handle);
    return engine == nullptr ? 0.0f : engine->gainReductionDb();
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeConfigure(
        JNIEnv*, jclass, jlong handle, jint sampleRate, jint channels) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->configure(sampleRate, channels);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetBypass(
        JNIEnv*, jclass, jlong handle, jboolean bypass) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->setBypass(bypass == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetDspMode(
        JNIEnv*, jclass, jlong handle, jint mode) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->setDspMode(mode);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetEnhancementStrength(
        JNIEnv*, jclass, jlong handle, jfloat strength) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->setEnhancementStrength(strength);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetDspBypass(
        JNIEnv*, jclass, jlong handle, jboolean bypass) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->setDspBypass(bypass == JNI_TRUE);
}

JNIEXPORT jint JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeDspLatencyFrames(JNIEnv*, jclass, jlong handle) {
    AmlaEngine* engine = engineFrom(handle);
    return engine == nullptr ? 0 : static_cast<jint>(engine->latencyFrames());
}

JNIEXPORT jboolean JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetConvolverImpulse(
        JNIEnv* env, jclass, jlong handle, jfloatArray ir) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine == nullptr || ir == nullptr) return JNI_FALSE;
    const jsize length = env->GetArrayLength(ir);
    if (length < 2 || (length % 2) != 0) return JNI_FALSE;
    std::vector<float> samples(static_cast<size_t>(length));
    env->GetFloatArrayRegion(ir, 0, length, samples.data());
    return engine->setConvolverImpulse(samples.data(), length / 2) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeClearConvolver(JNIEnv*, jclass, jlong handle) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->clearConvolver();
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetRampMs(
        JNIEnv*, jclass, jlong handle, jfloat ms) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine != nullptr) engine->setRampMs(ms);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetEq(
        JNIEnv* env, jclass, jlong handle, jint bandCount,
        jfloatArray frequencies, jfloatArray gains, jfloat q) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine == nullptr || frequencies == nullptr || gains == nullptr) return;
    const jsize count = env->GetArrayLength(frequencies);
    const jsize gainCount = env->GetArrayLength(gains);
    if (count <= 0 || count != gainCount) return;

    std::vector<float> frequencyValues(static_cast<size_t>(count));
    std::vector<float> gainValues(static_cast<size_t>(count));
    env->GetFloatArrayRegion(frequencies, 0, count, frequencyValues.data());
    env->GetFloatArrayRegion(gains, 0, count, gainValues.data());
    engine->setEq(bandCount, frequencyValues.data(), gainValues.data(), q);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeSetEqWithQ(
        JNIEnv* env, jclass, jlong handle, jint bandCount,
        jfloatArray frequencies, jfloatArray gains, jfloatArray qValues) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine == nullptr || frequencies == nullptr || gains == nullptr || qValues == nullptr) return;
    const jsize count = env->GetArrayLength(frequencies);
    const jsize gainCount = env->GetArrayLength(gains);
    const jsize qCount = env->GetArrayLength(qValues);
    if (count <= 0 || count != gainCount || count != qCount) return;

    std::vector<float> frequencyValues(static_cast<size_t>(count));
    std::vector<float> gainValues(static_cast<size_t>(count));
    std::vector<float> q(static_cast<size_t>(count));
    env->GetFloatArrayRegion(frequencies, 0, count, frequencyValues.data());
    env->GetFloatArrayRegion(gains, 0, count, gainValues.data());
    env->GetFloatArrayRegion(qValues, 0, count, q.data());
    engine->setEq(bandCount, frequencyValues.data(), gainValues.data(), q[0]);
    engine->setQ(bandCount, q.data());
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeProcess16(
        JNIEnv* env, jclass, jlong handle, jbyteArray data, jint frames) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine == nullptr || data == nullptr || frames <= 0) return;

    const jsize bytes = env->GetArrayLength(data);
    const int channels = engine->channels();
    const int samples = frames * channels;
    if (channels <= 0 || bytes < samples * 2) return;

    jbyte* raw = env->GetByteArrayElements(data, nullptr);
    if (raw == nullptr) return;
    const auto* pcm = reinterpret_cast<const int16_t*>(raw);

    float* buffer = engine->scratchBuffer(samples);
    if (buffer == nullptr) {
        env->ReleaseByteArrayElements(data, raw, 0);
        return;
    }
    for (int i = 0; i < samples; ++i) {
        buffer[i] = static_cast<float>(pcm[i]) / 32768.0f;
    }

    engine->process(buffer, frames);

    auto* output = reinterpret_cast<int16_t*>(raw);
    for (int i = 0; i < samples; ++i) {
        output[i] = floatToPcm16(buffer[i]);
    }
    env->ReleaseByteArrayElements(data, raw, 0);
}

JNIEXPORT void JNICALL
Java_com_amala_app_player_AmlaEngineJni_nativeProcessFloat(
        JNIEnv* env, jclass, jlong handle, jfloatArray data, jint frames) {
    AmlaEngine* engine = engineFrom(handle);
    if (engine == nullptr || data == nullptr || frames <= 0) return;

    const jsize length = env->GetArrayLength(data);
    const int channels = engine->channels();
    const int samples = frames * channels;
    if (channels <= 0 || length < samples) return;

    jfloat* raw = env->GetFloatArrayElements(data, nullptr);
    if (raw == nullptr) return;
    float* buffer = engine->scratchBuffer(samples);
    if (buffer == nullptr) {
        env->ReleaseFloatArrayElements(data, raw, 0);
        return;
    }
    std::memcpy(buffer, raw, static_cast<size_t>(samples) * sizeof(float));
    engine->process(buffer, frames);
    std::memcpy(raw, buffer, static_cast<size_t>(samples) * sizeof(float));
    env->ReleaseFloatArrayElements(data, raw, 0);
}

JNIEXPORT jboolean JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemStart(
        JNIEnv* env, jclass, jint sampleRate, jint dspMode, jfloat strength,
        jfloatArray frequencies, jfloatArray gains) {
    std::vector<float> f, g;
    if (frequencies != nullptr && gains != nullptr) {
        const jsize n = std::min(env->GetArrayLength(frequencies), env->GetArrayLength(gains));
        f.resize(static_cast<size_t>(n));
        g.resize(static_cast<size_t>(n));
        env->GetFloatArrayRegion(frequencies, 0, n, f.data());
        env->GetFloatArrayRegion(gains, 0, n, g.data());
    }
    return AmlaSystemDsp::instance().start(
        sampleRate, dspMode, strength, static_cast<int>(f.size()),
        f.empty() ? nullptr : f.data(), g.empty() ? nullptr : g.data()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemStop(JNIEnv*, jclass) {
    AmlaSystemDsp::instance().stop();
}

JNIEXPORT void JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemPush(
        JNIEnv* env, jclass, jbyteArray data, jint frames) {
    if (data == nullptr || frames <= 0) return;
    const jsize bytes = env->GetArrayLength(data);
    if (bytes < frames * 4) return;
    jbyte* raw = env->GetByteArrayElements(data, nullptr);
    if (raw == nullptr) return;
    AmlaSystemDsp::instance().pushPcm(reinterpret_cast<const int16_t*>(raw), frames);
    env->ReleaseByteArrayElements(data, raw, JNI_ABORT);
}

JNIEXPORT jint JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemUnderruns(JNIEnv*, jclass) {
    return static_cast<jint>(AmlaSystemDsp::instance().underruns());
}

JNIEXPORT jint JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemOverruns(JNIEnv*, jclass) {
    return static_cast<jint>(AmlaSystemDsp::instance().overruns());
}

JNIEXPORT jboolean JNICALL
Java_com_amala_app_audio_AmlaSystemDspKt_nativeSystemActive(JNIEnv*, jclass) {
    return AmlaSystemDsp::instance().active() ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
