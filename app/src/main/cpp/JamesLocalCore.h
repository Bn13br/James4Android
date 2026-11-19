#pragma once
// In-process libjamesdsp engine (same C library RootlessJamesDSP ships), wrapped so it can be
// driven from JNI and from a host test. Interleaved stereo float, separate in/out buffers.

#include <cstddef>
#include <cstdint>
#include <mutex>
#include <string>

struct dspsys;

class JamesLocalCore {
public:
    JamesLocalCore();
    ~JamesLocalCore();
    JamesLocalCore(const JamesLocalCore &) = delete;
    JamesLocalCore &operator=(const JamesLocalCore &) = delete;

    bool Valid() const { return dsp_ != nullptr; }

    void SetSampleRate(uint32_t rate, bool forceRefresh);
    void ProcessFloat(const float *in, float *out, size_t frames);

    void SetLimiter(double thresholdDb, double releaseMs);
    void SetPostGain(double gainDb);
    // bands = 15 frequencies followed by 15 gains (dB)
    bool SetMultiEq(bool enable, int filterType, int interpolation, const double *bands30);
    // bands = 7 frequencies followed by 7 gains
    bool SetCompander(bool enable, float timeConstant, int granularity, int tfResolution,
                      const double *bands14);
    bool SetReverb(bool enable, int preset);
    bool SetConvolver(bool enable, float *impulse, int channels, int frames);
    bool SetDdc(bool enable, const std::string &text);
    bool SetArbitraryEq(bool enable, const std::string &text);
    bool SetCrossfeed(bool enable, int mode, int customFcut, int customFeed);
    bool SetBassBoost(bool enable, float maxGain);
    bool SetStereoEnhancement(bool enable, float level);
    bool SetVacuumTube(bool enable, float level);
    // returns libjamesdsp's code (>0 ok). lastError() has the EEL error text, if any.
    int SetLiveprog(bool enable, const std::string &code);
    const std::string &LastError() const { return lastError_; }
    // Text printed by liveprog scripts (written from the audio thread, so mutex-guarded).
    std::string TakeOutput();
    static std::string ErrorText(int code);

    void AppendOutput(const char *text);

private:
    dspsys *dsp_ = nullptr;
    std::string lastError_;
    std::string lastOutput_;
    std::mutex outMutex_;
};
