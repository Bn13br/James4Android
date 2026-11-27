#include "ViPERDDC.h"
#include "../../include/log.h"
#include "../constants.h"
#include <cmath>
#include <complex>

ViPERDDC::ViPERDDC() :
    enable_(false),
    set_coeffs_ok_(false),
    sampling_rate_(VIPER_DEFAULT_SAMPLING_RATE),
    arr_size_(0) {}

void ViPERDDC::Process(float *samples, const uint32_t size) {
    if (!set_coeffs_ok_ || arr_size_ == 0) return;
    if (!enable_) return;

    std::vector<std::array<float, 5>> *coeffs_arr;

    switch (sampling_rate_) {
        case 44100: {
            coeffs_arr = &coeffs_arr44100_;
            break;
        }
        case 48000: {
            coeffs_arr = &coeffs_arr48000_;
            break;
        }
        default: {
            if (coeffs_other_rate_ != sampling_rate_ || coeffs_arr_other_.size() != arr_size_) {
                return;
            }
            coeffs_arr = &coeffs_arr_other_;
            break;
        }
    }

    for (uint32_t i = 0; i < size * 2; i += 2) {
        float sample_l = samples[i];
        float sample_r = samples[i + 1];

        for (uint32_t j = 0; j < arr_size_; j++) {
            const std::array<float, 5> *coeffs = &(*coeffs_arr)[j];

            const float b0 = (*coeffs)[0];
            const float b1 = (*coeffs)[1];
            const float b2 = (*coeffs)[2];
            const float a1 = (*coeffs)[3];
            const float a2 = (*coeffs)[4];

            const float out_l = sample_l * b0 + x1_l_[j] * b1 + x2_l_[j] * b2
                                + y1_l_[j] * a1 + y2_l_[j] * a2;

            x2_l_[j] = x1_l_[j];
            x1_l_[j] = sample_l;
            y2_l_[j] = y1_l_[j];
            y1_l_[j] = out_l;

            sample_l = out_l;

            const float out_r = sample_r * b0 + x1_r_[j] * b1 + x2_r_[j] * b2
                                + y1_r_[j] * a1 + y2_r_[j] * a2;

            x2_r_[j] = x1_r_[j];
            x1_r_[j] = sample_r;
            y2_r_[j] = y1_r_[j];
            y1_r_[j] = out_r;

            sample_r = out_r;
        }

        samples[i] = sample_l;
        samples[i + 1] = sample_r;
    }
}

void ViPERDDC::Reset() {
    if (!set_coeffs_ok_) return;
    if (arr_size_ == 0) return;

    memset(x1_l_.data(), 0, arr_size_ * sizeof(float));
    memset(x1_r_.data(), 0, arr_size_ * sizeof(float));
    memset(x2_l_.data(), 0, arr_size_ * sizeof(float));
    memset(x2_r_.data(), 0, arr_size_ * sizeof(float));
    memset(y1_l_.data(), 0, arr_size_ * sizeof(float));
    memset(y1_r_.data(), 0, arr_size_ * sizeof(float));
    memset(y2_l_.data(), 0, arr_size_ * sizeof(float));
    memset(y2_r_.data(), 0, arr_size_ * sizeof(float));
}

void ViPERDDC::SetEnable(const bool enable) {
    if (enable_ != enable) {
        enable_ = enable;
        if (enable) {
            Reset();
        }
    }
}

void ViPERDDC::SetCoeffs(
    const uint32_t coeffs_size, const float *coeffs_44100, const float *coeffs_48000
) {
    ReleaseResources();

    if (coeffs_size == 0) return;

    arr_size_ = coeffs_size / 5;
    coeffs_arr44100_.resize(arr_size_);
    coeffs_arr48000_.resize(arr_size_);

    for (uint32_t i = 0; i < arr_size_; i++) {
        coeffs_arr44100_[i][0] = coeffs_44100[i * 5];
        coeffs_arr44100_[i][1] = coeffs_44100[i * 5 + 1];
        coeffs_arr44100_[i][2] = coeffs_44100[i * 5 + 2];
        coeffs_arr44100_[i][3] = coeffs_44100[i * 5 + 3];
        coeffs_arr44100_[i][4] = coeffs_44100[i * 5 + 4];

        coeffs_arr48000_[i][0] = coeffs_48000[i * 5];
        coeffs_arr48000_[i][1] = coeffs_48000[i * 5 + 1];
        coeffs_arr48000_[i][2] = coeffs_48000[i * 5 + 2];
        coeffs_arr48000_[i][3] = coeffs_48000[i * 5 + 3];
        coeffs_arr48000_[i][4] = coeffs_48000[i * 5 + 4];
    }

    x1_l_.resize(arr_size_);
    x1_r_.resize(arr_size_);
    x2_l_.resize(arr_size_);
    x2_r_.resize(arr_size_);
    y1_l_.resize(arr_size_);
    y1_r_.resize(arr_size_);
    y2_l_.resize(arr_size_);
    y2_r_.resize(arr_size_);

    set_coeffs_ok_ = true;
    BuildOtherRate();
}

void ViPERDDC::SetSamplingRate(const uint32_t sampling_rate) {
    if (sampling_rate_ != sampling_rate) {
        sampling_rate_ = sampling_rate;
        BuildOtherRate();
        Reset();
    }
}

namespace {

/** One root of a z-domain quadratic, moved to another sampling rate keeping its physical frequency and decay time. */
void MapRoots(const double c1, const double c2, const double k, double &o1, double &o2) {
    // z^2 + c1 z + c2
    const double disc = c1 * c1 - 4.0 * c2;
    if (disc >= 0.0) {
        const double s = std::sqrt(disc);
        const double r1 = (-c1 + s) / 2.0;
        const double r2 = (-c1 - s) / 2.0;
        auto map_real = [k](const double r) {
            return (r < 0.0 ? -1.0 : 1.0) * std::pow(std::fabs(r), k);
        };
        const double m1 = map_real(r1);
        const double m2 = map_real(r2);
        o1 = -(m1 + m2);
        o2 = m1 * m2;
    } else {
        const double mag = std::sqrt(c2);
        const double theta = std::atan2(std::sqrt(-disc) / 2.0, -c1 / 2.0);
        const double mm = std::pow(mag, k);
        o1 = -2.0 * mm * std::cos(theta * k);
        o2 = mm * mm;
    }
}

double MagAt(const double b0, const double b1, const double b2, const double a1, const double a2,
             const double fs, const double f) {
    const double w = 2.0 * 3.14159265358979323846 * f / fs;
    const std::complex<double> z1(std::cos(w), -std::sin(w));
    const std::complex<double> z2 = z1 * z1;
    const std::complex<double> num = b0 + b1 * z1 + b2 * z2;
    const std::complex<double> den = 1.0 - a1 * z1 - a2 * z2;
    return std::abs(num / den);
}

}  // namespace

// The .vdc data only holds coefficients for 44.1 and 48 kHz. For any other rate, each biquad of the closest
// set has its poles and zeros moved to the new rate (same frequency and decay time) and its level is matched
// over 20 Hz..16 kHz, so the correction curve stays where it is.
void ViPERDDC::BuildOtherRate() {
    coeffs_arr_other_.clear();
    coeffs_other_rate_ = 0;
    if (!set_coeffs_ok_ || arr_size_ == 0) return;
    if (sampling_rate_ == 44100 || sampling_rate_ == 48000) return;
    if (sampling_rate_ < 8000 || sampling_rate_ > 384000) return;

    const bool use44 = (sampling_rate_ % 44100 == 0);
    const double fs1 = use44 ? 44100.0 : 48000.0;
    const double fs2 = static_cast<double>(sampling_rate_);
    const double k = fs1 / fs2;
    const auto &src = use44 ? coeffs_arr44100_ : coeffs_arr48000_;

    coeffs_arr_other_.resize(arr_size_);
    const double f_hi = std::fmin(16000.0, 0.45 * std::fmin(fs1, fs2));
    for (uint32_t i = 0; i < arr_size_; i++) {
        const double b0 = src[i][0], b1 = src[i][1], b2 = src[i][2];
        const double a1 = src[i][3], a2 = src[i][4];
        if (std::fabs(b0) < 1e-12) {  // degenerate numerator: cannot be mapped, keep as is
            coeffs_arr_other_[i] = src[i];
            continue;
        }
        double nb1, nb2, na1, na2;
        MapRoots(b1 / b0, b2 / b0, k, nb1, nb2);
        MapRoots(-a1, -a2, k, na1, na2);  // denominator z^2 - a1 z - a2

        double acc = 0.0;
        constexpr int kPoints = 64;
        for (int p = 0; p < kPoints; p++) {
            const double f = 20.0 * std::pow(f_hi / 20.0, p / static_cast<double>(kPoints - 1));
            const double h1 = MagAt(b0, b1, b2, a1, a2, fs1, f);
            const double h2 = MagAt(1.0, nb1, nb2, -na1, -na2, fs2, f);
            if (h1 > 0.0 && h2 > 0.0) acc += std::log(h1) - std::log(h2);
        }
        const double g = std::exp(acc / kPoints);
        coeffs_arr_other_[i] = {
            static_cast<float>(g), static_cast<float>(g * nb1), static_cast<float>(g * nb2),
            static_cast<float>(-na1), static_cast<float>(-na2)
        };
    }
    coeffs_other_rate_ = sampling_rate_;
}

void ViPERDDC::ReleaseResources() {
    set_coeffs_ok_ = false;
    coeffs_arr_other_.clear();
    coeffs_other_rate_ = 0;

    coeffs_arr44100_.resize(0);
    coeffs_arr48000_.resize(0);

    x1_l_.resize(0);
    x1_r_.resize(0);
    x2_l_.resize(0);
    x2_r_.resize(0);
    y1_l_.resize(0);
    y1_r_.resize(0);
    y2_l_.resize(0);
    y2_r_.resize(0);
}
