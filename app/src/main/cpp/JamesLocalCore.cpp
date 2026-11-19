#include "JamesLocalCore.h"

#include <cstdlib>
#include <cstring>

extern "C" {
#include "jamesdsp/EELStdOutExtension.h"
#include "jamesdsp/jdsp/jdsp_header.h"
}

namespace {
void onStdOut(const char *text, void *user) {
    if (user != nullptr && text != nullptr) static_cast<JamesLocalCore *>(user)->AppendOutput(text);
}
} // namespace

JamesLocalCore::JamesLocalCore() {
    auto *d = static_cast<JamesDSPLib *>(malloc(sizeof(JamesDSPLib)));
    if (d == nullptr) return;
    memset(d, 0, sizeof(JamesDSPLib));
    JamesDSPGlobalMemoryAllocation();
    JamesDSPInit(d, 128, 48000);
    if (!JamesDSPGetMutexStatus(d)) {
        JamesDSPFree(d);
        free(d);
        JamesDSPGlobalMemoryDeallocation();
        return;
    }
    dsp_ = d;
    setStdOutHandler(onStdOut, this);
}

JamesLocalCore::~JamesLocalCore() {
    if (dsp_ == nullptr) return;
    setStdOutHandler(nullptr, nullptr);
    JamesDSPFree(dsp_);
    free(dsp_);
    dsp_ = nullptr;
    JamesDSPGlobalMemoryDeallocation();
}

void JamesLocalCore::AppendOutput(const char *text) {
    std::lock_guard<std::mutex> g(outMutex_);
    if (lastOutput_.size() < 16384) lastOutput_ += text;
}

std::string JamesLocalCore::TakeOutput() {
    std::lock_guard<std::mutex> g(outMutex_);
    std::string out;
    out.swap(lastOutput_);
    return out;
}

void JamesLocalCore::SetSampleRate(uint32_t rate, bool force) {
    if (dsp_ == nullptr || rate < 8000 || rate > 384000) return;
    JamesDSPSetSampleRate(dsp_, static_cast<float>(rate), force ? 1 : 0);
}

void JamesLocalCore::ProcessFloat(const float *in, float *out, size_t frames) {
    if (dsp_ == nullptr) {
        if (in != out) memcpy(out, in, frames * 2 * sizeof(float));
        return;
    }
    dsp_->processFloatMultiplexd(dsp_, const_cast<float *>(in), out, frames);
}

void JamesLocalCore::SetLimiter(double thresholdDb, double releaseMs) {
    if (dsp_ != nullptr) JLimiterSetCoefficients(dsp_, thresholdDb, releaseMs);
}

void JamesLocalCore::SetPostGain(double gainDb) {
    if (dsp_ != nullptr) JamesDSPSetPostGain(dsp_, gainDb);
}

bool JamesLocalCore::SetMultiEq(bool enable, int filterType, int interpolation,
                                const double *bands) {
    if (dsp_ == nullptr) return false;
    if (!enable || bands == nullptr) {
        MultimodalEqualizerDisable(dsp_);
        return true;
    }
    double f[15], g[15];
    memcpy(f, bands, sizeof(f));
    memcpy(g, bands + 15, sizeof(g));
    MultimodalEqualizerAxisInterpolation(dsp_, interpolation, filterType, f, g);
    MultimodalEqualizerEnable(dsp_, 1);
    return true;
}

bool JamesLocalCore::SetCompander(bool enable, float timeConstant, int granularity,
                                  int tfResolution, const double *bands) {
    if (dsp_ == nullptr) return false;
    if (!enable || bands == nullptr) {
        CompressorDisable(dsp_);
        return true;
    }
    double f[7], g[7];
    memcpy(f, bands, sizeof(f));
    memcpy(g, bands + 7, sizeof(g));
    CompressorSetParam(dsp_, timeConstant, granularity, tfResolution, 0);
    CompressorSetGain(dsp_, f, g, 1);
    CompressorEnable(dsp_, 1);
    return true;
}

bool JamesLocalCore::SetReverb(bool enable, int preset) {
    if (dsp_ == nullptr) return false;
    if (enable) {
        Reverb_SetParam(dsp_, preset);
        ReverbEnable(dsp_);
    } else {
        ReverbDisable(dsp_);
    }
    return true;
}

bool JamesLocalCore::SetConvolver(bool enable, float *impulse, int channels, int frames) {
    if (dsp_ == nullptr) return false;
    if (!enable || impulse == nullptr || channels <= 0 || frames <= 0) {
        Convolver1DDisable(dsp_);
        return true;
    }
    Convolver1DDisable(dsp_);
    const int ok = Convolver1DLoadImpulseResponse(dsp_, impulse, static_cast<unsigned>(channels),
                                                  static_cast<size_t>(frames), 1);
    if (ok <= 0) return false;
    Convolver1DEnable(dsp_);
    return true;
}

bool JamesLocalCore::SetDdc(bool enable, const std::string &text) {
    if (dsp_ == nullptr) return false;
    if (!enable || text.empty()) {
        DDCDisable(dsp_);
        return true;
    }
    std::string copy = text;
    DDCStringParser(dsp_, copy.data());
    if (DDCEnable(dsp_, 1) <= 0) {
        DDCDisable(dsp_);
        return false;
    }
    return true;
}

bool JamesLocalCore::SetArbitraryEq(bool enable, const std::string &text) {
    if (dsp_ == nullptr) return false;
    if (!enable || text.empty()) {
        ArbitraryResponseEqualizerDisable(dsp_);
        return true;
    }
    std::string copy = text;
    ArbitraryResponseEqualizerStringParser(dsp_, copy.data());
    ArbitraryResponseEqualizerEnable(dsp_, 1);
    return true;
}

bool JamesLocalCore::SetCrossfeed(bool enable, int mode, int customFcut, int customFeed) {
    if (dsp_ == nullptr) return false;
    if (mode == 99) {
        memset(&dsp_->advXF.bs2b, 0, sizeof(dsp_->advXF.bs2b));
        BS2BInit(&dsp_->advXF.bs2b[1], static_cast<unsigned>(dsp_->fs),
                 (static_cast<unsigned>(customFcut) | (static_cast<unsigned>(customFeed) << 16)));
        dsp_->advXF.mode = 1;
    } else {
        CrossfeedChangeMode(dsp_, mode);
    }
    if (enable) CrossfeedEnable(dsp_, 1); else CrossfeedDisable(dsp_);
    return true;
}

bool JamesLocalCore::SetBassBoost(bool enable, float maxGain) {
    if (dsp_ == nullptr) return false;
    if (enable) {
        BassBoostSetParam(dsp_, maxGain);
        BassBoostEnable(dsp_);
    } else {
        BassBoostDisable(dsp_);
    }
    return true;
}

bool JamesLocalCore::SetStereoEnhancement(bool enable, float level) {
    if (dsp_ == nullptr) return false;
    StereoEnhancementDisable(dsp_);
    StereoEnhancementSetParam(dsp_, level / 100.0f);
    if (enable) StereoEnhancementEnable(dsp_);
    return true;
}

bool JamesLocalCore::SetVacuumTube(bool enable, float level) {
    if (dsp_ == nullptr) return false;
    if (enable) {
        VacuumTubeSetGain(dsp_, level / 100.0f);
        VacuumTubeEnable(dsp_);
    } else {
        VacuumTubeDisable(dsp_);
    }
    return true;
}

int JamesLocalCore::SetLiveprog(bool enable, const std::string &code) {
    if (dsp_ == nullptr) return 0;
    lastError_.clear();
    LiveProgDisable(dsp_);
    if (code.empty()) return 1;
    std::string copy = code;
    const int ret = LiveProgStringParser(dsp_, copy.data());
    jdsp_unlock(dsp_); // same workaround RootlessJamesDSP applies after parsing
    const char *err = NSEEL_code_getcodeerror(dsp_->eel.vm);
    if (err != nullptr) lastError_ = err;
    if (ret > 0 && enable) LiveProgEnable(dsp_); else LiveProgDisable(dsp_);
    return ret;
}

std::string JamesLocalCore::ErrorText(int code) {
    const char *t = checkErrorCode(code);
    return t != nullptr ? t : "";
}
