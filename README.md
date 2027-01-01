# James4Android

🇬🇧 English · [🇧🇷 Português (Brasil)](README.pt-BR.md)

System-wide audio equalization for Android **without root**, combining two engines in a single app:

- **JamesDSP**: the engine from [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) (libjamesdsp), with the same list of effects.
- **ViPER4Android FX**: the Material 3 interface of the [likelikeslike/ViPER4Android](https://github.com/likelikeslike/ViPER4Android) project and the ViPERFX engine ([ViPERFX_RE](https://github.com/likelikeslike/ViPERFX_RE)).

Each engine has **its own screen**, its own power button and its own presets, and works on its own. With both turned on, the
audio goes through both in a chain (the order is chosen in the app).

> Project status: the native code (ViPER, JamesDSP and the chain) is tested on a PC; the Android app builds on GitHub Actions.
> Behavior on a real phone still depends on real-world testing.

## How it works

```
apps ──(playback capture, MediaProjection)──> AudioRecord
     ──> [JamesDSP and/or ViPERDSP, in the chosen order] ──> AudioTrack
```

Each app's original sound is muted with a `DynamicsProcessing` effect (-200 dB gain) on its session; the capture
has already picked up the sound before that. James4Android's output cannot be captured again, so there is no feedback loop.
It is the same principle as RootlessJamesDSP.

## First use

1. Install the APK and open the app.
2. **Permissions with Shizuku (recommended):** open Shizuku and start the service. In James4Android, tap ⓘ (Status) →
   *Allow this app in Shizuku*. The app grants itself DUMP (to read the audio sessions), microphone and notifications, and
   also enables capture without asking you to choose a screen. Without Shizuku, use a computer:
   `adb shell pm grant com.bn13br.james4android android.permission.DUMP`.
   Without DUMP/Shizuku the capture works, but you hear the original sound together with the processed one.
3. Choose the engine at the top (**ViPER | JamesDSP**) and tap the power button. Android asks for a recording confirmation:
   the app requests the default display, so there is **no** "share an app / entire screen" choice; just confirm. The microphone is
   required by Android to capture playback, and no microphone audio is used.

## Screens

- **ViPER**: same as the original ViPER4Android (volume, compressors, bass, clarity, DDC, IIR equalizer, dynamic EQ,
  convolver, surround, reverb and more), with presets and per-device profiles.
- **JamesDSP**: effect cards that open a detail screen with each effect's on/off switch, as in RootlessJamesDSP:
  output control (gain and limiter), bass boost, 15-band equalizer, multiband compander, reverb,
  stereo widening, crossfeed, tube, convolver, DDC, Graphic EQ (AutoEQ) and live programming (EEL2 scripts, with a console).
  Named presets (save, load, delete) and export/import of all settings as JSON.
- **Online AutoEQ**: in the JamesDSP Graphic EQ, the search button looks up headphones in the AutoEQ database (the public AutoEQ repository on GitHub; a self-hosted AutoEqApi server is also accepted), downloads the curve and saves it to the `GraphicEQ` folder, already selected.
- **Equalizer presets**: ViPER ships with ready-made presets (Acoustic, Rock, Pop, Jazz, Dance, Electronic, Hip-hop, Metal,
  Latin, Piano, Loudness, Lounge and others); the JamesDSP 15-band EQ has the same list in a menu.
- **Adaptive processing rate**: in automatic mode the app uses the device's native rate (44.1 kHz on basic devices, 96 kHz or more
  on hi-res devices); you can also choose 44.1/48/96/192 kHz (with automatic fallback if Android refuses). The status screen shows
  the internal rate, the system mixer rate and the output device. ViPER effects (including headphone surround, LUFS and DDC) work at any rate; JamesDSP resamples internally to 44.1/48 kHz.
- **Status (ⓘ)**: engines turned on, chain order (JamesDSP→ViPER or ViPER→JamesDSP), capture state, rate and buffer,
  Shizuku, the list of processed apps and of those that block capture, and restart capture.

## Shortcuts (Quick Settings)

There are three tiles you can add to the Quick Settings panel: **James4Android** (turns ViPER and JamesDSP on/off together),
**ViPER** and **JamesDSP** (one engine each). If audio capture is not active, Android asks for the permission through a notification.

## Languages

Portuguese (Brazil) and English, following the system language. Any other language uses English.

## Shared folders

User files live in `Android/data/com.bn13br.james4android/files/` and **apply to both engines**:

| Folder      | Contents                                   | Used by                                |
|-------------|--------------------------------------------|----------------------------------------|
| `DDC`       | `.vdc` files (headphone correction)        | ViPER DDC and JamesDSP DDC             |
| `Kernel`    | impulse responses `.wav` / `.irs`          | ViPER and JamesDSP convolver           |
| `GraphicEQ` | AutoEQ `GraphicEQ:` texts                  | JamesDSP Graphic EQ                    |
| `Liveprog`  | `.eel` scripts                             | JamesDSP live programming              |

Importing a file in either engine (it keeps its original name) makes it available in the other; you can also copy
files into these folders with a file manager, and they show up in the list on their own. Deleting a file deletes it for both.
The JamesDSP convolver only reads WAV (PCM 8/16/24/32-bit or float).

## Limitations (from Android, not from the app)

- Apps that forbid capture (Spotify, Chrome etc.) cannot be processed.
- Latency close to the buffer size (default 2048 frames ≈ 43 ms; adjustable in Status). With both engines on, CPU usage adds up.
- Media projection must be authorized again if the system or you end it.
- Two rootless audio apps running at the same time (for example the official RootlessJamesDSP together with this one) do not
  chain: each one captures the original sound and plays its own copy. That is why both engines are in the same app.
- Other apps that use `DynamicsProcessing` (such as Wavelet) conflict with muting the originals.

## Building

Main project requirements: AGP 9.4 / Gradle 9.7 / Kotlin 2.4 / JDK 21 / compileSdk 37 / NDK 28.2 / CMake 3.22 (arm64-v8a only).

- **GitHub Actions**: the `Build James4Android APK` workflow produces the debug APK as an artifact.
- **On a PC**: `./gradlew assembleDebug`.
- **On the phone (Code on the Go / AndroidIDE)**: use a version with older tooling if the environment cannot handle these
  (AGP 8.9 / Gradle 8.11 / Kotlin 2.2 / JDK 17 / compileSdk 36).

Engine tests on a PC (ViPER, JamesDSP and the chain), without Android:

```
cmake -S app/src/main/cpp -B /tmp/vt -DVIPER_HOST_TEST=ON && cmake --build /tmp/vt && /tmp/vt/viper_host_test
```

## Credits and license

- ViPER4Android FX, interface and project organization: [likelikeslike/ViPER4Android](https://github.com/likelikeslike/ViPER4Android) and [ViPERFX_RE](https://github.com/likelikeslike/ViPERFX_RE).
- libjamesdsp and the rootless method: [timschneeb/RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP).
- Shizuku integration: [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku).

The project mixes GPL-3 code and is therefore also distributed under the **GPL-3** (see `LICENSE`).

## Notifications

The app only shows the "Tap to start" notification when you use a tile and Android needs the screen-capture permission.
When the phone boots or you open the app, it does not notify on its own; the "Start on boot" option is off by
default.
