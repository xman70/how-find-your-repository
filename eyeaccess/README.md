# EyeAccess

**EyeAccess** is a planned Android app for people with severe motor disabilities. It aims to let a person **browse the web and type in English and Greek using only their eyes**, through the device's ordinary front camera, without touching the screen once the app is set up.

> **Project status: Phase 4 (gaze keyboard) built on 10 December 2026; nobody has typed with their eyes yet, and eye control's accuracy has not been measured on any real face.** The app has onboarding, home, settings, privacy and about screens, the dwell-selection engine, a **Camera setup** screen, **eye-control calibration** (nine calibration dots, twelve check dots and an accuracy report in centimetres and degrees, which can be measured again later without recalibrating), a gaze cursor with pause and resume, gaze scroll buttons on every screen, and now a **gaze keyboard for English and Greek**: keys sized from the calibration, letters grouped as on a phone keypad when the keys are large, Greek accents and final sigma, word suggestions, and masked passwords. A practice screen and a typing test for the pilot use it; the browser that will use it comes in Phase 5. A Settings switch turns eye control and its camera off while keeping the calibration. **Eye control is experimental**: it has run only against synthetic test data and CI emulators, which have no real face, so whether it is accurate and fast enough to use is unknown until the pilots in [docs/PILOT_PROTOCOL.md](docs/PILOT_PROTOCOL.md). Every control remains a standard control, operable by touch and designed for Android's accessibility services; testing with TalkBack, Switch Access and Voice Access has not been done yet. The device procedures are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md).
>
> EyeAccess has **not** been tested with people with disabilities. It is **not** a medical device. It must **not** be used as a sole or emergency communication channel. Its suitability will be established only through the studies planned in Phase 6.

## Planned capabilities

| Capability | Status |
|---|---|
| Front-camera eye tracking (on-device MediaPipe Face Landmarker landmarks plus per-user calibration) | Face and iris landmarks (Phase 2) and calibration with the gaze cursor (Phase 3) built; **experimental**: device and pilot measurements pending. |
| Calibration with an honest accuracy report | Built (Phase 3): accuracy, precision, data loss and recommended target size from twelve check points; not yet measured with participants. |
| Dwell selection with a progress ring, pause/resume and adjustable dwell time; blinking is never the default click | Built (Phases 1 and 3): respond to the gaze cursor after calibration; pause keeps only Resume active. |
| Grouped gaze keyboard for English and Greek (accents, final sigma, prediction subject to licences) | Built (Phase 4): a key per letter, or phone-keypad groups when the keys must be large; Greek tonos, dialytika and final sigma; word suggestions from the FrequencyWords lists (licence review done, legal confirmation pending); **experimental**: typing by gaze not yet measured. |
| Hardened in-app browser: address entry, scrolling, links list, zoom-to-select, tabs, bookmarks | Planned: Phase 5 |
| Scanning mode, head-pointer mode (labelled as head control), drift correction | Planned: Phase 6 |
| Pursuit Yes/No/Help panel; facial-gesture switch | Experimental: Phase 6 |
| Control of other apps (AccessibilityService or IME) | Experimental, optional: Phase 7 |

## Privacy commitments

These are part of the architecture and are tested (see [TEST_PLAN.md](TEST_PLAN.md) §7):

- Eye tracking runs **only on the device**. Camera images are processed in memory and are **never saved or uploaded**.
- The camera runs only while EyeAccess is visible: on Camera setup, during calibration and, once eye control is calibrated and on, on every screen, including while eye control is paused. **Settings → Use eye control** turns it off while keeping the calibration; because eye control cannot then turn itself back on, the app warns first. Android's camera permission can be turned off at any time.
- **No analytics, crash-reporting or advertising SDKs.** No recording of user activity, and no collection of typed text: typed text stays in memory, in the keyboard and the field it was typed for, and a canary test checks that it reaches no file or log (TEST_PLAN TP-PRIV-06).
- Only the settings that are needed are stored: preferences, calibration parameters and bookmarks. **Delete all data** is available in Settings.
- The only network use is the built-in browser, for the sites the user opens. Certificate validation is never disabled.
- No cloud features are planned. Any future one would be off by default and would need informed consent.

## Documents

| Document | Contents |
|---|---|
| [docs/FEASIBILITY_REPORT.md](docs/FEASIBILITY_REPORT.md) | Evidence-based feasibility assessment (Harvard references), MVP, risks |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Modules, data flow, interfaces, WebView hardening, privacy architecture, dependency matrix |
| [DECISIONS.md](DECISIONS.md) | Architecture decision records ADR-001 to ADR-028 (updated in Phases 1 to 4) |
| [PROJECT_PLAN.md](PROJECT_PLAN.md) | Roadmap for Phases 0–8, gates G1–G8, risk register, owner decisions, next instruction |
| [TEST_PLAN.md](TEST_PLAN.md) | Unit, instrumented, accuracy, usability, security and privacy tests; device matrix; release checklist |
| [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) | Step-by-step procedures and a results template for tests on physical devices (Phase 2: permission flow, benchmark, 30-minute soak, storage check) |
| [docs/PILOT_PROTOCOL.md](docs/PILOT_PROTOCOL.md) | The pilots (Decision D4): the Phase 3 gaze pilot (TP-ACC-01 to -05 and TP-UX-01; Gate G3) and the Phase 4 typing pilot (TP-UX-02; Gate G4): consent, procedures, result templates and analyses |
| [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md) | Licence review of the word lists used for word suggestions (ADR-016; the legal confirmation, decision D3, is pending) |

## Repository layout

This folder is **self-contained**. The repository root holds an unrelated Python project that EyeAccess does not use or modify (ADR-002). From Phase 1, the Gradle project lives here: `eyeaccess/settings.gradle.kts`, `eyeaccess/app/`, `eyeaccess/core/…` and `eyeaccess/feature/…`.

## Building

**Toolchain:**

- AGP 9.5.3 and Gradle 9.6.0 (wrapper included);
- JDK 17;
- Kotlin 2.4.21 (built-in Kotlin);
- compileSdk 37.1, targetSdk 36, minSdk 28.

**Commands**, from this folder, with the Android SDK installed (`ANDROID_HOME` or `local.properties`):

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug :core:model:test :core:engine:test
```

```bash
./gradlew api28DebugAndroidTest api36DebugAndroidTest
```

The second command runs the instrumented tests on Gradle-managed emulators with a Pixel 2 profile: API 28 (x86) and API 36 (x86_64). A third device, `api36ps16k`, runs them on an API 36 image with 16 KB memory pages (`./gradlew api36ps16kDebugAndroidTest`). AGP downloads the system images the first time they are used, provided their SDK licences have been accepted (in Android Studio's SDK Manager, or with `sdkmanager --licenses`). The emulators need hardware virtualisation.

**The word lists.** The build downloads the FrequencyWords 2018 English and Greek word lists (`en_50k.txt` and `el_50k.txt`) from a pinned commit and stops unless their SHA-256 values match those pinned in `feature/keyboard/build.gradle.kts`. They are shipped unmodified and credited on the About screen (CC BY-SA 4.0; [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md)). They are not stored in this repository.

**The face model.** The build downloads MediaPipe's Face Landmarker model (`face_landmarker.task`, 3,758,596 bytes) from Google's model storage and stops unless its SHA-256 matches the value pinned in `core/tracking/build.gradle.kts`. The model is not stored in this repository.

**Continuous integration.** [`.github/workflows/eyeaccess-android.yml`](../.github/workflows/eyeaccess-android.yml) runs both commands on every push that changes this folder. It also runs the privacy audits in `scripts/`:

- TP-PRIV-01: the merged manifest;
- TP-PRIV-02: the dependency deny-list;
- TP-PRIV-05: forbidden calls in the source code.

It also builds the release APK with R8 and checks the 16 KB alignment of both APKs (TP-REL-02). The results are in [PROJECT_PLAN.md](PROJECT_PLAN.md) §8.1, §8.2, §8.4 and §8.5, and in [TEST_PLAN.md](TEST_PLAN.md) §3.1 to §3.4.

**Application ID.** `com.example.eyeaccess` is a placeholder and is not for publication (ADR-018).

## Licence

Not yet chosen. Apache-2.0 is proposed (ADR-018). Third-party components keep their own licences. MediaPipe and the Face Landmarker model are Apache-2.0, and the Face Mesh model card excludes life-critical uses.

**Change to MediaPipe.** When the app is built, EyeAccess changes one MediaPipe class: the factory that creates MediaPipe's usage logger returns MediaPipe's own no-op logger, so that no usage statistics are collected or sent. The library that would send them is left out of the app (ADR-020). This notice is given under section 4(b) of the Apache License 2.0.
