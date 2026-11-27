#pragma once

#include <cmath>
#include <cstddef>
#include <cstdint>
#include <vector>

/**
 * Band-limited (windowed-sinc) resampling of a short impulse response from one sampling rate to another,
 * keeping its frequency response (magnitude) unchanged. `pad` input samples of silence are put in front of
 * the response so the sinc's pre-ringing around a sharp first sample is kept instead of being cut off
 * (cutting it costs about 1 dB of level); the result is therefore delayed by `pad` input samples.
 */
inline std::vector<float> ResampleKernel(
    const float *h, const size_t n, const double from_rate, const double to_rate,
    const int pad = 16, const int half_width = 24
) {
    std::vector<float> out;
    if (h == nullptr || n == 0 || from_rate <= 0.0 || to_rate <= 0.0) return out;

    constexpr double kPi = 3.14159265358979323846;
    const double ratio = to_rate / from_rate;
    const double fc = ratio < 1.0 ? ratio : 1.0;
    const double hw = half_width / fc;
    const size_t out_n =
        static_cast<size_t>(std::ceil((static_cast<double>(n) + pad + half_width) * ratio));
    out.assign(out_n, 0.0f);

    for (size_t m = 0; m < out_n; ++m) {
        const double t = static_cast<double>(m) / ratio - pad;
        long lo = static_cast<long>(std::ceil(t - hw));
        long hi = static_cast<long>(std::floor(t + hw));
        if (lo < 0) lo = 0;
        if (hi > static_cast<long>(n) - 1) hi = static_cast<long>(n) - 1;
        double acc = 0.0;
        for (long i = lo; i <= hi; ++i) {
            const double x = t - static_cast<double>(i);
            const double arg = kPi * fc * x;
            const double sinc = std::fabs(arg) < 1e-12 ? 1.0 : std::sin(arg) / arg;
            const double w = 0.5 + 0.5 * std::cos(kPi * x / hw);
            acc += static_cast<double>(h[i]) * fc * sinc * w;
        }
        out[m] = static_cast<float>(acc / ratio);
    }
    return out;
}
