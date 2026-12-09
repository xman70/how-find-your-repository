# EyeAccess

**EyeAccess** is a planned Android app for people with severe motor disabilities. It aims to let a person **browse the web and type in English and Greek using only their eyes**, through the device's ordinary front camera, without touching the screen once the app is set up.

> **Project status: Phase 1 (foundation) complete; its gate passed in CI on 9 December 2026.** The app has an onboarding flow, home, settings, privacy and about screens, and the dwell-selection engine. **It does not use the camera yet, so it cannot be controlled by eye.** Every control is a standard control, operable by touch and designed for Android's accessibility services. Testing with TalkBack, Switch Access and Voice Access has not been done yet. Eye tracking arrives in Phases 2 and 3.
>
> EyeAccess has **not** been tested with people with disabilities. It is **not** a medical device. It must **not** be used as a sole or emergency communication channel. Its suitability will be established only through the studies planned in Phase 6.

## Planned capabilities

| Capability | Status |
|---|---|
| Front-camera eye tracking (on-device MediaPipe Face Landmarker landmarks plus per-user calibration) | Planned: Phases 2–3 |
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
| [DECISIONS.md](DECISIONS.md) | Architecture decision records ADR-001 to ADR-019 (updated in Phase 1) |
| [PROJECT_PLAN.md](PROJECT_PLAN.md) | Roadmap for Phases 0–8, gates G1–G8, risk register, owner decisions, next instruction |
| [TEST_PLAN.md](TEST_PLAN.md) | Unit, instrumented, accuracy, usability, security and privacy tests; device matrix; release checklist |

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

The second command runs the instrumented tests on Gradle-managed emulators with a Pixel 2 profile: API 28 (x86) and API 36 (x86_64). AGP downloads the system images the first time they are used, provided their SDK licences have been accepted (in Android Studio's SDK Manager, or with `sdkmanager --licenses`). The emulators need hardware virtualisation.

**Continuous integration.** [`.github/workflows/eyeaccess-android.yml`](../.github/workflows/eyeaccess-android.yml) runs both commands on every push that changes this folder. It also runs the privacy audits in `scripts/`:

- TP-PRIV-01: the merged manifest;
- TP-PRIV-02: the dependency deny-list;
- TP-PRIV-05: forbidden calls in the source code.

The results are in [PROJECT_PLAN.md](PROJECT_PLAN.md) §8.1 and [TEST_PLAN.md](TEST_PLAN.md) §3.1.

**Application ID.** `com.example.eyeaccess` is a placeholder and is not for publication (ADR-018).

## Licence

Not yet chosen. Apache-2.0 is proposed (ADR-018). Third-party components keep their own licences. MediaPipe is Apache-2.0, and its Face Mesh model card excludes life-critical uses.
