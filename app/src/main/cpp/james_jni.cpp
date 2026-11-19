#include "JamesLocalCore.h"
#include <jni.h>
#include <string>
#include <vector>

namespace {
inline JamesLocalCore *core(jlong h) { return reinterpret_cast<JamesLocalCore *>(h); }

std::string toStd(JNIEnv *env, jstring s) {
    if (s == nullptr) return {};
    const char *c = env->GetStringUTFChars(s, nullptr);
    if (c == nullptr) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}
} // namespace

#define JNI(ret, name) extern "C" JNIEXPORT ret JNICALL \
    Java_com_llsl_viper4android_rootless_james_JamesNative_##name

JNI(jlong, nCreate)(JNIEnv *, jobject) {
    auto *c = new JamesLocalCore();
    if (!c->Valid()) {
        delete c;
        return 0;
    }
    return reinterpret_cast<jlong>(c);
}

JNI(void, nDestroy)(JNIEnv *, jobject, jlong h) { delete core(h); }

JNI(void, nSetSampleRate)(JNIEnv *, jobject, jlong h, jint rate, jboolean force) {
    core(h)->SetSampleRate(static_cast<uint32_t>(rate), force == JNI_TRUE);
}

// frames = stereo frames; arrays hold frames * 2 interleaved samples. in != out.
JNI(void, nProcessFloat)(JNIEnv *env, jobject, jlong h, jfloatArray in, jfloatArray out,
                         jint frames) {
    jfloat *pin = env->GetFloatArrayElements(in, nullptr);
    jfloat *pout = env->GetFloatArrayElements(out, nullptr);
    if (pin != nullptr && pout != nullptr) core(h)->ProcessFloat(pin, pout, frames);
    if (pin != nullptr) env->ReleaseFloatArrayElements(in, pin, JNI_ABORT);
    if (pout != nullptr) env->ReleaseFloatArrayElements(out, pout, 0);
}

JNI(void, nSetLimiter)(JNIEnv *, jobject, jlong h, jdouble thr, jdouble rel) {
    core(h)->SetLimiter(thr, rel);
}

JNI(void, nSetPostGain)(JNIEnv *, jobject, jlong h, jdouble g) { core(h)->SetPostGain(g); }

JNI(jboolean, nSetMultiEq)(JNIEnv *env, jobject, jlong h, jboolean en, jint type, jint interp,
                           jdoubleArray bands) {
    if (bands == nullptr || env->GetArrayLength(bands) != 30) return JNI_FALSE;
    jdouble *b = env->GetDoubleArrayElements(bands, nullptr);
    const bool ok = core(h)->SetMultiEq(en == JNI_TRUE, type, interp, b);
    env->ReleaseDoubleArrayElements(bands, b, JNI_ABORT);
    return ok;
}

JNI(jboolean, nSetCompander)(JNIEnv *env, jobject, jlong h, jboolean en, jfloat tc, jint gran,
                             jint tfres, jdoubleArray bands) {
    if (bands == nullptr || env->GetArrayLength(bands) != 14) return JNI_FALSE;
    jdouble *b = env->GetDoubleArrayElements(bands, nullptr);
    const bool ok = core(h)->SetCompander(en == JNI_TRUE, tc, gran, tfres, b);
    env->ReleaseDoubleArrayElements(bands, b, JNI_ABORT);
    return ok;
}

JNI(jboolean, nSetReverb)(JNIEnv *, jobject, jlong h, jboolean en, jint preset) {
    return core(h)->SetReverb(en == JNI_TRUE, preset);
}

JNI(jboolean, nSetConvolver)(JNIEnv *env, jobject, jlong h, jboolean en, jfloatArray ir,
                             jint channels, jint frames) {
    if (en != JNI_TRUE || ir == nullptr || env->GetArrayLength(ir) < channels * frames) {
        return core(h)->SetConvolver(false, nullptr, 0, 0);
    }
    jfloat *p = env->GetFloatArrayElements(ir, nullptr);
    const bool ok = core(h)->SetConvolver(true, p, channels, frames);
    env->ReleaseFloatArrayElements(ir, p, JNI_ABORT);
    return ok;
}

JNI(jboolean, nSetDdc)(JNIEnv *env, jobject, jlong h, jboolean en, jstring text) {
    return core(h)->SetDdc(en == JNI_TRUE, toStd(env, text));
}

JNI(jboolean, nSetArbitraryEq)(JNIEnv *env, jobject, jlong h, jboolean en, jstring text) {
    return core(h)->SetArbitraryEq(en == JNI_TRUE, toStd(env, text));
}

JNI(jboolean, nSetCrossfeed)(JNIEnv *, jobject, jlong h, jboolean en, jint mode, jint fcut,
                             jint feed) {
    return core(h)->SetCrossfeed(en == JNI_TRUE, mode, fcut, feed);
}

JNI(jboolean, nSetBassBoost)(JNIEnv *, jobject, jlong h, jboolean en, jfloat gain) {
    return core(h)->SetBassBoost(en == JNI_TRUE, gain);
}

JNI(jboolean, nSetStereoEnhancement)(JNIEnv *, jobject, jlong h, jboolean en, jfloat level) {
    return core(h)->SetStereoEnhancement(en == JNI_TRUE, level);
}

JNI(jboolean, nSetVacuumTube)(JNIEnv *, jobject, jlong h, jboolean en, jfloat level) {
    return core(h)->SetVacuumTube(en == JNI_TRUE, level);
}

JNI(jint, nSetLiveprog)(JNIEnv *env, jobject, jlong h, jboolean en, jstring code) {
    return core(h)->SetLiveprog(en == JNI_TRUE, toStd(env, code));
}

JNI(jstring, nLiveprogError)(JNIEnv *env, jobject, jlong h, jint code) {
    std::string s = core(h)->LastError();
    if (s.empty()) s = JamesLocalCore::ErrorText(code);
    return env->NewStringUTF(s.c_str());
}

JNI(jstring, nTakeOutput)(JNIEnv *env, jobject, jlong h) {
    std::string s = core(h)->TakeOutput();
    return env->NewStringUTF(s.c_str());
}
