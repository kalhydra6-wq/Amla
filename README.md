# Amla

![Amla logo](assets/amla-logo.png)

**Amla — apne audio ka apne hisaab se EQ, poori tarah offline.**

Amla is an Android equalizer and local music player. It detects the active audio
output (Bluetooth / USB DAC / wired / speaker), lets you shape the sound with
offline AutoEQ measurements, generic brand curves, speaker/earbud curves and PA-CEQ
presets, and keeps Global mode for other apps. **No internet permission, no
analytics, no account, no cloud backup.**

- Application ID: `com.amala`
- Kotlin + Jetpack Compose (Material 3), C++17 / JNI DSP
- Minimum Android: 8.0 (API 26)
- Current release: **2.3.0**

## What is new in 2.3.0 — opt-in system-capture DSP (Oboe)

- **Google Oboe (Apache-2.0)** integrated through Prefab + shared STL
  (`com.google.oboe:oboe:1.11.2`, attribution in `NOTICE` and
  `app/src/main/assets/licenses/OBOE-LICENSE.txt`).
- **Opt-in system-capture DSP** for other apps' music: consent-based
  `MediaProjection` → `AudioPlaybackCaptureConfiguration` (48 kHz stereo PCM) →
  lock-free `PcmRing` → the same native `AmlaEngine`/`AmlaDsp` → Oboe low-latency
  output. Found in **Effects → System-capture DSP (opt-in)** with a permission
  button, Stop button and underrun/overrun diagnostics.
- **Honest limitations shown in-app**: requires a user consent prompt, adds
  capture/output latency, apps that block internal audio capture (Spotify,
  Chrome) remain unprocessed, and Amla Player is automatically excluded from
  capture since it already runs native DSP directly.
- Lock-free ring wrap-around continuity is unit-tested with 12,000 PCM frames
  across >11 wraps: max sample error 0.000000, 0 overruns.
- Privacy unchanged: no `INTERNET` permission; capture stays in memory only.

## What is new in 2.2.0 — professional DSP additions

- **Native 3–31 band graphic/parametric EQ inside `AmlaDsp`** (RBJ peaking biquads,
  per-channel state, block-scheduled click-free gain ramps), ordered before the
  multiband crossover and compressors. No double EQ: `AmlaEngine` forwards its
  EQ parameters to `AmlaDsp` and only uses its own fallback chain when the music
  DSP is bypassed.
- **Clean-room partitioned FFT convolution (overlap-add)** in
  `app/src/main/cpp/amla_convolver.{h,cpp}` for stereo WAV headphone-correction
  impulse responses. Load from **Effects → Headphone correction / convolution**;
  saved locally in app-private files, sample-rate checked, ≤ 5.3 ms buffering.
- **Extended PCM measurement suite** (`dsp_test.cpp`, CI): native EQ ±6 dB
  accuracy, identity/gain IR convolution, THD (0.004% at 1 kHz −12 dBFS),
  stereo correlation, frequency response, clipping, impulse latency and CPU.

### Measured results (48 kHz stereo, identical input vs processed)

| Check | Measured |
| --- | --- |
| Native EQ +6 dB / −6 dB at 1 kHz | +5.47 dB / −6.60 dB (flat −0.58 dB) |
| 31-band graphic EQ flat | −0.58 dB, stable |
| Identity convolution IR | −0.01 dB, peak 0.1999 |
| 0.5× convolution IR | −6.03 dB (expected −6.02 dB) |
| THD (2–6th harmonics, Powerful, 1 kHz @ −12 dBFS) | 0.004 % |
| Stereo correlation (440 Hz L / 660 Hz R) | −0.290 |
| Hot 1.2486 peak → limiter | 0.8600, 0 clipped, 2.11 dB GR |
| Impulse latency (no IR) | 1 sample (0.02 ms) |
| CPU (48 kHz stereo, no IR) | 0.13 µs/frame (0.6% of one CI core) |

### Upstream research & license compliance

Studied `tryptz/Tryptify` + `tryptz/tryptify-audio-core` (GPL-3.0-or-later),
`james34602/JamesDSPManager` / `timschneeb/RootlessJamesDSP` (GPL-3.0-or-later)
and `google/oboe` (Apache-2.0). **No GPL source code was copied**; the DSP is
clean-room C++17 using published filter/FFT algorithms, so Amla keeps its own
licensing freedom. Oboe (Apache-2.0) powers the opt-in system-capture output
(`NOTICE`, `app/src/main/assets/licenses/OBOE-LICENSE.txt`).
Existing GPL-3.0 PA-CEQ attribution remains in `app/src/main/assets/licenses/`.

### Honest Android compatibility

- **Amla Player (local MediaStore songs)**: real native stereo PCM DSP via
  Media3 `AmlaEngineProcessor` → JNI → `AmlaDsp` + `AmlaConvolver`.
- **Other apps (opt-in System-capture DSP)**: consent-based MediaProjection →
  native DSP → Oboe output; works for apps that allow internal audio capture,
  with added latency and DRM/capture restrictions (Spotify/Chrome blocked).
- **Other apps (Global mode, no consent)**: standardized `AudioEffect` APIs only
  (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer, Reverb, DynamicsProcessing).

## What is new in 2.1.0 — native music DSP engine

- Dedicated C++17 `AmlaDsp` pipeline (`app/src/main/cpp/amla_dsp.{h,cpp}`) wired into
  the existing `AmlaEngine` → JNI → Media3 `AmlaEngineProcessor` PCM path.
- Linkwitz-Riley 4th-order 3-band crossover (180 Hz / 2.5 kHz), dynamic bass lift
  + kick punch + controlled harmonics, dynamic vocal presence & mud reduction,
  mid/side stereo width with mono-safe bass, treble detail & de-essing,
  independent 3-band RMS compression, and an always-on peak limiter.
- Three real processing modes: **Natural**, **Powerful**, **Studio**, plus a
  0–100% enhancement strength slider in Effects. Settings persist locally.
- **Honest Android compatibility**: full stereo PCM DSP runs on **Amla Player**
  (local MediaStore music). Other apps' audio cannot be accessed as raw PCM by a
  non-root third-party app; Global mode continues to use Android's standard
  `AudioEffect` APIs (Equalizer, BassBoost, Virtualizer, LoudnessEnhancer,
  Reverb, DynamicsProcessing) — no universal PCM claim is made.
- Native PCM measurement harness (`dsp_test.cpp`) runs in CI on every build:
  frequency response, bass/vocal gain, stereo separation & width, peak/clipping,
  impulse latency, 44.1/48/96 kHz & mono safety, bypass identity, CPU usage.

### Measured results (48 kHz stereo, identical original vs processed samples)

| Mode | 80 Hz bass | 300 Hz mud | 3 kHz vocal | 8 kHz treble |
| --- | ---: | ---: | ---: | ---: |
| Natural | +2.12 dB | −1.36 dB | +0.70 dB | +1.09 dB |
| Powerful | +4.76 dB | −2.26 dB | +0.82 dB | +1.45 dB |
| Studio | +0.40 dB | −2.06 dB | +0.88 dB | +1.61 dB |

Stereo side widening +1.38 dB (Powerful), left/right separation >5.5:1,
hot 1.2486 peak → 0.8600 with 0 clipped samples and 2.11 dB limiter gain reduction,
impulse latency 1 sample (0.02 ms, no buffering), ~0.13 µs/frame on CI host.

## What is new in 2.0.0

- **Live audio visualizer** — Waveform, Bars, Circular spectrum and Particles drawn from Android's real `Visualizer` FFT/waveform capture (MediaProjection PCM fallback), with battery-friendly capture rate and mode switcher.
- **Bass booster & sound effects UI** — dedicated Bass boost, Virtualizer/surround, LoudnessEnhancer, Reverb (9 rooms + intensity) and Safety limiter controls, with clear "unsupported on this device" messages.
- **Custom EQ presets** — Deep Bass, Rock, Pop, Classical, Jazz, Vocal, EDM, Gaming, Movie plus permanent create / update / rename / delete / apply user presets.
- **Device-wise EQ profiles** — independent saved EQ per Bluetooth earbuds, wired headphones, USB DAC, Bluetooth speaker, phone speaker and other outputs; auto-apply on connect, restore on disconnect, create / rename / duplicate / delete, active device + profile shown on Home and notification.
- **Device-category settings** — separate auto-apply and default starting preset for headphones, earbuds, Bluetooth speakers, phone speaker and USB audio.
- **Notification quick controls** — expanded reference-style card now also has real Prev preset, Bass −, Bass +, Next preset controls alongside ON/OFF, brand, mode, device status and Settings.
- **Home widget & Quick Settings tile** — current custom/device preset label, EQ ON/OFF, Next preset, open app; refreshed on every settings change.
- **Informal hearing screening** — guided left/right tones at 250 Hz, 500 Hz, 1 kHz, 2 kHz, 4 kHz, 8 kHz at a fixed comfortable amplitude (never raises volume), result chart, local history, repeat, stop button, safety and non-medical disclaimers.
- **Local backup & restore** — export settings, custom presets, device profiles and hearing history to phone storage or share as text; merge-only import that never deletes existing data.
- **Privacy unchanged** — no internet permission, no cloud backup, `verifyNoNetworkPermissions` and `verifyNotificationRemoteViews` run in CI.

## What was new in 1.1.0

- **New Amla EQ UI** — an offline AutoEQ library with 8,850 measurement-based
  profiles (5,800 in-ear, 2,922 over-ear, 128 earbud). Search, pick, apply, edit.
- **EQ folder near Settings** — `Amla EQ`, `Brand tag`, `Speaker & earbud EQ` in
  one place. The 300/128 profile lists and category chips stay on Home.
- **Brand tag EQ** — JBL, Pioneer, Sony and 18 more generic starting curves.
- **Speaker & earbud EQ** — phone speaker, small/large Bluetooth speaker,
  open-ear earbuds, IEM, neutral. All curves are editable (10 bands + preamp).
- **PA-CEQ 3.0 and 3 Parametric** — offline curves from PA-CEQ
  (GPL-3.0, attribution in `app/src/main/assets/licenses/`).
- **Amla Player** — Media3 local music player (Songs/Albums/Artists, search,
  queue, shuffle/repeat, album art, mini-player) with a native C++ engine
  (limiter always on, smoothed EQ) wired to the same profile math.
- **All curves combine** — brand + speaker/earbud + AutoEQ/PA-CEQ are summed,
  clamped to the device range and +/-15 dB, then capped by Settings > Safety.
- **Background modes** — Only while the app is open / While music plays /
  Always on, with status chip, ON/OFF button, pause notification and diagnostics.
- **In-app Live logs** — Settings > Live logs, copy/paste bug reports without a PC.
- **USB chip info** — Settings > USB chip info shows VID/PID and audio outputs.

See [docs/DESIGN.md](docs/DESIGN.md) for the UI/design system and audio chain.

## Features carried forward

- Automatic output-device detection via `AudioManager.getDevices()` and
  `AudioDeviceCallback`; one saved EQ profile per device.
- Global effects (session 0) plus per-app effect-control session fallback.
- 5-band simple mode and 10/31-band advanced mode via Android
  `DynamicsProcessing`; presets, moods, gear-type curves, bass boost,
  virtualizer, loudness, reverb and limiter.
- Soft Start volume ramp, themes, widgets, Quick Settings tile,
  Meri Awaaz sound-event learning, diagnostics and self-test tone.
- Signed release APKs from CI; manual-only GitHub Release workflow.

## Privacy promise (verifiable in CI)

- Manifest explicitly removes `INTERNET`, `ACCESS_NETWORK_STATE`,
  `ACCESS_WIFI_STATE` and `CHANGE_WIFI_STATE` with `tools:node="remove"`.
- `usesCleartextTraffic="false"` plus a network security config that denies
  cleartext. `allowBackup="false"`.
- The Gradle task `verifyNoNetworkPermissions` fails the build if either merged
  manifest (debug or release) contains a network permission. CI runs it on every
  build and prints the full permission list.
- No WebView, OkHttp, Retrofit, Ktor, Firebase, Crashlytics, ads, URL image
  loaders, update checkers, cloud assistants, API keys or URL fetches.
- Links such as GitHub open in the browser through `ACTION_VIEW` — Amla needs
  no permission for them.
- No accounts, contacts, location or advertising ID access. Release builds have
  no verbose logs and never log song titles, artists, app names or personal data.

Expected final permission list: `BLUETOOTH` (maxSdk 30), `MODIFY_AUDIO_SETTINGS`,
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`,
`FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`, `RECORD_AUDIO`,
`READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (maxSdk 32), and the auto-generated
`com.amala.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.

## Architecture

| Layer | Responsibility |
| --- | --- |
| `app/src/main/java/com/amala/app/model/` | Profiles, presets, EQ math (`EqChainMath`, `BrandEq`, `SpeakerEq`, `PaCeq`, `BackgroundPolicy`) |
| `audio/` | `AudioEngine`, `AudioController`, background service, player engine bridge, analyser |
| `data/` | Offline AutoEQ assets, preferences, profiles, KeyValueStore |
| `player/` | Media3 service, C++ engine JNI bridge, audio processor |
| `ui/` | Compose home, EQ folder, Player, Settings, About, diagnostics |
| `app/src/main/cpp/` | `AmlaEngine`: biquad EQ, always-on limiter, smoothed changes |
| `app/src/main/assets/autoeq/` | 8,850 offline measurement profiles |

## Build and CI

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
```

`.github/workflows/android.yml` runs on every push/PR: unit tests, debug APK,
signed release APK, permission verification. Download artifacts from Actions.

`.github/workflows/release.yml` is **manual only** (Actions > Manual Release >
Run workflow) and publishes a GitHub Release with the signed APK.

## Signing

Keystore `app/amla-release.jks` is committed; passwords are GitHub Secrets
`AMLA_STORE_PASSWORD`, `AMLA_KEY_PASSWORD`, `AMLA_KEY_ALIAS`. Keep them safe.

## Attribution

- PA-CEQ 3.0/3 Parametric by GanstaKingofSA — GPL-3.0. License copied to
  `app/src/main/assets/licenses/PA-CEQ-LICENSE.txt`.
- AutoEQ profile database bundled from the Equalizer314 APK, stored offline.

## License

MIT — see [LICENSE](LICENSE). Bundled third-party curve data keeps its own license.
