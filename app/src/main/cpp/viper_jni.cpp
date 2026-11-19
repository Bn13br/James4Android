#include "ViperLocalCore.h"
#include <jni.h>

namespace {
inline ViperLocalCore *core(jlong h) { return reinterpret_cast<ViperLocalCore *>(h); }
} // namespace

#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL \
    Java_com_llsl_viper4android_rootless_ViperNative_##name

JNI(jlong, nCreate)(JNIEnv *, jobject) {
    return reinterpret_cast<jlong>(new ViperLocalCore());
}

JNI(void, nDestroy)(JNIEnv *, jobject, jlong h) { delete core(h); }

JNI(void, nSetSamplingRate)(JNIEnv *, jobject, jlong h, jint rate) {
    core(h)->SetSamplingRate(static_cast<uint32_t>(rate));
}

JNI(jboolean, nSetParam)(JNIEnv *env, jobject, jlong h, jint param, jbyteArray payload) {
    const jsize len = env->GetArrayLength(payload);
    jbyte *bytes = env->GetByteArrayElements(payload, nullptr);
    if (bytes == nullptr) return JNI_FALSE;
    const bool ok = core(h)->SetParam(param, reinterpret_cast<const uint8_t *>(bytes),
                                      static_cast<size_t>(len));
    env->ReleaseByteArrayElements(payload, bytes, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

// `frames` = number of stereo frames; arrays hold frames * 2 samples.
JNI(void, nProcessFloat)(JNIEnv *env, jobject, jlong h, jfloatArray in, jfloatArray out,
                         jint frames) {
    jfloat *pin = env->GetFloatArrayElements(in, nullptr);
    jfloat *pout = env->GetFloatArrayElements(out, nullptr);
    if (pin != nullptr && pout != nullptr) {
        core(h)->ProcessFloat(pin, pout, static_cast<uint32_t>(frames));
    }
    if (pin != nullptr) env->ReleaseFloatArrayElements(in, pin, JNI_ABORT);
    if (pout != nullptr) env->ReleaseFloatArrayElements(out, pout, 0);
}

JNI(void, nProcessInt16)(JNIEnv *env, jobject, jlong h, jshortArray in, jshortArray out,
                         jint frames) {
    jshort *pin = env->GetShortArrayElements(in, nullptr);
    jshort *pout = env->GetShortArrayElements(out, nullptr);
    if (pin != nullptr && pout != nullptr) {
        core(h)->ProcessInt16(pin, pout, static_cast<uint32_t>(frames));
    }
    if (pin != nullptr) env->ReleaseShortArrayElements(in, pin, JNI_ABORT);
    if (pout != nullptr) env->ReleaseShortArrayElements(out, pout, 0);
}

JNI(jlong, nProcessedFrames)(JNIEnv *, jobject, jlong h) {
    return static_cast<jlong>(core(h)->ProcessedFrames());
}

JNI(jint, nSamplingRate)(JNIEnv *, jobject, jlong h) {
    return static_cast<jint>(core(h)->SamplingRate());
}

JNI(jint, nConvolverKernelId)(JNIEnv *, jobject, jlong h) {
    return static_cast<jint>(core(h)->ConvolverKernelId());
}
