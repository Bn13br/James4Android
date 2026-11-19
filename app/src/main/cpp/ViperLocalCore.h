#pragma once

#include "viper/ViPER.h"
#include <cstddef>
#include <cstdint>
#include <mutex>
#include <vector>

// In-process ViPER engine for the rootless build.
//
// No audio_effects HAL, no binder service and no root: the DSP (ViPERDSP) is driven
// directly by the capture thread (process*) while the UI/service thread sends parameters
// (SetParam). The Android audio framework serialises effect commands and processing
// under one lock; this class reproduces that with a mutex.
class ViperLocalCore {
public:
    ViperLocalCore();

    void SetSamplingRate(uint32_t rate);

    // `payload` uses the same wire format the ViPER4Android app already produces
    // (ViperParamPayload.kt): LE u32 type, i32 index, u32 count/size, then the value.
    bool SetParam(int32_t param, const uint8_t *payload, size_t size);

    // Interleaved stereo.
    void ProcessFloat(const float *in, float *out, uint32_t frames);
    void ProcessInt16(const int16_t *in, int16_t *out, uint32_t frames);

    uint64_t ProcessedFrames();
    uint32_t SamplingRate();
    uint32_t ConvolverKernelId();

private:
    void ProcessLocked(uint32_t frames);

    std::mutex mutex_;
    ViPER viper_;
    std::vector<float> work_;
};
