# Functional Training AI Coach

An Android app that plans your functional training session for today, runs it with built-in timers and learns from every workout you log. Bring your own AI key; everything else stays on your phone.

<p>
<img src="features/checkin/src/test/screenshots/today_ready_light.png" width="200" alt="Today">
<img src="features/workout/src/test/screenshots/workout_preview_full_light.png" width="200" alt="Workout preview">
<img src="features/workout/src/test/screenshots/run_work_light.png" width="200" alt="Work timer">
<img src="features/history/src/test/screenshots/history_switcher_progress_light.png" width="200" alt="Progress">
</p>

## Features

- **Workout of the day from AI.** Each plan is built from your history, recent feedback and your gym's equipment, so the next session follows from the last one.
- **Check-in before training.** Available time, energy, sore spots and a note. Only the time is required.
- **Functional training formats.** Warm-up, strength, metcon and mobility blocks; `sets`, `AMRAP`, `EMOM`, `for time`, `intervals`, `Tabata` and `flow`.
- **Built-in timers.** Work and rest timers run from the plan, keep going with the screen locked and survive app restarts.
- **Edit before and during the session.** Change exercises, sets, load and timers by hand, or describe the change in one line and let the coach rework the blocks you have not done yet.
- **Log as you go.** Sets, loads and metcon results are recorded during the workout; a short summary closes the session.
- **Ready before you reach the gym.** Generate the next workout at home; running it needs no connection.
- **Exercise catalog.** Built-in catalog with technique notes, filtered by your equipment. New movements suggested by the coach join the catalog only after you confirm them.
- **History and progress.** Every workout with plan versus actual, edits and feedback; charts for working weight, volume and repeated metcons.
- **Offline voice notes (Russian).** On-device speech recognition for feedback, no audio leaves the phone.
- **English and Russian.** The interface and the exercise catalog are available in both languages.
- **Home screen widget.** Shows the next workout or how long since the last one.
- **Your data, your file.** Full export and import to a single JSON file. No accounts, no cloud.

## How the AI works

The app talks to any OpenAI-compatible chat completions endpoint; base URL, model and key are set in Settings, and the key is kept in Android Keystore. Plans follow a JSON schema generated from the Kotlin model classes. Every reply is validated against the exercise catalog, your equipment, timer limits and the time you have; an invalid reply is retried with the error and is never shown.

Each request carries your profile, equipment, the check-in and a layered history: recent workouts in full, a per-exercise summary computed by the app, and a short coach journal the AI rewrites itself.

## Requirements

- Android 15 (API 35) or newer.
- An API key for an OpenAI-compatible endpoint.
- About 250 MB of free space for the optional voice recognition model.

## Download

Prebuilt APKs are on the [Releases page](../../releases). Download `wod-coach-<version>.apk` together with the matching `.sha256` file.

- Android 15 (API 35) or newer is required.
- Android asks to allow installation from unknown sources when the APK is opened. Allow it for the browser or file manager used to install the app.
- Verify the download before installing: put both files in the same folder and run `shasum -a 256 -c wod-coach-<version>.apk.sha256`, or `sha256sum -c wod-coach-<version>.apk.sha256` on Linux. The `.sha256` file contains the expected hash and the APK name.
- Open Settings after the first launch and enter the AI endpoint, model and API key. Workouts are generated only after that.
- Install updates over the existing app. Every release is signed with the same key, so uninstalling is not needed and the data stays.

Builders can produce the same APK locally with `tools/release.sh <version>`; see `CHANGELOG.md` for release notes. The script needs the signing values in `WODCOACH_KEYSTORE`, `WODCOACH_KEYSTORE_PASSWORD`, `WODCOACH_KEY_ALIAS` and `WODCOACH_KEY_PASSWORD`, and publishes a draft only with `--publish`.

## Build

```bash
./gradlew :app:assembleDebug
```

Then install the APK and enter your endpoint and key in Settings.

Debug builds are signed with the debug keystore committed at `config/signing/debug.keystore`
(alias `androiddebugkey`, password `android`). Every machine, including CI, therefore signs
debug APKs with the same certificate, and `adb install -r` works across them without
uninstalling the app and losing its data. The keystore was generated once with:

```bash
keytool -genkeypair -keystore config/signing/debug.keystore -storetype JKS \
  -storepass android -keypass android -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10950 \
  -dname "CN=Android Debug,O=Android,C=US"
```

`config/signing/debug-cert.sha256` holds the certificate SHA-256 digest that
`apksigner verify --print-certs` prints for the debug APK; it is not the digest of the
keystore file. CI fails when the APK signer does not match it. This key protects nothing:
release APKs are signed only with the `WODCOACH_*` values and stay unsigned when those are
not set.

## Tech

Kotlin, Jetpack Compose with Material 3 Expressive, Navigation 3, Room, DataStore, Ktor, kotlinx.serialization, Glance, sherpa-onnx for on-device speech.

## Architecture

The modules below are the ones declared in `settings.gradle.kts`. The edges are the project dependencies declared in each module's `build.gradle.kts`; the feature convention plugin additionally wires `:core:model`, `:core:ui` and `:navigation` into every feature.

```mermaid
graph TD
  app[":app"]
  navigation[":navigation"]
  coreModel[":core:model"]
  coreTimer[":core:timer"]
  coreUi[":core:ui"]
  coreData[":core:data"]
  coreAi[":core:ai"]
  coreCatalog[":core:catalog"]
  coreSpeech[":core:speech"]
  featureOnboarding[":features:onboarding"]
  featureCheckin[":features:checkin"]
  featureWorkout[":features:workout"]
  featureSummary[":features:summary"]
  featureHistory[":features:history"]
  featureCatalog[":features:catalog"]
  featureSettings[":features:settings"]
  widget[":widget"]

  app --> navigation
  app --> coreModel
  app --> coreUi
  app --> coreData
  app --> coreAi
  app --> coreCatalog
  app --> coreTimer
  app --> coreSpeech
  app --> featureOnboarding
  app --> featureCheckin
  app --> featureWorkout
  app --> featureSummary
  app --> featureHistory
  app --> featureCatalog
  app --> featureSettings
  app --> widget
  coreAi --> coreModel
  coreAi --> coreData
  coreAi --> coreCatalog
  coreCatalog --> coreModel
  coreData --> coreModel
  coreData --> coreCatalog
  coreTimer --> coreModel
  coreUi --> coreModel
  featureOnboarding --> coreData
  featureOnboarding --> coreAi
  featureOnboarding --> coreSpeech
  featureCheckin --> coreData
  featureCheckin --> coreAi
  featureCheckin --> coreSpeech
  featureWorkout --> coreTimer
  featureWorkout --> coreData
  featureWorkout --> coreAi
  featureWorkout --> coreSpeech
  featureSummary --> coreData
  featureSummary --> coreAi
  featureSummary --> coreSpeech
  featureHistory --> coreData
  featureCatalog --> coreData
  featureCatalog --> coreCatalog
  featureSettings --> coreData
  featureSettings --> coreAi
  featureSettings --> coreSpeech
  widget --> coreModel
```

State is unidirectional: an immutable `UiState` plus events in a `StateFlow`, with no logic in composables. Features do not depend on each other; only `:app` assembles them. Data lives in Room, with schemas committed and a migration test for every schema change.

The stack, with versions from `gradle/libs.versions.toml`:

| Area | Library | Version |
|---|---|---|
| Language | Kotlin | 2.5.0 |
| Build | Android Gradle Plugin | 9.5.3 |
| UI | Jetpack Compose BOM | 2026.12.00 |
| UI | Material 3 | 1.5.0 |
| Dependency injection | Metro | 1.6.1 |
| Navigation | Navigation 3 | 1.2.2 |
| Data | Room | 2.8.5 |
| Serialization | kotlinx.serialization | 1.13.0 |
| Concurrency | kotlinx.coroutines | 1.11.0 |
| Network | Ktor | 3.6.2 |
| Widget | Glance | 1.2.0 |
| Preferences | DataStore | 1.3.0 |
| Lifecycle | AndroidX Lifecycle | 2.11.1 |
| Palette | MaterialKolor | 5.0.1 |
| Speech | sherpa-onnx | 2.0.3 |
| Archive handling | Apache Commons Compress | 1.28.0 |
| Annotation processing | KSP | 2.3.15 |
| Formatting | ktfmt | 0.65.1 |
| Formatting | Spotless | 8.12.0 |
| Static analysis | detekt | 2.0.0-alpha.7 |
| Lint | Compose Lint Checks | 1.6.1 |
| Screenshot tests | Roborazzi | 1.81.0 |
| Unit tests | Robolectric | 4.18.1 |
| Tests | Turbine | 1.2.1 |

Reference documents: [requirements](docs/requirements.md) and [design](DESIGN.md).

## Development

Requirements come from `gradle/libs.versions.toml` and `build-logic`: JDK 21 as the Gradle JVM toolchain and Kotlin JVM target, Android compile SDK 37.2, min SDK 35, target SDK 37 and Robolectric SDK 35.

Every change passes the same local gate:

```bash
./gradlew ktfmtCheck detekt lintDebug testDebugUnitTest verifyRoborazziDebug assembleDebug
```

Layout matrix tests run the fast subset by default (2 points: font 2.0, ru, 320dp and font 1.0, en, 412dp). Add `-Playout.matrix=full` to run all 30 points; CI uses `full` on every run except the executor gate branches (`ci/batch/gate-*`).

Tests under `src/test/**/acceptance/` are also run on the merge base in executor gate branches (`tools/acceptance_baseline.py`): a test that passes without the change proves nothing. The outcome per test is in the `acceptance-baseline` artifact and never fails the gate.

Golden images are recorded on one machine only, because fonts differ across operating systems: `./gradlew recordRoborazziDebug`, or for one module `./gradlew :features:workout:recordRoborazziDebug`.

## Disclaimer

This app is not medical advice. Check with a professional before starting a training program, especially after an injury or a long break.

## License

[Apache License 2.0](LICENSE).
