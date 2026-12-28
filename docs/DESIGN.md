# Amla design and audio chain

## Look and feel

Amla uses its own Material 3 design system (`ui/theme/`):

- **Deep navy base** `#0B1220`, fresh green accent `#22C55E`, light cream mode.
- Rounded cards (16–36 dp), confident bold typography, compact labels.
- Top bar with Home, **EQ folder**, About and Settings icons.
- Home screen: Amla ON/OFF status chip + button, device category chips
  (All / In-ear / Over-ear / Earbuds), searchable profile list. The selected
  profile is highlighted in the accent colour on Home and in the folder.
- EQ folder: exactly three sections — `Amla EQ`, `Brand tag`, `Speaker & earbud EQ`.
  The 300/128-profile lists live on Home, not in the folder.
- Every control group has an (i) info icon; all visible text is in `strings.xml`.

## Audio chain

1. **Sources**: Global mode effects on session 0 for other apps; Amla Player
   plays local MediaStore music through Media3.
2. **Curve building**: `EqChainMath` is the single place where manual bands,
   gear curves, tone controls, Auto-EQ offsets and brand/speaker/PA-CEQ curves
   are summed. It clamps each band to the device range and +/-15 dB, clamps
   preamp and applies the Settings > Safety cap (default 18 dB, range 6–24).
3. **Delivery**:
   - Global mode: `AudioEngine` -> Android `Equalizer`/`DynamicsProcessing`.
   - Player mode: `AmlaEngineBridge` -> `AmlaEngineProcessor` -> JNI ->
     `AmlaEngine` (C++ biquads, per-band Q, limiter always on, 80 ms smoothing).
4. **Debounce and caching**: UI commits update immediately; effects are applied
   after 250 ms, identical parameter sets are skipped, and native parameter
   rewrites are cached to avoid millisecond dropouts.
5. **Safety**: every effect call is wrapped; a failed effect is released and
   recreated once. Limiter stays active whenever the native engine processes.

## Background modes

Stored as the existing `BackgroundMode` enum:

- `MANUAL` — "Only while the app is open": foreground service and effects live
  only while Amla is visible; `ON_STOP`, screen-off and swipe-away stop them.
- `SMART` — "While music plays": start from `AudioPlaybackCallback` and, when
  notification access is granted, the media session callback; stop after the
  chosen silence timeout (1/2/5/10 min). New installs default here.
- `ALWAYS` — today's behaviour; existing users keep it.

Android 12+ can block background foreground-service starts. Amla catches that,
shows "Amla is paused — tap to turn on", and starts on the user's tap.

On stop: effects, callbacks, handlers, screen receiver and timers are released;
the notification is removed. On start: effects are recreated, the saved profile
is restored and Soft Start is applied if enabled.

## Native music DSP (2.1.0 / 2.2.0)

`AmlaDsp` is a dedicated C++17 float-PCM engine owned by `AmlaEngine` and reached
through JNI only from `AmlaEngineProcessor` (Amla Player). It is not a second
audio service. Signal order:

1. Native 3–31 band peaking/graphic EQ (`AmlaDsp::setGraphicEq`, per-channel
   biquad state, click-free per-block gain ramps) — `AmlaEngine::setEq` forwards
   here so the curve is never applied twice.
2. Linkwitz-Riley 4th-order 3-band crossover (180 Hz / 2.5 kHz).
3. Dynamic bass/punch, vocal presence & mud reduction, treble detail, 3-band RMS
   compression, mid/side stereo width, peak limiter.
4. Optional partitioned FFT convolution (`AmlaConvolver`, overlap-add, 256-sample
   partitions, 512-point FFT, stereo WAV IR) + soft ceiling.

Filter state is strictly per channel to avoid stereo cross-talk; mode changes
ramp per block. Raw PCM for third-party apps is not available on non-root
Android 12/13, so Global mode remains on standard Android `AudioEffect` APIs.
Upstream reference projects (Tryptify, JamesDSP, Oboe) were studied for
architecture and licensing; no GPL code was copied. Google Oboe (Apache-2.0)
powers the opt-in system-capture path (`amla_system_dsp.cpp`, `amla_ring.h`,
`AmlaCaptureService`, `CaptureEngine`, `AmlaSystemDsp`), using
`AudioPlaybackCaptureConfiguration` + lock-free `PcmRing` + Oboe low-latency
callback with underrun silence and overrun drop-oldest recovery.

## Upgrade 2.0.0 screens

- `VisualizerScreen` — 4 live modes (Waveform, Bars, Circular, Particles) fed by
  `SpectrumAnalyzer.state.waveform` and 48 log-spaced `bins` (`SpectrumMath.normalizedBins`).
- `EffectsScreen` — BassBoost, Virtualizer, LoudnessEnhancer, Reverb, Limiter,
  gated by `AudioEngine.*Supported` flags with explicit unsupported messages.
- `PresetsScreen` — signature presets including Deep Bass, EDM, Gaming, Movie,
  plus `CustomPresetStore` CRUD.
- `DeviceProfilesScreen` — `DeviceProfileStore` keyed by device ID with create,
  rename, duplicate, delete, apply; categories via `AudioCategorySetting` and
  `AudioDevices.deviceKind` (Bluetooth earbuds vs Bluetooth speakers).
- `HearingTestScreen` + `HearingTonePlayer` — stereo-panned sine tones at a fixed
  0.18 amplitude, never changing system volume; `HearingTestStore` history.
- `BackupScreen` + `BackupRepository` — Base64 line-encoded local export/import,
  merge-only restore, no network permission.

## Diagnostics

- Settings > Live logs: last 120 events, copy/clear.
- Settings > Background: mode, uptime, reason, last 20 start/stop events,
  Open battery settings.
- Settings > USB chip info: VID/PID and Android audio output devices.
- About > Last crash report: stack trace, device, screen, last events.

No song titles, artist names, app names or personal data are written to logs.
