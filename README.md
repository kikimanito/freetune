# FreeTune

A small, offline Android tuner for guitar and bass. It listens through the
phone microphone and shows:

- **Input level** in dBFS, with a coloured level meter.
- **Detected frequency** in Hz.
- **A tuning bar** with the closest chromatic note in the middle. The needle
  moves left when the note is flat and right when it is sharp, with a green
  in-tune zone at the centre.

Guitar and bass modes limit the pitch search to the useful range for each
instrument (guitar: 60–1500 Hz, bass: 25–600 Hz). Everything runs on-device;
no audio is recorded, saved or uploaded.

## Build

Requirements: JDK 17+, Android SDK with platform 36 and build-tools 36. Minimum Android version: 7.0 (API 24).

```bash
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Install on a connected device or emulator:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## How it works

- `TunerEngine` reads 44.1 kHz mono PCM from an `AudioRecord` on a background
  thread. It computes the RMS level, applies a 31-tap low-pass filter, then
  decimates to 22.05 kHz.
- `PitchDetector` runs the YIN algorithm over a 4096-sample (~186 ms) window
  and refines the result with parabolic interpolation. A new result arrives
  roughly every 46 ms.
- `Tuning` converts the frequency to the nearest MIDI note, name and cents
  offset.
- `TunerGaugeView` and `LevelMeterView` draw the custom UI. The rest of the UI
  is plain Android framework views, so there are no runtime dependencies.

## Versioning

FreeTune uses semantic versioning (`MAJOR.MINOR.PATCH`). The single source of
truth is `semanticVersion` in `app/build.gradle`:

- `versionName` is the semantic version, and the same value is shown in a small
  footer credit at the bottom of the screen (`v1.0.0 · Lyra and Mizar`), read at
  runtime from the package info so it always matches the installed build. The
  developer name itself lives in `strings.xml`.
- `versionCode` is derived so it always increases for every release that you
  upload to Google Play:

  ```
  versionCode = MAJOR * 1000000 + MINOR * 1000 + PATCH
  ```

  For example `1.0.0` → `1000000`, and `1.0.0` followed by `1.0.1` → `1000001`.

To release, bump `semanticVersion`, run `./gradlew assembleRelease` (or
`bundleRelease` for the Play AAB), commit and tag (e.g. `v1.0.1`).

## Pitch detector check

A standalone accuracy test is included. It does not need Android or JUnit:

```bash
mkdir -p /tmp/freetune-check
javac -d /tmp/freetune-check \
    app/src/main/java/com/freetune/app/PitchDetector.java \
    app/src/main/java/com/freetune/app/Tuning.java \
    tools/PitchDetectorCheck.java
java -cp /tmp/freetune-check com.freetune.app.PitchDetectorCheck
```

It checks synthetic plucked-string tones from 25 Hz to 1318.51 Hz. All tested
pitches are within 3 cents; most are within 0.5 cents.
