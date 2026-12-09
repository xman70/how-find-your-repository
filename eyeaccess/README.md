# EyeAccess

**EyeAccess** is a planned Android app for people with severe motor disabilities. It aims to let a person **browse the web and type in English and Greek using only their eyes**, through the device's ordinary front camera, without touching the screen once the app is set up.

> **Project status: Phase 2 (camera and face landmarks) built on 9 December 2026; its CI checks pass, and its device measurements are pending.** The app has an onboarding flow, home, settings, privacy and about screens, the dwell-selection engine and a **Camera setup** screen. That screen runs the front camera and MediaPipe Face Landmarker on the device, shows the picture with a face box, and advises on distance, position, head tilt and light. **The app still cannot be controlled by eye**: nothing on screen follows the eyes until the Phase 3 calibration. Every control is a standard control, operable by touch and designed for Android's accessibility services. Testing with TalkBack, Switch Access and Voice Access has not been done yet. Camera tracking has run only on CI emulators, which have no real camera or face; the device procedures are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md).
>
> EyeAccess has **not** been tested with people with disabilities. It is **not** a medical device. It must **not** be used as a sole or emergency communication channel. Its suitability will be established only through the studies planned in Phase 6.

## Planned capabilities

| Capability | Status |
|---|---|
| Front-camera eye tracking (on-device MediaPipe Face Landmarker landmarks plus per-user calibration) | Face and iris landmarks built (Phase 2; device measurements pending). Calibration and the gaze cursor: Phase 3. |
| Calibration with an honest accuracy report | Planned: Phase 3 |
| Dwell selection with a progress ring, pause/resume and adjustable dwell time; blinking is never the default click | Engine and controls built and unit-tested (Phase 1). They only respond to gaze once Phase 3 provides a gaze source. |
| Grouped gaze keyboard for English and Greek (accents, final sigma, prediction subject to licences) | Planned: Phase 4 |
| Hardened in-app browser: address entry, scrolling, links list, zoom-to-select, tabs, bookmarks | Planned: Phase 5 |
| Scanning mode, head-pointer mode (labelled as head control), drift correction | Planned: Phase 6 |
| Pursuit Yes/No/Help panel; facial-gesture switch | Experimental: Phase 6 |
| Control of other apps (AccessibilityService or IME) | Experimental, optional: Phase 7 |

## Privacy commitments

These are part of the architecture and are tested (see [TEST_PLAN.md](TEST_PLAN.md) §7):

- Eye tracking runs **only on the device**. Camera images are processed in memory and are **never saved or uploaded**.
- **No analytics, crash-reporting or advertising SDKs.** No recording of user activity, and no collection of typed text.
- Only the settings that are needed are stored: preferences, calibration parameters and bookmarks. **Delete all data** is available in Settings.
- The only network use is the built-in browser, for the sites the user opens. Certificate validation is never disabled.
- No cloud features are planned. Any future one would be off by default and would need informed consent.

## Documents

| Document | Contents |
|---|---|
| [docs/FEASIBILITY_REPORT.md](docs/FEASIBILITY_REPORT.md) | Evidence-based feasibility assessment (Harvard references), MVP, risks |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Modules, data flow, interfaces, WebView hardening, privacy architecture, dependency matrix |
| [DECISIONS.md](DECISIONS.md) | Architecture decision records ADR-001 to ADR-020 (updated in Phases 1 and 2) |
| [PROJECT_PLAN.md](PROJECT_PLAN.md) | Roadmap for Phases 0–8, gates G1–G8, risk register, owner decisions, next instruction |
| [TEST_PLAN.md](TEST_PLAN.md) | Unit, instrumented, accuracy, usability, security and privacy tests; device matrix; release checklist |
| [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) | Step-by-step procedures and a results template for tests on physical devices (Phase 2: permission flow, benchmark, 30-minute soak, storage check) |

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

**The face model.** The build downloads MediaPipe's Face Landmarker model (`face_landmarker.task`, 3,758,596 bytes) from Google's model storage and stops unless its SHA-256 matches the value pinned in `core/tracking/build.gradle.kts`. The model is not stored in this repository.

**Continuous integration.** [`.github/workflows/eyeaccess-android.yml`](../.github/workflows/eyeaccess-android.yml) runs both commands on every push that changes this folder. It also runs the privacy audits in `scripts/`:

- TP-PRIV-01: the merged manifest;
- TP-PRIV-02: the dependency deny-list;
- TP-PRIV-05: forbidden calls in the source code.

It also builds the release APK with R8 and checks the 16 KB alignment of both APKs (TP-REL-02). The results are in [PROJECT_PLAN.md](PROJECT_PLAN.md) §8.1 and §8.2, and in [TEST_PLAN.md](TEST_PLAN.md) §3.1 and §3.2.

**Application ID.** `com.example.eyeaccess` is a placeholder and is not for publication (ADR-018).

## Licence

Not yet chosen. Apache-2.0 is proposed (ADR-018). Third-party components keep their own licences. MediaPipe and the Face Landmarker model are Apache-2.0, and the Face Mesh model card excludes life-critical uses.

**Change to MediaPipe.** When the app is built, EyeAccess changes one MediaPipe class: the factory that creates MediaPipe's usage logger returns MediaPipe's own no-op logger, so that no usage statistics are collected or sent. The library that would send them is left out of the app (ADR-020). This notice is given under section 4(b) of the Apache License 2.0.
