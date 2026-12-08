# EyeAccess

**EyeAccess** is a planned Android app for people with severe motor disabilities. It aims to let a person **browse the web and type in English and Greek using only their eyes**, through the device's ordinary front camera, without touching the screen once the app is set up.

> **Project status: Phase 0 complete (feasibility and architecture). No application code exists yet.**
>
> EyeAccess has **not** been tested with people with disabilities. It is **not** a medical device. It must **not** be used as a sole or emergency communication channel. Its suitability will be established only through the studies planned in Phase 6.

## Planned capabilities

| Capability | Status |
|---|---|
| Front-camera eye tracking (on-device MediaPipe Face Landmarker landmarks plus per-user calibration) | Planned: Phases 2–3 |
| Calibration with an honest accuracy report | Planned: Phase 3 |
| Dwell selection with a progress ring, pause/resume and adjustable dwell time; blinking is never the default click | Planned: Phases 1 and 3 |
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
| [DECISIONS.md](DECISIONS.md) | Architecture decision records ADR-001 to ADR-019 |
| [PROJECT_PLAN.md](PROJECT_PLAN.md) | Roadmap for Phases 0–8, gates G1–G8, risk register, owner decisions, next instruction |
| [TEST_PLAN.md](TEST_PLAN.md) | Unit, instrumented, accuracy, usability, security and privacy tests; device matrix; release checklist |

## Repository layout

This folder is **self-contained**. The repository root holds an unrelated Python project that EyeAccess does not use or modify (ADR-002). From Phase 1, the Gradle project lives here: `eyeaccess/settings.gradle.kts`, `eyeaccess/app/`, `eyeaccess/core/…` and `eyeaccess/feature/…`.

## Building

There is nothing to build yet. Phase 1 creates the Gradle project:

- AGP 9.5.3;
- Gradle 9.6.0;
- JDK 17;
- Kotlin 2.4.21;
- minSdk 28, targetSdk 36, compileSdk 37.

How the build is verified (CI or a local Android Studio build) is decided by the repository owner (ADR-017).

## Licence

Not yet chosen. Apache-2.0 is proposed (ADR-018). Third-party components keep their own licences. MediaPipe is Apache-2.0, and its Face Mesh model card excludes life-critical uses.
