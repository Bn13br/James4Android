// Host smoke test for the rootless core (no Android needed).
#include "ViperLocalCore.h"
#include "JamesLocalCore.h"
#include "ViPERDSP/include/ViPERParams.h"
#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>

using namespace viper::params;

static std::vector<uint8_t> Payload(uint32_t type, const void *v, uint32_t n, uint32_t count) {
    std::vector<uint8_t> p(12 + n);
    int32_t idx = -1;
    std::memcpy(p.data(), &type, 4);
    std::memcpy(p.data() + 4, &idx, 4);
    std::memcpy(p.data() + 8, &count, 4);
    std::memcpy(p.data() + 12, v, n);
    return p;
}
static bool SetBool(ViperLocalCore &c, int param, bool b) {
    uint8_t v = b;
    auto p = Payload(1, &v, 1, 1);
    return c.SetParam(param, p.data(), p.size());
}
static bool SetInt(ViperLocalCore &c, int param, int32_t i) {
    auto p = Payload(2, &i, 4, 1);
    return c.SetParam(param, p.data(), p.size());
}
static bool SetFloat(ViperLocalCore &c, int param, float f) {
    auto p = Payload(3, &f, 4, 1);
    return c.SetParam(param, p.data(), p.size());
}

static double Rms(const std::vector<float> &v, size_t from) {
    double s = 0;
    size_t n = 0;
    for (size_t i = from; i < v.size(); i++, n++) s += double(v[i]) * v[i];
    return std::sqrt(s / double(n));
}

static int fails = 0;
#define CHECK(cond, msg) do { if (!(cond)) { std::printf("FAIL: %s\n", msg); fails++; } else std::printf("ok:   %s\n", msg); } while (0)

int main() {
    const uint32_t sr = 48000, frames = 960; // 20 ms blocks
    const int blocks = 100;

    auto run = [&](ViperLocalCore &c, double freq, std::vector<float> &out) {
        std::vector<float> in(frames * 2), o(frames * 2);
        out.clear();
        double ph = 0;
        for (int b = 0; b < blocks; b++) {
            for (uint32_t i = 0; i < frames; i++, ph += 2 * M_PI * freq / sr) {
                in[2 * i] = in[2 * i + 1] = 0.25f * float(std::sin(ph));
            }
            c.ProcessFloat(in.data(), o.data(), frames);
            out.insert(out.end(), o.begin(), o.end());
        }
    };

    std::vector<float> a, b;

    ViperLocalCore bypass;
    bypass.SetSamplingRate(sr);
    run(bypass, 440, a);
    CHECK(bypass.ProcessedFrames() == uint64_t(frames) * blocks, "frame counter advances");
    const double rmsA = Rms(a, a.size() / 2);
    CHECK(std::fabs(rmsA - 0.25 / std::sqrt(2.0)) < 0.01, "bypass keeps signal level (~0.177 RMS)");

    ViperLocalCore vol;
    vol.SetSamplingRate(sr);
    CHECK(SetFloat(vol, kParamMasterLimiterOutputVolume, 0.5f), "set output volume 0.5 accepted");
    run(vol, 440, b);
    const double ratio = Rms(b, b.size() / 2) / rmsA;
    std::printf("      volume ratio = %.3f\n", ratio);
    CHECK(std::fabs(ratio - 0.5) < 0.03, "output volume halves the level");

    ViperLocalCore bass;
    bass.SetSamplingRate(sr);
    CHECK(SetBool(bass, kParamBassEnable, true), "enable ViPER Bass");
    CHECK(SetInt(bass, kParamBassMode, 0), "bass mode");
    CHECK(SetInt(bass, kParamBassFrequency, 80), "bass frequency");
    CHECK(SetFloat(bass, kParamBassGain, 6.0f), "bass gain");
    std::vector<float> c;
    run(bass, 60, c);
    bool finite = true;
    for (float v : c) if (!std::isfinite(v)) { finite = false; break; }
    CHECK(finite, "bass output is finite");
    std::vector<float> ref;
    ViperLocalCore bypass2;
    bypass2.SetSamplingRate(sr);
    run(bypass2, 60, ref);
    std::printf("      60 Hz RMS bass=%.4f bypass=%.4f\n", Rms(c, c.size() / 2), Rms(ref, ref.size() / 2));
    CHECK(Rms(c, c.size() / 2) > Rms(ref, ref.size() / 2) * 1.05, "bass boost raises a 60 Hz tone");

    // Rate change + malformed payloads must not crash
    bass.SetSamplingRate(44100);
    run(bass, 60, c);
    CHECK(bass.SamplingRate() == 44100, "sampling rate change");
    const uint8_t junk[3] = {1, 2, 3};
    CHECK(!bass.SetParam(kParamBassGain, junk, sizeof junk), "malformed payload rejected");
    CHECK(!bass.SetParam(kParamBassGain, nullptr, 0), "empty payload rejected");

    // int16 path
    std::vector<int16_t> i16(frames * 2, 8000), o16(frames * 2);
    ViperLocalCore pcm;
    pcm.SetSamplingRate(sr);
    pcm.ProcessInt16(i16.data(), o16.data(), frames);
    CHECK(std::abs(int(o16[frames]) - 8000) < 200, "int16 path passes level through");

    // Oversized block (chunking)
    std::vector<float> big(20000 * 2, 0.1f), bigo(20000 * 2);
    ViperLocalCore bigc;
    bigc.SetSamplingRate(sr);
    bigc.ProcessFloat(big.data(), bigo.data(), 20000);
    CHECK(bigc.ProcessedFrames() == 20000, "blocks larger than 4096 frames are chunked");


    // ---- JamesDSP engine ----
    {
        JamesLocalCore j;
        CHECK(j.Valid(), "James engine initialises");
        j.SetSampleRate(sr, true);
        std::vector<float> in(frames * 2), o(frames * 2);
        auto sine = [&](double freq, double &ph) {
            for (uint32_t i = 0; i < frames; i++, ph += 2 * M_PI * freq / sr)
                in[2 * i] = in[2 * i + 1] = 0.25f * float(std::sin(ph));
        };
        double ph = 0;
        std::vector<float> flat, boosted;
        for (int b = 0; b < 40; b++) { sine(60, ph); j.ProcessFloat(in.data(), o.data(), frames); flat.insert(flat.end(), o.begin(), o.end()); }
        CHECK(Rms(flat, flat.size() / 2) > 0.1, "James passthrough keeps signal");

        CHECK(j.SetBassBoost(true, 12.0f), "James bass boost enable");
        for (int b = 0; b < 60; b++) { sine(60, ph); j.ProcessFloat(in.data(), o.data(), frames); if (b >= 30) boosted.insert(boosted.end(), o.begin(), o.end()); }
        CHECK(Rms(boosted, 0) > Rms(flat, flat.size() / 2) * 1.2, "James bass boost raises 60 Hz");
        j.SetBassBoost(false, 0);

        j.SetPostGain(-6.0);
        std::vector<float> quiet;
        for (int b = 0; b < 40; b++) { sine(1000, ph); j.ProcessFloat(in.data(), o.data(), frames); if (b >= 20) quiet.insert(quiet.end(), o.begin(), o.end()); }
        CHECK(Rms(quiet, 0) < 0.25 * 0.7071 * 0.62, "James post gain -6 dB attenuates");
        j.SetPostGain(0.0);

        // The other effects must at least accept their parameters and keep output finite.
        double eq[30] = {25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000, 16000,
                         3, 3, 2, 1, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 3};
        CHECK(j.SetMultiEq(true, 0, 0, eq), "James multimodal EQ");
        double comp[14] = {95, 200, 400, 800, 1600, 3400, 7500, 0, 0, 0, 0, 0, 0, 0};
        CHECK(j.SetCompander(true, 0.2f, 4, 1, comp), "James compander");
        CHECK(j.SetReverb(true, 3), "James reverb");
        CHECK(j.SetCrossfeed(true, 0, 0, 0), "James crossfeed");
        CHECK(j.SetStereoEnhancement(true, 50.0f), "James stereo enhancement");
        CHECK(j.SetVacuumTube(true, 50.0f), "James vacuum tube");
        float ir[64] = {1.0f};
        CHECK(j.SetConvolver(true, ir, 1, 64), "James convolver loads a unit impulse");
        bool finite = true;
        for (int b = 0; b < 40; b++) {
            sine(440, ph);
            j.ProcessFloat(in.data(), o.data(), frames);
            for (float v : o) if (!std::isfinite(v) || std::fabs(v) > 8.0f) finite = false;
        }
        CHECK(finite, "James full effect stack stays finite");

        int ret = j.SetLiveprog(true, "desc:test\n@init\nx=0;\n@sample\nspl0=spl0*0.5;\nspl1=spl1*0.5;\n");
        CHECK(ret > 0, "James liveprog compiles a valid script");
        std::vector<float> lp;
        JamesLocalCore j2; // fresh engine to measure the script in isolation
        j2.SetSampleRate(sr, true);
        j2.SetLiveprog(true, "desc:half\n@init\nx=0;\n@sample\nspl0=spl0*0.5;\nspl1=spl1*0.5;\n");
        ph = 0;
        for (int b = 0; b < 40; b++) { sine(1000, ph); j2.ProcessFloat(in.data(), o.data(), frames); if (b >= 20) lp.insert(lp.end(), o.begin(), o.end()); }
        CHECK(Rms(lp, 0) < 0.25 * 0.7071 * 0.6, "James liveprog script is applied");
        CHECK(j2.SetLiveprog(true, "this is not valid eel @@@ ((") <= 0 || !j2.LastError().empty(), "James liveprog rejects a broken script");
    }

    // ---- Both engines chained ----
    {
        ViperLocalCore v; JamesLocalCore j;
        v.SetSamplingRate(sr); j.SetSampleRate(sr, true);
        SetBool(v, kParamBassEnable, true);
        SetInt(v, kParamBassGain, 600);
        j.SetBassBoost(true, 9.0f);
        std::vector<float> in(frames * 2), a(frames * 2), b2(frames * 2), outv;
        double ph = 0;
        bool finite = true;
        for (int b = 0; b < 100; b++) {
            for (uint32_t i = 0; i < frames; i++, ph += 2 * M_PI * 60.0 / sr) in[2 * i] = in[2 * i + 1] = 0.2f * float(std::sin(ph));
            j.ProcessFloat(in.data(), a.data(), frames);     // James first
            v.ProcessFloat(a.data(), b2.data(), frames);     // then ViPER
            for (float x : b2) if (!std::isfinite(x)) finite = false;
            if (b >= 50) outv.insert(outv.end(), b2.begin(), b2.end());
        }
        CHECK(finite, "James -> ViPER chain finite");
        finite = true;
        for (int b = 0; b < 40; b++) {
            v.ProcessFloat(in.data(), a.data(), frames);     // ViPER first
            j.ProcessFloat(a.data(), b2.data(), frames);     // then James
            for (float x : b2) if (!std::isfinite(x)) finite = false;
        }
        CHECK(finite, "ViPER -> James chain finite");
        CHECK(Rms(outv, 0) > 0.0, "chain produces output");
    }

    std::printf(fails ? "\n%d FAILED\n" : "\nALL PASSED\n", fails);
    return fails ? 1 : 0;
}
