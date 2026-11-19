#include "ViperLocalCore.h"
#include "include/log.h"
#include <algorithm>
#include <cstring>

namespace {

constexpr size_t kHeaderSize = sizeof(uint32_t) + sizeof(int32_t) + sizeof(uint32_t);
constexpr uint32_t kMaxChunkFrames = 4096;

// Same decoding as ViperContext.cpp (ViPERFX_RE), so the app's payloads are unchanged.
bool DecodeParamValue(const uint8_t *bytes, size_t byte_count, viper::ParamValue *out) {
    if (bytes == nullptr || out == nullptr || byte_count < kHeaderSize) return false;

    uint32_t type;
    uint32_t count_or_size;
    std::memcpy(&type, bytes, sizeof(type));
    std::memcpy(&out->index, bytes + sizeof(type), sizeof(out->index));
    std::memcpy(&count_or_size, bytes + sizeof(type) + sizeof(out->index),
                sizeof(count_or_size));

    out->type = static_cast<viper::ParamValueType>(type);
    const uint8_t *payload = bytes + kHeaderSize;
    const size_t payload_size = byte_count - kHeaderSize;

    switch (out->type) {
        case viper::ParamValueType::kBool:
            if (count_or_size != 1 || payload_size != 1) return false;
            out->bool_value = payload[0] != 0;
            return true;
        case viper::ParamValueType::kInt:
            if (count_or_size != 1 || payload_size != sizeof(int32_t)) return false;
            std::memcpy(&out->int_value, payload, sizeof(out->int_value));
            return true;
        case viper::ParamValueType::kFloat:
            if (count_or_size != 1 || payload_size != sizeof(float)) return false;
            std::memcpy(&out->float_value, payload, sizeof(out->float_value));
            return true;
        case viper::ParamValueType::kFloatArray:
            if (payload_size != count_or_size * sizeof(float)) return false;
            out->float_array = reinterpret_cast<const float *>(payload);
            out->float_count = count_or_size;
            return true;
        case viper::ParamValueType::kBytes:
            if (payload_size != count_or_size) return false;
            out->bytes = payload;
            out->byte_count = count_or_size;
            return true;
        case viper::ParamValueType::kIntArray:
            if (payload_size != count_or_size * sizeof(int32_t)) return false;
            out->int_array = reinterpret_cast<const int32_t *>(payload);
            out->int_count = count_or_size;
            return true;
        default:
            return false;
    }
}

// Flush denormals to zero while processing, like the original driver does.
struct FlushToZero {
#if defined(__aarch64__)
    uint64_t orig;
    FlushToZero() {
        asm volatile("mrs %0, fpcr" : "=r"(orig));
        asm volatile("msr fpcr, %0" ::"r"(orig | (1 << 24)));
    }
    ~FlushToZero() { asm volatile("msr fpcr, %0" ::"r"(orig)); }
#elif defined(__arm__)
    uint32_t orig;
    FlushToZero() {
        asm volatile("vmrs %0, fpscr" : "=r"(orig));
        asm volatile("vmsr fpscr, %0" ::"r"(orig | (1 << 24)));
    }
    ~FlushToZero() { asm volatile("vmsr fpscr, %0" ::"r"(orig)); }
#else
    FlushToZero() = default;
#endif
};

} // namespace

ViperLocalCore::ViperLocalCore() {
    work_.resize(size_t(kMaxChunkFrames) * 2);
}

void ViperLocalCore::SetSamplingRate(uint32_t rate) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (rate == viper_.GetSamplingRate()) return;
    viper_.SetSamplingRate(rate);
    // Effects cache rate-dependent state; rebuild them for the new rate.
    viper_.RequestEffectsReset();
}

bool ViperLocalCore::SetParam(int32_t param, const uint8_t *payload, size_t size) {
    viper::ParamValue value;
    if (!DecodeParamValue(payload, size, &value)) {
        VIPER_LOGE("SetParam(0x%x): malformed payload (%zu bytes)", param, size);
        return false;
    }
    std::lock_guard<std::mutex> lock(mutex_);
    return viper_.DispatchParamValue(param, value);
}

void ViperLocalCore::ProcessLocked(uint32_t frames) {
    FlushToZero ftz;
    viper_.Process(work_, frames);
}

void ViperLocalCore::ProcessFloat(const float *in, float *out, uint32_t frames) {
    std::lock_guard<std::mutex> lock(mutex_);
    uint32_t done = 0;
    while (done < frames) {
        const uint32_t n = std::min(kMaxChunkFrames, frames - done);
        std::memcpy(work_.data(), in + size_t(done) * 2, size_t(n) * 2 * sizeof(float));
        ProcessLocked(n);
        std::memcpy(out + size_t(done) * 2, work_.data(), size_t(n) * 2 * sizeof(float));
        done += n;
    }
}

void ViperLocalCore::ProcessInt16(const int16_t *in, int16_t *out, uint32_t frames) {
    std::lock_guard<std::mutex> lock(mutex_);
    uint32_t done = 0;
    while (done < frames) {
        const uint32_t n = std::min(kMaxChunkFrames, frames - done);
        for (size_t i = 0; i < size_t(n) * 2; i++) {
            work_[i] = float(in[size_t(done) * 2 + i]) / 32768.0f;
        }
        ProcessLocked(n);
        for (size_t i = 0; i < size_t(n) * 2; i++) {
            const float s = std::clamp(work_[i], -1.0f, 1.0f) * 32767.0f;
            out[size_t(done) * 2 + i] = static_cast<int16_t>(s);
        }
        done += n;
    }
}

uint64_t ViperLocalCore::ProcessedFrames() {
    std::lock_guard<std::mutex> lock(mutex_);
    return viper_.GetProcessedFrames();
}

uint32_t ViperLocalCore::SamplingRate() {
    std::lock_guard<std::mutex> lock(mutex_);
    return viper_.GetSamplingRate();
}

uint32_t ViperLocalCore::ConvolverKernelId() {
    std::lock_guard<std::mutex> lock(mutex_);
    return viper_.GetConvolverKernelID();
}
