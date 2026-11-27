#include "LUFSTargeting.h"
#include "../constants.h"
#include <cmath>
#include <cstring>

LUFSTargeting::LUFSTargeting() :
    enable_(false),
    speed_(1),
    sampling_rate_(VIPER_DEFAULT_SAMPLING_RATE),
    window_size_(0),
    step_size_(0),
    sample_counter_(0),
    window_sample_count_(0),
    window_write_idx_(0),
    window_count_(0),
    target_lufs_(-14.0f),
    max_gain_db_(6.0f),
    window_accumulator_(0.0),
    smoothed_gain_db_(0.0),
    attack_coeff_(0.0),
    release_coeff_(0.0) {
    memset(window_power_, 0, sizeof(window_power_));
    ConfigureFilters();
    UpdateSmoothingCoeffs();
    window_size_ = static_cast<uint32_t>(sampling_rate_ * 0.4);
    step_size_ = window_size_ / 4;
}

void LUFSTargeting::Process(float *samples, const uint32_t size) {
    if (!enable_) return;
    if (size == 0) return;

    const double gate_threshold = pow(10.0, (kAbsoluteGateLufs + 0.691) / 10.0);

    for (uint32_t i = 0; i < size; i++) {
        const double left = samples[i * 2];
        const double right = samples[i * 2 + 1];

        double kLeft = k_weight_stage1_l_.ProcessSample(left);
        kLeft = k_weight_stage2_l_.ProcessSample(kLeft);

        double kRight = k_weight_stage1_r_.ProcessSample(right);
        kRight = k_weight_stage2_r_.ProcessSample(kRight);

        window_accumulator_ += kLeft * kLeft + kRight * kRight;
        window_sample_count_++;
        sample_counter_++;

        if (sample_counter_ >= step_size_) {
            sample_counter_ = 0;

            if (window_sample_count_ >= window_size_) {
                const double mean_square =
                    window_accumulator_ / static_cast<double>(window_sample_count_);

                if (mean_square > gate_threshold) {
                    window_power_[window_write_idx_] = mean_square;
                    window_write_idx_ = (window_write_idx_ + 1) % kMaxWindows;
                    if (window_count_ < kMaxWindows) {
                        window_count_++;
                    }
                }

                const uint32_t shift_samples = window_size_ - step_size_;
                const double ratio = static_cast<double>(shift_samples)
                                     / static_cast<double>(window_sample_count_);
                window_accumulator_ *= ratio;
                window_sample_count_ = shift_samples;
            }
        }

        double measured_lufs = -70.0;
        if (window_count_ > 0) {
            double sum = 0.0;
            for (uint32_t w = 0; w < window_count_; w++) {
                sum += window_power_[w];
            }
            const double gated_mean = sum / static_cast<double>(window_count_);
            if (gated_mean > 1e-20) {
                measured_lufs = -0.691 + 10.0 * log10(gated_mean);
            }
        }

        double desired_gain_db = target_lufs_ - measured_lufs;

        if (desired_gain_db > max_gain_db_) {
            desired_gain_db = max_gain_db_;
        } else if (desired_gain_db < -max_gain_db_) {
            desired_gain_db = -max_gain_db_;
        }

        double coeff;
        if (desired_gain_db > smoothed_gain_db_) {
            coeff = attack_coeff_;
        } else {
            coeff = release_coeff_;
        }
        smoothed_gain_db_ += coeff * (desired_gain_db - smoothed_gain_db_);

        const double gain_linear = pow(10.0, smoothed_gain_db_ / 20.0);

        samples[i * 2] *= static_cast<float>(gain_linear);
        samples[i * 2 + 1] *= static_cast<float>(gain_linear);
    }
}

void LUFSTargeting::Reset() {
    k_weight_stage1_l_.Reset();
    k_weight_stage1_r_.Reset();
    k_weight_stage2_l_.Reset();
    k_weight_stage2_r_.Reset();
    ConfigureFilters();
    UpdateSmoothingCoeffs();
    smoothed_gain_db_ = 0.0;
    sample_counter_ = 0;
    window_accumulator_ = 0.0;
    window_sample_count_ = 0;
    window_write_idx_ = 0;
    window_count_ = 0;
    memset(window_power_, 0, sizeof(window_power_));
    window_size_ = static_cast<uint32_t>(sampling_rate_ * 0.4);
    step_size_ = window_size_ / 4;
}

void LUFSTargeting::SetEnable(const bool enable) {
    if (enable_ != enable) {
        if (enable) {
            Reset();
        }
        enable_ = enable;
    }
}

void LUFSTargeting::SetTargetLUFS(const float value) {
    target_lufs_ = value;
}

void LUFSTargeting::SetMaxGain(const float value) {
    max_gain_db_ = value;
}

void LUFSTargeting::SetSpeed(const int value) {
    if (value < 0) speed_ = 0;
    if (value > 2) speed_ = 2;
    UpdateSmoothingCoeffs();
}

void LUFSTargeting::SetSamplingRate(const uint32_t sampling_rate) {
    if (sampling_rate_ != sampling_rate) {
        sampling_rate_ = sampling_rate;
        Reset();
    }
}

void LUFSTargeting::ConfigureFilters() {
    // ITU-R BS.1770 K-weighting: a high shelf (stage 1) followed by a high-pass (stage 2),
    // designed for the current sampling rate (reproduces the published 48 kHz coefficients).
    const double fs = sampling_rate_ > 0 ? static_cast<double>(sampling_rate_) : 48000.0;
    constexpr double kPi = 3.14159265358979323846;

    // Stage 1
    const double f1 = 1681.974450955533;
    const double g1 = 3.999843853973347;
    const double q1 = 0.7071752369554196;
    double k = std::tan(kPi * f1 / fs);
    const double vh = std::pow(10.0, g1 / 20.0);
    const double vb = std::pow(vh, 0.4996667741545416);
    const double a0 = 1.0 + k / q1 + k * k;
    const double s1_b0 = (vh + vb * k / q1 + k * k) / a0;
    const double s1_b1 = 2.0 * (k * k - vh) / a0;
    const double s1_b2 = (vh - vb * k / q1 + k * k) / a0;
    const double s1_a1 = 2.0 * (k * k - 1.0) / a0;
    const double s1_a2 = (1.0 - k / q1 + k * k) / a0;

    // Stage 2
    const double f2 = 38.13547087602444;
    const double q2 = 0.5003270373238773;
    k = std::tan(kPi * f2 / fs);
    const double a0b = 1.0 + k / q2 + k * k;
    const double s2_a1 = 2.0 * (k * k - 1.0) / a0b;
    const double s2_a2 = (1.0 - k / q2 + k * k) / a0b;

    k_weight_stage1_l_.SetCoeffs(1.0, s1_a1, s1_a2, s1_b0, s1_b1, s1_b2);
    k_weight_stage1_r_.SetCoeffs(1.0, s1_a1, s1_a2, s1_b0, s1_b1, s1_b2);
    k_weight_stage2_l_.SetCoeffs(1.0, s2_a1, s2_a2, 1.0, -2.0, 1.0);
    k_weight_stage2_r_.SetCoeffs(1.0, s2_a1, s2_a2, 1.0, -2.0, 1.0);
}

void LUFSTargeting::UpdateSmoothingCoeffs() {
    double attack_ms, release_ms;

    switch (speed_) {
        case 0:
            attack_ms = 200.0;
            release_ms = 1000.0;
            break;
        case 2:
            attack_ms = 50.0;
            release_ms = 200.0;
            break;
        default:
            attack_ms = 100.0;
            release_ms = 500.0;
            break;
    }

    const double attack_samples =
        static_cast<double>(sampling_rate_) * attack_ms / 1000.0;
    const double release_samples =
        static_cast<double>(sampling_rate_) * release_ms / 1000.0;

    attack_coeff_ = 1.0 - exp(-1.0 / attack_samples);
    release_coeff_ = 1.0 - exp(-1.0 / release_samples);
}
