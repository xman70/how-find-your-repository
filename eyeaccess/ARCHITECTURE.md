# EyeAccess: Architecture

**Status:** Phases 1 to 7 implemented; Phase 8 built, except what only the owner can do. Gate G1 passed on 9 December 2026 (the foundation modules; §3.3 and PROJECT_PLAN §8.2). Phase 2 (camera and face landmarks, §3.4) passes every CI check (run 48288739609), but Gate G2 still needs results from physical devices (PROJECT_PLAN §8.1). Phase 3 (calibration, gaze cursor and gaze scrolling; §7 to §9 and §12) passes every CI check (run 48404084466), but Gate G3 needs the pilot (PROJECT_PLAN §8.4). Phase 4 (the gaze keyboard, the text-entry port and the eye-control switch; §9.3, §10 and §10.1) passes every CI check (run 48539056532), but Gate G4 needs the typing pilot (PROJECT_PLAN §8.5). Phase 5 (the hardened browser; §11) passes every CI check on the API 28 and API 36 emulators (run 49802061438), but Gate G5 needs the browsing pilot and the network audit (PROJECT_PLAN §8.6). Phase 6 (scanning, head control, drift correction, rest reminders, the facial-gesture switch, Quick answers, speech and the language choice; §12) passes every required CI check (run 50596638915), but Gate G6 needs the intended-user study, which needs ethics approval and clinical partners first (PROJECT_PLAN §8.7). Phase 7 (two decision spikes outside the app; §20) passes every CI check (run 51128375353); Gate G7 keeps both out of the Phase 8 release (PROJECT_PLAN §8.8). Phase 8 (testing and release; §13 and §16) built the release version, its tests, the notices, the privacy policy and the store texts; Gate G8 needs the owner and test devices (PROJECT_PLAN §8.9).
**Date:** 8 December 2026; Phase 1, 2 and 3 updates 9 December 2026; Phase 4 update 10 December 2026; Phase 5 update 16 December 2026; Phase 6 update 20 December 2026; Phase 7 update 22 December 2026; Phase 8 update 29 December 2026
**Related:** [Feasibility report](docs/FEASIBILITY_REPORT.md) · [Decisions](DECISIONS.md) · [Project plan](PROJECT_PLAN.md) · [Test plan](TEST_PLAN.md)
**Citations** (author, year) refer to the [feasibility report's reference list](docs/FEASIBILITY_REPORT.md#references).

**How to read this document:**

- The Kotlin interfaces below are **our own design**. They are illustrative. Their final signatures are fixed in the phase that implements them.
- Every **platform or library API** named here carries one of three labels:
  - **verified**: read in official documentation or library source in December 2026;
  - **known**: a long-standing Android API that has not yet been re-read in its API reference for this project;
  - **to verify**: not yet confirmed.
- All "known" and "to verify" items are listed in §18 and must be checked before they are used.

---

## 1. Architectural drivers

Quality attributes, in priority order:

| # | Attribute | What it means for EyeAccess |
|---|---|---|
| 1 | **User safety and honesty** | Tracking state is always visible. When the face is lost, nothing is selected. The app never claims an accuracy it has not measured. Head control is never labelled as eye tracking. |
| 2 | **Privacy** | Camera frames exist only in memory, inside one module, for one analysis cycle. There is no network access except through the browser's WebView. There are no analytics. |
| 3 | **Tolerance of inaccuracy** | Target sizes, keyboard layout and browser techniques adapt to each user's *measured* accuracy (feasibility report §2.3). |
| 4 | **Testability** | Algorithms are pure, deterministic Kotlin with time passed in as a parameter. They can be unit-tested on the JVM and replayed from recorded landmark traces. |
| 5 | **Replaceability** | Gaze estimation sits behind `GazeEstimator`. The camera and landmark source sits behind one module boundary. |
| 6 | **Performance** | At least 20 fps. Processing latency ≤ 70 ms median and ≤ 120 ms p95 (§7). |
| 7 | **Maintainability** | Few modules, manual dependency injection, no annotation processing, one version catalog. |

**Fixed constraints:**

- minSdk 28, targetSdk 36, compileSdk 37 (ADR-004);
- the MVP works inside the app only (ADR-010);
- no foreground service in the MVP (ADR-011);
- the privacy constraints of the brief (ADR-015).

---

## 2. System context

```mermaid
flowchart LR
  user((User))
  carer((Caregiver or<br/>setup helper))
  subgraph device["Android phone or tablet, on a mount"]
    cam["Front camera"]
    subgraph app["EyeAccess app process"]
      trk["Tracking<br/>CameraX + MediaPipe<br/>(:core:tracking)"]
      eng["Gaze and interaction engine<br/>pure Kotlin (:core:engine)"]
      ui["Compose UI: targets, keyboard,<br/>browser controls"]
      wv["Hardened WebView<br/>(:feature:browser)"]
      ds[("DataStore: settings,<br/>calibration parameters,<br/>bookmarks")]
    end
    wvp["Android System WebView<br/>renderer process"]
  end
  web[("Websites the user opens")]
  sb[("Safe Browsing<br/>(through WebView)")]
  user -- "eye and head movement" --> cam
  cam -- "frames, in memory only" --> trk
  trk -- "landmarks, no pixels" --> eng
  eng -- "gaze samples and selections" --> ui
  ui --> wv
  wv --- wvp
  wvp -- "HTTPS" --> web
  wvp -- "lookups" --> sb
  ui <--> ds
  carer -. "one-time setup: install, permissions, mount" .-> device
```

Plain-text version:

```
 User ──eyes/head──▶ [Front camera]
                         │ frames (memory only, never stored)
                         ▼
              ┌──────────────────────── EyeAccess process ─────────────────────────┐
              │ :core:tracking  ──landmarks──▶  :core:engine  ──gaze/selections──▶ UI │
              │ (CameraX+MediaPipe)             (pure Kotlin)          (Compose)    │
              │                                                          │          │
              │                     DataStore (settings, calibration ◀───┤          │
              │                     parameters, bookmarks)               ▼          │
              │                                               Hardened WebView      │
              └──────────────────────────────────────────────────────│─────────────┘
                                                                     ▼
                                         WebView renderer ──HTTPS──▶ websites the user opens
                                                          ──────────▶ Safe Browsing
 Caregiver ┄┄ one-time setup (install, camera permission, mount) ┄┄▶ device
```

**Trust boundaries:**

1. **Camera frames.** Only `:core:tracking` receives them. They are never written to storage or sent anywhere.
2. **Web content.** It is untrusted and runs in the WebView renderer process. It has no JavaScript bridge to the app. Data returned by our injected scripts is validated as untrusted input (§11).
3. **Persisted data.** It lives in app-private storage, and backup is disabled (ADR-012). It contains no images and no typed text, apart from bookmark titles and URLs that the user chooses to save.

---

## 3. Module structure and dependency rules

### 3.1 Modules

A module is added **in the phase that first needs it** (ADR-014), so the project compiles at every step.

| Module | Type | Added in | Responsibility | May depend on |
|---|---|---|---|---|
| `:app` | Android application | 1 | Single activity. Compose host and navigation. Manual DI container (`AppContainer`). Onboarding and home screen. Manifest: permissions, hardening. Wires ports to implementations. | All modules |
| `:core:model` | Kotlin/JVM | 1 | Value types (`GazeSample`, `FaceObservation`, `GazeFeatures`, `Settings`, `CalibrationProfile`, `Bookmark`, …). **Ports** (interfaces): `SettingsRepository`, `DataEraser`, `FaceTracker` (built in Phases 1 and 2); a gaze-source port (Phase 3), `CalibrationRepository`, `TextEntryRequester` (built in Phases 3 and 4); `BookmarkRepository` (planned). | kotlinx-coroutines-core (`Flow` in port signatures). No serialization: stored documents live in `:core:data`. |
| `:core:engine` | Kotlin/JVM | 1 (dwell, target resolution, pause); 2 (filtering, tracking quality, positioning, frame pacing); 3 (features, estimators, calibration, fixation detection); 4 (keyboard); 6 (alternative input) | Pure algorithms: feature extraction, `GazeEstimator` implementations, One Euro filter, tracking-quality monitor, positioning assessment, frame pacing, I-DT fixation detection, calibration fitting and validation metrics, dwell state machine, target resolution, pause control; the keyboard's layouts and controller, `TextBuffer`, `GreekRules`, `Predictor`, lexicon filter and typing measures (Phase 4); `ScanningController`, `HeadPointer`, `DriftCorrector`, `RestReminder`, `FacialGestureSwitch`, `PursuitDetector` and the speech helpers `VoiceChoice` and `SpeechChunks` (Phase 6); `LabelFit`, the type size of a label (Phase 8) | `:core:model` only |
| `:core:data` | Android library | 1 | DataStore-backed repositories; schema migrations; delete-all-data | `:core:model`, DataStore, kotlinx-serialization-json |
| `:core:ui` | Android library | 1 | Design system (high-contrast theme, large type). Gaze-aware components: `DwellButton`, progress ring, gaze cursor, pause/resume target. `InteractionHost`, which binds the engine to Compose layout. Accuracy-adaptive layout helpers. Phase 6: the scanning highlight and Select bar (`ScanHighlight`, `ScanSelectBar`) and `SpeakButton`. Phase 8: `FittedLabel`, a label that is never cut; `ScreensWithSelectBar`, which gives the screens and the Select bar their places; and `keepPhoneKeyboardClosed` (ADR-054). | `:core:model`, `:core:engine`, Compose |
| `:core:tracking` | Android library | 2 | Camera source (CameraX), face landmarker (MediaPipe), mapping to `FaceObservation`, the `FaceTracker` implementation (`CameraFaceTracker`) and the on-screen camera view (`TrackingCameraView`). The quality monitor it feeds is pure code in `:core:engine`. | `:core:model`, `:core:engine`, CameraX, MediaPipe, kotlinx-coroutines-android, Compose (camera view only) |
| `:feature:settings` | Android library | 1 | Settings, privacy explanation, delete-all-data, diagnostics (local only). Phase 6: the Control methods screen (pointer, selection method and scanning step, the gesture switch, drift correction, rest reminders, Quick answers), and on the Settings screen the speech switch and the language choice. | `:core:model`, `:core:ui` |
| `:feature:calibration` | Android library | 2 (camera setup); 3 (calibration); 6 (head control, gestures, Quick answers) | Camera setup: permission flow, positioning guide and tester panel (Phase 2). Calibration and validation screens, accuracy report (Phase 3). Head control setup, the gesture switch's Try it screen and Quick answers (Phase 6). It receives the camera view from `:app` as a composable slot and never touches the camera itself (R-1). | `:core:model`, `:core:engine`, `:core:ui` |
| `:feature:keyboard` | Android library | 4 | Gaze keyboard (English and Greek): the full-screen keyboard screen, the practice screen and the typing test (TP-UX-02); loads the bundled word lists. The editing rules and prediction are pure code in `:core:engine`. | `:core:model`, `:core:engine`, `:core:ui` |
| `:feature:browser` | Android library | 5 | WebView browser, tabs, bookmarks, links list, zoom-to-select, scrolling | `:core:model`, `:core:ui` |
| `:spike:pointer` | Android library | 7 (decision spike, not for users) | Spike A, the system pointer: an accessibility service with an overlay pointer and bar that taps where the user looks, and its explanation and consent screen (§20.1, ADR-046). Used only by `:app`'s `spike` build | `:core:model`, `:core:engine`, `:core:ui`, Compose, Lifecycle and coroutines |
| `:spike:keyboard` | Android application | 7 (decision spike, not for users) | Spike B, the gaze keyboard as an input method for other apps, in an app of its own with no permission (§20.2, ADR-047) | `:feature:keyboard`, `:core:ui`, `:core:model` |
| `:spike:cameraprobe` | Android application | 7 (test fixture, never published) | The camera probe for TP-SPIKE-04: no activity, an accessibility service and an input method that only count camera frames (§20.3, ADR-045) | Android platform only |
| `:releasecheck` | Android library with instrumented tests only | 8 (tests, never part of the app) | Tests of the release build from outside: operates the installed app through UI Automator, in English and Greek (ADR-049) | No module of the app. It gets a copy of the string files, to compare what the app shows with what was written |
| `build-logic/` | Included Gradle build | 2; 8 | Build plugins of the project: replaces MediaPipe's usage logger (ADR-020), downloads the face model and the word lists and checks their SHA-256, and copies MediaPipe's notice into the app (ADR-050) | Android Gradle plugin API |

### 3.2 Dependency rules

These rules are checked in code review and, where a script can check them, in CI:

- the dependency audit (TEST_PLAN TP-PRIV-02) enforces R-6;
- the source audit (TP-PRIV-05) rejects logging, printing, network, WebView, JavaScript-bridge, media-store and image-encoding calls in production code. Since Phase 2 it allows camera, MediaPipe and image code only in `:core:tracking` (R-1), and rejects any file access there. From Phase 5 it will allow WebView code only in `:feature:browser` (R-2);
- the module types enforce R-3: `:core:model` and `:core:engine` use the Kotlin/JVM plugin, so the Android SDK is not on their classpath. R-4 is checked in review: `:feature:settings` and `:feature:calibration` do not depend on each other.

- **R-1.** Only `:core:tracking` may depend on CameraX or MediaPipe, or handle image data.
- **R-2.** Only `:feature:browser` may use `WebView`. The `INTERNET` permission is added in Phase 5, when the browser arrives.
- **R-3.** `:core:model` and `:core:engine` are JVM-only:
  - no Android SDK;
  - no file or network I/O;
  - no clocks or threads: time is a parameter.
- **R-4.** Feature modules do not depend on each other. `:app` composes them. For example, the browser asks for text through the `TextEntryRequester` port, and `:app` routes the request to the keyboard.
- **R-5.** Features use the ports in `:core:model`. `:app` binds the implementations in `AppContainer`.
- **R-6.** No module may depend on analytics, crash-reporting, advertising or remote-configuration SDKs.

```mermaid
flowchart TD
  app[":app"]
  subgraph features
    fs[":feature:settings"]
    fc[":feature:calibration"]
    fk[":feature:keyboard (P4)"]
    fb[":feature:browser (P5)"]
  end
  subgraph core
    ui[":core:ui"]
    tr[":core:tracking"]
    da[":core:data"]
    en[":core:engine (JVM)"]
    mo[":core:model (JVM)"]
  end
  app --> fs & fc & fk & fb & tr & da & ui
  fs --> ui
  fc --> ui & en
  fk --> ui & en
  fb --> ui
  ui --> en
  tr --> en & mo
  da --> mo
  en --> mo
  ui --> mo
  fs & fc & fk & fb --> mo
```

### 3.3 Phase 1 as built

| Module | Main types | Depends on |
|---|---|---|
| `:core:model` (JVM) | `GazeSample`, `TrackingState`, `InputKind`, `ScreenPoint`, `Bounds`, `AppSettings`, `TargetScale`, `DwellTimeLimits`; ports `SettingsRepository` and `DataEraser` | kotlinx-coroutines-core |
| `:core:engine` (JVM) | `DwellStateMachine`, `DwellConfig`, `TargetResolver`, `ResolverConfig`, `PauseController`, `InteractionEngine`, `InteractionFrame`; target types `GazeTarget`, `TargetId`, `TargetRole` | `:core:model` |
| `:core:data` | `DataStoreSettingsRepository`, `SettingsDocument` (the stored JSON document, schema version 1), `SettingsSerializer`, `SettingsCodec`, `LocalDataEraser` | `:core:model`, DataStore 1.3.0, kotlinx-serialization-json 1.9.0 |
| `:core:ui` | `EyeAccessTheme` and the target-scale and reduced-motion locals; `InteractionHost`, `InteractionHostState`, `GazeInteractionController`, `GazeTargetRegistry`, `Modifier.gazeTarget`, `Modifier.dwellProgressOutline`; `DwellButton`, `DwellToggle`, `DwellOption`, `EyeAccessScreen`, `NoticeCard`, `TrackingUnavailableNotice` | `:core:model`, `:core:engine`, Compose BOM 2026.12.00 |
| `:feature:settings` | `SettingsScreen` (dwell time, target size, high contrast, reduced motion, delete all data), `PrivacyScreen` | `:core:model`, `:core:ui` |
| `:app` | `EyeAccessApplication`, `AppContainer` (manual DI), `MainActivity`, `EyeAccessApp`, `AppNavigation` and the routes; onboarding, home and about screens | all of the above; Navigation 3 1.2.2; Activity Compose 1.13.0; Lifecycle 2.11.1 |

**Differences from the Phase 0 plan, and why:**

- **Target and dwell types live in `:core:engine`, not `:core:model`.** Only the engine and the UI binding use them, and `:core:model` stays limited to data that crosses module boundaries.
- **Serialization lives in `:core:data`.** `AppSettings` in `:core:model` carries no serialization annotations. `:core:data` maps it to `SettingsDocument`, so the stored format can change without touching the model.
- **No gaze source exists.** `AppContainer.gazeSamples` is a `StateFlow` that never emits in Phase 1. Gaze selection is therefore inactive, and the home screen says so. There is no simulated tracking.

**Rule learnt in Phase 1: navigation entries read current state.** `AppNavigation` hands the settings to each destination's content through `rememberUpdatedState`, never as the plain value captured when the entry was built (ADR-019). Before this rule, an open Settings screen kept showing the old dwell time after a change; an emulator test found it, and `bba4c28` fixed it. Later features must follow the same rule for any state they pass into navigation entries, such as tracking state or the calibration profile.

### 3.4 Phase 2 as built

| Module | Main types added in Phase 2 | Depends on |
|---|---|---|
| `:core:model` (JVM) | `FaceObservation` (478 landmarks, blendshape scores by name, transformation matrix; no pixels), `TrackedFrame`, `TrackingStatus`, `TrackingProblem`, `ProcessingDelegate`, `ThermalLevel`, `FrameStatistics`, `TrackingDiagnostics`; port `FaceTracker` | unchanged |
| `:core:engine` (JVM) | `OneEuroFilter`, `OneEuroFilter2D`; `TrackingQualityMonitor` (counters, frame rates, latency percentiles); `FrameRateLimiter`, `ThermalFramePolicy`, `delegateOrder`, `createWithFallback`; `PositioningAssessor` with `PositioningThresholds`, `PositioningReport` and `FaceMeshTopology` | unchanged |
| `:core:tracking` (new) | `CameraFaceTracker` (implements `FaceTracker`) and `TrackingCameraView`; internal `FaceLandmarkerFactory`, `FaceObservations`, `FrameConversion`, `LumaGrid`, `ThermalWatcher` | `:core:model` (API), `:core:engine`, CameraX 1.7.0 (`camera-core`, `-camera2`, `-lifecycle`, `-compose`), MediaPipe `tasks-vision` 1.3.0 with two libraries excluded (ADR-020), kotlinx-coroutines-android, Lifecycle Compose, Compose UI |
| `:feature:calibration` (new, one phase early) | `CameraSetupScreen` (permission flow, positioning guide, tester panel), the `CameraView` slot type, `cameraPermissionState` | `:core:model`, `:core:engine`, `:core:ui`, Activity Compose, Lifecycle Compose |
| `:app` | `CameraSetupRoute`, `AppContainer.faceTracker`, a "Camera setup" button on the home screen | adds `:core:tracking` and `:feature:calibration` |
| `build-logic` (included build) | Gradle plugins `eyeaccess.model-asset` (downloads the face model for each build variant and checks its SHA-256) and `eyeaccess.mediapipe-no-telemetry` (ADR-020) | the AGP API, at compile time only |

**How a session runs:**

1. **Start and stop.** `TrackingCameraView` runs the tracker inside `repeatOnLifecycle(STARTED)` on the camera's own lifecycle, which never gets further than either the screen's lifecycle (from Navigation 3) or the activity's (`BoundedLifecycleOwner`). The camera and the face model therefore run only while the Camera setup screen is shown and the app is visible. Since Phase 3 the calibration intro shows the same view, and `GazeCameraSession` also runs the tracker, without a preview, while a calibration profile fits the window and the app is visible (ADR-022). Leaving the screen or the app cancels the session, which unbinds the camera, closes the face model and shuts down the analysis thread (TEST_PLAN TP-INST-05).
   - **The session runs on `Dispatchers.Main`**, inside the screen's effect but not on the composition's own dispatcher. It is real-time work driven by CameraX and the clock, not by drawing frames. In the app both dispatchers use the main thread.
   - **Why this matters in tests.** Under the Compose v2 test APIs the composition's dispatcher is a `StandardTestDispatcher`. A coroutine on it "is queued and does not execute until the test explicitly advances the virtual clock" (Compose guide "Migrate to v2 testing APIs"). The camera test waits in real time, so in CI runs 48278004338 and 48283941115 the session stopped at its first suspension point, waiting for CameraX to start. It never stopped in the background, and its status stayed "starting" on all three emulators. Running the session on `Dispatchers.Main` fixed this. In run 48288739609 the session stopped 103 to 383 ms after the app went to the background, on all three emulators.
   - **The activity bound was added while this was being diagnosed** (commit 08b30ee), before the cause was known, and it did not fix the failure. It is kept because it states in the app's own code that the camera never runs while the activity is below STARTED, instead of relying on how Navigation 3 handles entry lifecycles. Four unit tests cover it.
2. **Capture.** A `Preview` and an `ImageAnalysis` use case are bound to the front camera. Both ask for a 4:3 aspect ratio, so the preview shows the same field of view as the analysed image. Both follow the display's rotation, also when a phone is flipped straight from one landscape side to the other and Android does not rebuild the screen (Phase 8; ADR-006). Analysis asks for 640×480 (the closest higher size, then lower), RGBA_8888 output and keep-only-latest back-pressure.
3. **Pacing.** A frame-rate limiter admits or skips each frame before any conversion. Its interval follows the thermal status: no limit up to "light"; at most 20, 15 and 10 frames per second at "moderate", "severe", and "critical" or above. These are initial values; the soak test (TP-PERF-03) checks them. The thermal listener needs API 29, so API 28 has no limit.
4. **Conversion.** An admitted frame becomes a bitmap with `toBitmap()`, and the `ImageProxy` is closed at once. The bitmap is rotated upright, so the landmarks refer to the upright, unmirrored image. A coarse grid of mean luma values (16 by 12 cells) is taken from it for the light check.
5. **Landmarks.** The bitmap goes to `detectAsync` with a strictly increasing millisecond timestamp. The face model runs on the CPU; until Phase 8 the GPU was tried first (ADR-006). A tester can choose the other processor on the tester panel, which replaces the model. If the GPU fails, the CPU takes over and the panel shows the reason. The model is created, replaced and closed on the thread that submits the frames.
6. **Results.** The result listener maps each result to a `FaceObservation` inside a `TrackedFrame`, which holds numbers only, and updates the `TrackingQualityMonitor`. The state becomes "face lost" after 500 ms without a face. Diagnostics are published twice a second. Latency runs from analyzer entry to the face result, measured with `System.nanoTime()` (monotonic).
7. **Screen.** `CameraSetupScreen` shows the mirrored preview with the face box drawn over it. It turns the `PositioningAssessor` report (distance, placement, roll, light) into advice lines, and announces the tracking status as a polite live region. A tester toggle, off whenever the screen opens and never stored, shows the diagnostics and the landmark checks listed in §18.

**Differences from the Phase 0 plan, and why:**

- **`:feature:calibration` arrived in Phase 2, not Phase 3.** The camera setup screen is the first step of calibration. To respect R-1, the feature never touches the camera: `:app` passes `TrackingCameraView` in as a composable slot (`CameraView`), and the feature sees only the `FaceTracker` port.
- **The port is `FaceTracker`, not `EyeTracker`.** Phase 2 produces face observations, not gaze. The gaze port arrives with calibration in Phase 3. Until then `AppContainer.gazeSamples` never emits, and dwell selection by gaze stays inactive.
- **Rotation is done by rotating the bitmap**, not through `ImageProcessingOptions`. The landmarks then refer to the upright image, so the overlay and the positioning checks need no further transform. The cost is a second bitmap for each rotated frame; the device benchmark (TP-PERF-01) decides whether to change this.
- **Frames are paced in software.** The analyzer skips frames before conversion. The CameraX frame-rate API and Low Light Boost (§5) are not used yet; both are candidates after the benchmark.
- **The quality monitor, positioning rules and frame pacing are pure code in `:core:engine`**, so they are unit-tested on the JVM (TP-UNIT-01 and the Phase 2 tests in TEST_PLAN §3.2).
- **The diagnostics overlay is a tester toggle on the Camera setup screen**, not a stored developer setting. Nothing about it needs storing.
- **MediaPipe's usage statistics are switched off at build time** (ADR-020). This was not in the Phase 0 plan: the reporting path was found while verifying MediaPipe in Phase 2.
- **The face model is not kept in the repository.** The build downloads it from Google's model storage and fails unless its SHA-256 matches (§17). The word lists come the same way (ADR-016). When a server or the connection fails, the build tries again, up to six times within about a minute.

**Privacy as built:**

- Frames, bitmaps and the luma grid exist only in memory, for one analysis cycle. MediaPipe also hands back its input image with each result; EyeAccess ignores it.
- The preview is drawn on screen only.
- `:core:tracking` contains no file access at all, and no production code logs (TP-PRIV-05). An instrumented test runs the camera, then scans the app's storage for image files and frame-sized files (TP-PRIV-03).

---

## 4. Component responsibilities (brief modules A–H)

| Brief module | Main components | Gradle module(s) | Phase |
|---|---|---|---|
| **A. Main app** | `MainActivity`, `AppContainer`, navigation, onboarding (with caregiver guidance), home screen | `:app` | 1 |
| **B. Eye-tracking engine** | `CameraFrameSource`, `FaceLandmarkerAdapter`, `ObservationMapper`, `FeatureExtractor`, `GazeEstimator` (`RegressionGazeEstimator`; `HeadPointerEstimator`, labelled as head control), `OneEuroFilter2D`, `BlinkGate`, `TrackingQualityMonitor`, `EyeTrackerImpl` | `:core:tracking`, `:core:engine` | 2–3 |
| **C. Calibration** | `PositioningGuide`, `CalibrationSession`, `RidgeCalibrator`, `ValidationReport`, profile storage | `:feature:calibration`, `:core:engine`, `:core:data` | 3 |
| **D. Eye interaction and dwell** | `InteractionHost`, `Modifier.gazeTarget`, `TargetResolver`, `FixationDetector`, `DwellStateMachine`, `PauseController`, `GazePointer` | `:core:ui`, `:core:engine` | 1 (engine and components, unit-tested); 3 (driven by live gaze) |
| **E. Keyboard** | `KeyboardLayout` (EN, EL), grouped two-step keyboard UI, `TextBuffer`, `GreekRules`, `Predictor` | `:feature:keyboard` | 4 |
| **F. Browser** | `BrowserScreen`, `TabManager`, `WebViewFactory` (hardening), `NavigationPolicy`, `LinkExtractor`, `ZoomToSelect`, `ScrollController`, bookmarks | `:feature:browser`, `:core:data` | 5 |
| **G. Accessibility and UX** | Theme (contrast, size), screen-reader semantics on every target, accuracy-adaptive layout, localisation (EN/EL), `ScanningController` (P6), pursuit panel (P6, experimental), text-to-speech (P6, optional) | `:core:ui`, `:core:engine`, all features | 1, 6 |
| **H. Privacy and security** | Manifest hardening, privacy screen, delete-all-data, logging policy, WebView-only network, `FLAG_SECURE` during password entry | `:app`, `:feature:settings`, `:feature:browser`, `:core:data` | 1, 5, 8 |

---

## 5. Runtime pipeline: from camera frame to selection

```mermaid
sequenceDiagram
  autonumber
  participant CX as CameraX ImageAnalysis<br/>(analyzer thread)
  participant MP as MediaPipe FaceLandmarker<br/>(LIVE_STREAM)
  participant EN as Engine<br/>(single-thread dispatcher)
  participant UI as InteractionHost<br/>(main thread)
  CX->>CX: ImageProxy (RGBA_8888)<br/>toBitmap(), then close() at once
  CX->>MP: detectAsync(MPImage, timestampMs)
  Note over MP: flow limiting drops frames<br/>while busy (live-stream mode)
  MP-->>EN: result listener: FaceLandmarkerResult<br/>mapped to FaceObservation (landmarks only)
  EN->>EN: FeatureExtractor, then GazeEstimator,<br/>then One Euro filter, then BlinkGate
  EN-->>UI: StateFlow of GazeSample
  UI->>UI: FixationDetector, then TargetResolver,<br/>then DwellStateMachine
  UI->>UI: Hover / Progress / Select<br/>(target action runs here)
```

**Steps and the APIs they use:**

1. **Capture.**
   - A CameraX `ImageAnalysis` use case uses the front camera and is bound to a lifecycle that follows the activity's (as built: bounded by both the screen's and the activity's lifecycles, §3.4).
   - Output format `OUTPUT_IMAGE_FORMAT_RGBA_8888`, set with `setOutputImageFormat` (verified; the default is YUV_420_888).
   - Analysis resolution is set through `ResolutionSelector` (verified). We start at about 640×480. The final size is chosen by the device benchmark (TEST_PLAN TP-PERF-01).
   - Back-pressure: keep only the latest frame, `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` (verified; used since Phase 2).
   - Frame rate: the CameraX deterministic frame-rate API, `CameraInfo.getSupportedFrameRateRanges(sessionConfig)` and `SessionConfig.setExpectedFrameRateRange` (verified in the release notes), where supported. Not used in Phase 2, which paces frames in software (§3.4).
   - Low Light Boost (Android 15+, where supported; verified): `isLowLightBoostSupported`, `enableLowLightBoostAsync`, `getLowLightBoostState`. Not used in Phase 2.
2. **Conversion.**
   - `ImageProxy.toBitmap()` (verified), then `BitmapImageBuilder(bitmap).build()`, which gives an `MPImage` (verified).
   - Face Landmarker accepts `Bitmap.Config.ARGB_8888` input (verified in the source Javadoc).
   - The `ImageProxy` is closed as soon as the bitmap exists.
   - We follow the official sample's ownership pattern: a new bitmap per frame, released to the garbage collector. Buffer reuse is considered only after profiling.
   - Rotation comes from the frame's rotation metadata, `ImageInfo.getRotationDegrees()` (verified). It could be applied through `ImageProcessingOptions.Builder.setRotationDegrees(int)` (verified in the 1.3.0 classes) or by rotating the bitmap. Phase 2 rotates the bitmap (§3.4).
   - Face Landmarker rejects a region of interest (verified: `IllegalArgumentException`), so the whole frame is always passed.
3. **Landmarks.**
   - `FaceLandmarker.createFromOptions(...)` with `RunningMode.LIVE_STREAM`, `setResultListener` and `setErrorListener`.
   - Options: `setNumFaces(1)`; `setMinFaceDetectionConfidence`, `setMinFacePresenceConfidence` and `setMinTrackingConfidence`; `setOutputFaceBlendshapes(true)`; `setOutputFacialTransformationMatrixes(true)`.
   - `BaseOptions` with the `Delegate` set to CPU, or to GPU when a tester chooses it, falling back to CPU on failure (until Phase 8: GPU first; ADR-006).
   - Frames are submitted with `detectAsync(image, timestampMs)`.
   - All of these are verified in `FaceLandmarker.java`. The source also shows two behaviours:
     - input timestamps **must be monotonically increasing**;
     - live-stream mode **enables flow limiting**, so frames may be dropped while the task is busy.
4. **Mapping.** The listener converts `FaceLandmarkerResult` to `FaceObservation`. As built in Phase 2, this holds the normalised coordinates of all 478 landmarks, every blendshape score by name and the facial transformation matrix. **No pixel data is kept.**
   - **Iris rings** (verified in `FaceLandmarksConnections`, and checked against the library at run time by an instrumented test): left 474–477, right 469–472. The documented centre landmarks are 468 and 473. The tester panel shows how far each lies from the mean of its ring; this check needs a face in front of a real camera (§18).
   - **Eye contours:** the `FACE_LANDMARKS_LEFT_EYE` and `FACE_LANDMARKS_RIGHT_EYE` sets (verified). The corner indices used, 33 and 133 (right set) and 263 and 362 (left set), are members of those sets (instrumented test). Whether "left" means the person's left is checked on a device: the tester panel draws the two sets in different colours and states the result. Nothing is saved. The lid apexes are chosen in Phase 3.
5. **Engine.** Runs on a single-threaded dispatcher:
   - `FeatureExtractor` produces `GazeFeatures`, or null when the face is invalid or the eyes are closed.
   - `GazeEstimator.estimate` produces a raw screen point.
   - `OneEuroFilter2D` smooths it.
   - `BlinkGate` freezes the cursor while the eyelids are closing.
   - The result is a `GazeSample`, published in a `StateFlow`.
6. **Interaction.** Runs on the main thread:
   - `InteractionHost` collects the samples.
   - `FixationDetector` (I-DT) decides whether a fixation is under way.
   - `TargetResolver` hit-tests the sample against the registered target bounds, applying magnetism and hysteresis.
   - `DwellStateMachine` emits `Hover`, `Progress` and `Select`.
   - The selected target's action runs. The gaze cursor and progress ring are drawn.

**Frame lifetime (privacy invariant):**

- A frame exists only between the analyzer callback and the conversion that follows it, plus the time MediaPipe holds its input.
- No code path writes a `Bitmap`, `ImageProxy` or `MPImage` to storage, logs, the clipboard or the network.
- TEST_PLAN TP-PRIV-03 checks this through a storage audit, and TP-PRIV-05 through a code-search rule.

---

## 6. Key interfaces (illustrative, our own API)

```kotlin
// :core:model, package eyeaccess.core.model

/** Who is steering the pointer. The UI label must follow this; head control is never called eye tracking. */
enum class InputKind { EYE_GAZE, HEAD_POINTER }

enum class TrackingState { STOPPED, STARTING, TRACKING, FACE_LOST, PAUSED_BY_USER, ERROR }

/** One landmark result. Normalised image coordinates only; never pixels. */
class FaceObservation(
    val timestampNanos: Long,
    val landmarks: FloatArray,              // x, y, z triples for the subset in LandmarkSubset
    val blendshapes: Map<String, Float>?,   // selected categories only; names to verify (§18)
    val transformMatrix: FloatArray?,       // 4×4 facial transformation matrix; layout to verify (§18)
)

/** Numeric features for gaze estimation. Derived from landmarks; contains no image data. */
class GazeFeatures(val timestampNanos: Long, val values: DoubleArray, val eyeOpenness: Float)

data class ScreenPoint(val x: Float, val y: Float)          // window coordinates, px

data class GazeSample(
    val timestampNanos: Long,
    val point: ScreenPoint?,               // null while the face is lost or the eyes are closed
    val confidence: Float,                 // 0..1, from the tracking-quality monitor
    val state: TrackingState,
    val inputKind: InputKind,
)

/** Replaceable estimator. Pure: all per-user state lives in the CalibrationProfile it is given. */
interface GazeEstimator {
    val id: String                         // e.g. "ridge-v1", "head-pointer-v1"
    val inputKind: InputKind
    fun estimate(features: GazeFeatures, profile: CalibrationProfile): ScreenPoint?
    fun fit(samples: List<CalibrationSample>, screen: ScreenGeometry): CalibrationResult
}

/** Port implemented by :core:tracking; consumed by :core:ui and the features. */
interface EyeTracker {
    val state: StateFlow<TrackingState>
    val gaze: StateFlow<GazeSample?>
    val features: Flow<GazeFeatures>       // used during calibration; numbers only
    fun setProfile(profile: CalibrationProfile?)
    fun pause()
    fun resume()
}

/** Port implemented by :app (TextEntryCoordinator), served by :feature:keyboard. As built in Phase 4. */
fun interface TextEntryRequester {
    suspend fun requestText(request: TextEntryRequest): TextEntryResult
}
// TextEntryRequest: label, initialText, kind (TEXT, SEARCH, URL, PASSWORD), language, maxLength.
// TextEntryResult: Done(text) or Cancelled. Their toString() reveals lengths only (ADR-015).
```

**Estimators:**

- **`RegressionGazeEstimator`** (MVP). Ridge regression per axis on the features in §8.
- **Head control** (as built in Phase 6: `HeadPointer` in `:core:engine`, selected through `PointerConfig.Head`; ADR-037). It maps the head's yaw and pitch, read from MediaPipe's facial transformation matrix and measured from a captured neutral pose, to the screen. Its samples carry `InputKind.HEAD_POINTER`, so every UI surface shows "head control". Project Gameface also moves a cursor with the head (FR §4), but its mapping code was not examined, and EyeAccess uses none of it.
- **A future appearance-based CNN estimator** would need eye-region pixels. It would therefore live inside `:core:tracking`, the only module allowed to handle images, as a frame-level adapter that emits the same `GazeSample`. The interface shape is decided when that research track starts (ADR-003 review trigger).

---

## 7. Threading, performance budget and back-pressure

| Stage | Thread | Budget (initial target, measured in Phase 2) |
|---|---|---|
| Analyzer: `toBitmap`, `detectAsync` submit | One background executor owned by `:core:tracking` | ≤ 10 ms |
| Face Landmarker inference | MediaPipe internal (CPU or GPU delegate) | ≤ 40 ms |
| Engine: features, estimation, filtering | `Dispatchers.Default.limitedParallelism(1)` (known coroutines API) | ≤ 3 ms |
| UI: hit test, dwell, draw | Main thread | Inside the 16 ms frame |
| **Processing latency** (analyzer entry to `GazeSample` emission) | n/a | **≤ 70 ms median, ≤ 120 ms p95** |

**Measurement:**

- Latency is measured with `SystemClock.elapsedRealtimeNanos()` (known API) at analyzer entry and at emission, and summarised in memory only.
- End-to-end delay from light hitting the sensor to the cursor moving needs external equipment. It is out of scope; this is documented in TEST_PLAN TP-PERF-02.

**Back-pressure:**

- CameraX keeps only the latest frame.
- MediaPipe's flow limiter drops frames while it is busy.
- The engine conflates its input, keeping the latest sample.
- No queue can grow without bound.

**Thermal and battery behaviour (Phase 2):**

- An adaptive frame rate, for example 30 fps down to 15 fps when the thermal status rises or the user is idle. The thermal-status listener is a known API (API 29+, guarded for API 28).
- Pause tracking when EyeAccess is not visible: the lifecycle unbinds the camera.

**As built in Phase 2:**

- The analyzer runs on one thread that `:core:tracking` owns (`EyeAccess-analysis`). Results arrive on MediaPipe's thread; one lock per session guards the shared state, and screens read `StateFlow`s.
- The session coroutine runs on the main thread through `Dispatchers.Main`, not on the composition's frame-clock dispatcher (§3.4). It binds the camera, creates the face model on an I/O thread and publishes diagnostics every 500 ms.
- The thermal limit caps processing at 20, 15 and 10 frames per second at the "moderate", "severe" and "critical" levels (§3.4). There is no idle reduction yet. Since Phase 3, tracking runs whenever a calibration profile fits the window and the app is visible, including while eye control is paused (ADR-022, ADR-023), so the battery cost on devices (TP-PERF-03) matters more and is still unmeasured.
- The stage budgets above are not yet measured: the tracker records camera and processed frame rates, latency (median, 95th percentile, maximum), dropped frames and face presence, and the device procedures in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) read them.

---


**Background gaze session (Phase 3, ADR-022).** While a calibration profile fits the window (or the calibration screen is shown), the camera permission is granted and the app is at least started, `GazeCameraSession` runs the same tracker with **image analysis only**. `FaceGazeTracker` turns each tracked frame into iris features on `Dispatchers.Default` and, with an active profile, into a pointer sample; the pointer is confined to that one coroutine. `FaceGazeTracker` implements the `GazeTracker` port of `:core:model` in `:core:engine`, not in `:core:tracking` as the Phase 3 instruction said: it needs no Android code, so it is tested on the JVM (`FaceGazeTrackerTest`), and `:core:tracking` supplies its frames through the `FaceTracker` port (`CameraFaceTracker`). While a camera preview is on screen, the background session stops and the preview screen runs the camera instead.

**The screen stays on (Phase 8, ADR-022).** Android counts touches and keys as use of the phone, not selections with the eyes or the head. While the background session may run, the app's root therefore carries Compose's `Modifier.keepScreenOn()`; so does the camera preview of *Camera setup* and of the calibration's first page. Compose counts the places that ask for it, so leaving one of them does not end it for the other. When the last one is gone, Android's own time applies again.

## 8. Calibration design (Phase 3)

**Flow:**

1. Positioning check.
2. Calibration targets.
3. Fit.
4. Validation targets.
5. Report.
6. The user or caregiver accepts or repeats.

**1. Positioning check.**

- The face is centred and fully visible.
- The distance is estimated in the 30–40 cm band, from iris size or the transformation matrix (**to verify** which is more reliable).
- Head roll is within limits; the model card cites about 8°.
- The lighting is adequate.
- A live preview is shown only on screen and never recorded.

**2. Calibration targets.**

- **9 points** on a 3×3 grid at about 10 %, 50 % and 90 % of the screen.
- Each target shrinks over about 1.5 s.
- The first 300–500 ms after onset (the saccade and settling) is discarded.
- If the face is lost or a blink occurs inside the window, the target is repeated.

**3. Fit.**

- Ridge regression per axis:

  > w = (FᵀF + λI)⁻¹ Fᵀy

- λ is chosen by **leave-one-target-out cross-validation**. All stable samples are used, grouped by target.
- **Model order is chosen by cross-validation** between:
  - (a) linear eye features;
  - (b) quadratic eye features (1, u, v, u², v², uv per axis).

  Each may add linear head-pose and face-position terms.
- With 9 distinct targets, a quadratic model has 6 coefficients per axis and stays identifiable.
- **Head-pose terms are only weakly determined**, because users keep still during calibration. The ridge penalty shrinks them. Whether head-movement compensation works without a dedicated head-movement calibration step is an open **Phase 3 question**. Chhimpa et al. (2024) relied on real-time recalibration.

**4. Validation targets.**

- **12 points**, separate from the calibration points and never used for fitting.

**5. Report.** Includes:

- median and mean error, in cm and in degrees at the estimated distance;
- **RMS sample-to-sample precision**;
- **data loss**;
- error by screen region;
- the **recommended target pitch**, from the heuristic in feasibility report §2.3, at least 1.2 cm.

**Features** (initial set, refined in Phase 3):

- **Per eye:**
  - iris centre relative to the eye corners, normalised by eye width (u, v);
  - eye openness.
- **Head:** yaw, pitch and roll from the transformation matrix (axis and matrix conventions **to verify**).
- **Face position and scale in the image:** face centre (x, y) and interocular distance, as a proxy for viewing distance.

**Phase 3 implementation (see ADR-021 to ADR-025):** calibration targets are shown centre first, then around the edge, 1.5 s each with the first 400 ms discarded; a target is shown again (up to three times) when more than 20 % of its frames lacked a face or fewer than 5 were usable. Validation uses a 4 × 3 grid at 15 %, 38 %, 62 % and 85 % across and 15 %, 50 % and 85 % down, which shares no point with calibration and covers every third-by-third region. The stable part of each validation target is the longest I-DT fixation (2 cm, 200 ms) of the filtered pointer. Samples exist only in memory; only parameters are stored (ADR-025). Step 1 is the intro: it asks for the camera permission if it is missing, and otherwise shows the positioning panel of Camera setup (preview, status and advice). The preview's view runs the camera; when the targets appear, the background session takes over without a preview, so targets use only frames analysed after they appear (status-only frames are skipped). A run stops with a message when no frame arrives for 10 s.

**Phase 8: what changed in the calibration.**

- **It can finish.** One effect in `CalibrationScreen` shows the targets of a stage and then calculates, and it changes the stage only as its last act. Compose cancels an effect when the part of the screen that it belongs to goes away. Until Phase 8 the effect switched to "Working…" before it calculated; that took its own part of the screen away, cancelled it, and left the screen there for good. No calibration could finish, in any build since Phase 3 (PROJECT_PLAN §8.9, item 24).
- **The pointer is there when it is needed.** The pointer, the pause button and scanning are hidden only while the targets are shown (ADR-022).
- **The report says when the pointer hardly follows the eyes** (ADR-053).
- **A flipped phone starts the screen again** at its first page, because targets that were shown on one side say nothing about the other.
- **Tests:** TP-INST-15 runs whole calibrations with a synthetic eye; TP-INST-16 makes and saves one with the pointer alone; `CalibrationTest` runs one in the release build with the emulator's camera.

**Quick recalibration:**

- 5 points (the corners and the centre).
- Refits with the stored profile as the prior.
- **Phase 3:** an output correction on top of the stored model rather than a refit: a shift, or an affine map of the stored output whose slopes are ridge-penalised towards the stored mapping, chosen by leave-one-target-out cross-validation (`CorrectionFitter`). Accuracy is not measured again; the report keeps the last validation numbers and says so.

**Accuracy check (Phase 3):** the 12 validation targets through the saved profile; the report is shown and nothing is saved or changed. It serves TP-ACC-04 and TP-ACC-05 and lets the user or a helper decide whether to recalibrate.

**Profiles:**

- One per rotation of the display (upright, upside down and each landscape side), recorded with the screen size. Since Phase 8 the choice also follows a phone that is flipped straight from one landscape side to the other (ADR-006).
- **Stored:** feature-normalisation statistics, weights, λ, the validation summary, the timestamp and the app version.
- **Never stored:** images, landmarks or raw samples.

**Drift correction (as built in Phase 6; ADR-038):**

- Each dwell selection with eye gaze gives a pair: the mean pointer position during the dwell and the target's centre. Interactions as implicit calibration data follow Huang et al. (2016) and Papoutsaki et al. (2016).
- `DriftCorrector` moves an offset 20% of the way towards each error. It learns on an axis only from targets no larger than 4 cm on that axis and from errors up to 3 cm, and the offset is limited to 1.5 cm on each axis.
- The offset lives in memory and is never stored. It is reset when the profile, the pointer mode or the screen changes. The stored calibration is never changed.
- Off by default and labelled experimental until TP-REPLAY-01 runs on recorded traces (TEST_PLAN §3.6).

---

## 9. Interaction design

### 9.1 Dwell state machine (`:core:engine`)

```mermaid
stateDiagram-v2
  [*] --> Idle
  Idle --> Dwelling: fixation on target T
  Dwelling --> Dwelling: same T, progress += dt
  Dwelling --> Grace: gaze leaves T or sample lost
  Grace --> Dwelling: back on T within tolerance
  Grace --> Idle: tolerance expired (progress decays to 0)
  Dwelling --> Selected: progress ≥ dwell time
  Selected --> Cooldown: emit Select(T)
  Cooldown --> Idle: cooldown elapsed and gaze has left T (re-arm)
  Idle --> Paused: Select(pause target)
  Dwelling --> Paused: Select(pause target)
  Paused --> Idle: dwell on Resume (longer dwell)
  Idle --> Suspended: face lost
  Dwelling --> Suspended: face lost
  Suspended --> Idle: face stable again
```

**Defaults** (design values; adjustable by the user or caregiver; tuned in Phase 3):

| Parameter | Value |
|---|---|
| Dwell time | 1,000 ms, range 400–3,000 ms |
| Grace tolerance | 150–250 ms. Progress **decays** during grace instead of resetting. |
| Cooldown | About 500 ms. Selecting the same target again requires looking away first. |
| Resume dwell | 1.5 × the dwell time |

**Invariants** (TEST_PLAN TP-UNIT-04):

- Nothing is selected without accumulated dwell ≥ the dwell time on one target.
- Nothing is selected while paused or suspended.
- Nothing is selected while the cooldown is active.
- Nothing is selected from a blink.

### 9.2 Target resolution (`TargetResolver`)

- Targets register their bounds in window coordinates from Compose layout, using `Modifier.gazeTarget(id, role, onSelect)`.
- **Hit test:** the target that contains the point. If there is none, the nearest target within the *magnetism radius*. The radius scales with the user's measured accuracy.
- **Hysteresis:** the current target is kept until the gaze leaves its bounds expanded by a margin. This prevents flicker between neighbours.
- **Quiet zones:** content areas (text previews, page content when not in a selection mode) are never registered as targets. This follows Penkar et al. (2012).

### 9.3 Pause, blink and face loss

- A **pause target** sits at the top right of every screen. It and the control at the top left (Back, Cancel or End) each take at most half of the width, and no other control stands or scrolls under it (Phase 8; ADR-023).
- When paused, every target is inert except **Resume**, which needs 1.5 × the dwell time. The engine decides this itself (`PauseController`) and gets every sample also while paused, so that it sees the pointer leave the button after a pause by dwell. Up to and including version 0.8.1 it did not, and Resume stayed silent (ADR-023).
- A blink freezes the cursor and never selects (ADR-007).
- When the face is lost, the cursor is hidden, selections are suspended and a "Look at the screen" banner appears. Tracking resumes once the face has been stable for a short time.
- **Eye control off** (Phase 4; ADR-022 amendment). *Settings → Use eye control* turns eye control off after a warning whose first choice keeps it on. Off stops the background camera session, hides the cursor and the pause button, gives the interaction host no samples, and keeps the calibration. Eye control cannot turn itself back on, so the warning says that someone will need to touch the switch, calibrate again or set up head control; saving a calibration and setting up head control turn it on (ADR-022, Phase 8 amendment). While it is off, *Control methods* says so and can turn it on.

### 9.4 Accuracy-adaptive layout

From the profile's recommended pitch, `AdaptiveGrid` computes how many columns and rows fit the screen (ADR-008). Every screen is designed for the coarsest level first:

- 3×6 on a phone, as in feasibility report §2.3.
- Denser layouts are unlocked only by measured accuracy.

---

## 10. Keyboard design (Phase 4)

**Levels** (chosen from measured accuracy; ADR-008):

- **Level A:** full layout, for tablets or very accurate users.
- **Level B:** grouped two-step layout, the **phone default**.
- **Level C:** scanning or gesture input. As built in Phase 6, scanning works on every screen, the keyboard included, so Level C is the Level B keyboard operated by scanning (ADR-036), not a separate layout.

**Level B layout:**

- 8–9 letter groups of 3–4 letters each, a 3-slot prediction row, and **Space, Backspace, Accent, Done, Cancel**.
- The first dwell opens a group as large single-letter keys. The second dwell types the letter.

**Greek rules** (`GreekRules`, pure, unit-tested):

- The accent (tonos) and dialytika work as dead keys. They compose with the next vowel into precomposed Unicode: ά έ ή ί ό ύ ώ ϊ ϋ ΐ ΰ.
- **Final sigma:** when a word boundary is committed (space, punctuation, Done), a word-final σ becomes ς. Capital Σ has no final form.

**Prediction:**

- Prefix lookup in a frequency lexicon.
- **No persistent learning of typed words in the MVP.** An optional, local, opt-in "remember my words" setting, with a delete option, was a Phase 6 candidate; it was not built, because it would store typed words, which needs its own decision. It would never apply to password fields.

**Lexicons** ship only after licence review (feasibility report §4.3; ADR-016).

**Output:**

- Text returns through `TextEntryRequester` to the caller: the browser's address bar or a page field.
- Insertion into page fields is a **Phase 5 spike** (risk R7). The candidate is JavaScript insertion into `document.activeElement`.

**Password fields:**

- Detected through a page script.
- The preview shows masked characters and prediction is disabled.
- `WindowManager.LayoutParams.FLAG_SECURE` (known) is set while the keyboard is open, to block screenshots and screen recording.

### 10.1 Phase 4 as built

The plan above holds, with these refinements (ADR-026 to ADR-028).

**Layouts and levels** (`:core:engine`, `Keyboard` and its controller):

- The keys are generated in order of importance and laid out in the adaptive grid at the pitch the calibration recommends (§9.4): up to three word suggestions, the letters, Space, Delete, Done, Shift, Accent (Greek, Level A only), a symbols group chosen for the field kind, a digits group, Language and Clear. Keys that do not fit go on further pages, reached with *More*.
- Letters are in **alphabetical order**, so they read the same at any number of columns.
- **Level A** (a key per letter) is used only when every main key fits on one page; otherwise **Level B** groups the letters as phone keypads do: English `abc def ghi jkl mno pqrs tuv wxyz`, Greek `αβγ δεζ ηθι κλμ νξο πρσ τυφ χψω`. Opening a group shows its letters, with each Greek vowel followed by its marked forms, so every letter takes at most two selections. Level C remains Phase 6.
- Without a calibration, the keys have the smallest size, 1.2 cm, and the screen says so.
- **The keys stay in place while the user types** (Phase 7; TP-INST-12). The typed text always takes the height of two lines, or of one where there is little room, and the status line one line, whatever they show: a longer text loses its first lines, so its end stays in view, and a status that does not fit loses its end. Before, both grew with their content, and the keys below them moved.
- **The keys get their room first** (Phase 8; ADR-008, TP-UNIT-21, TP-INST-12). `KeyboardRoom` (`:core:engine`, pure) says how much of the height the keys keep and in which order the texts give way. `rememberTextPlan` (`:feature:keyboard`) measures the texts in the phone's own type and fits them into the rest, so what a header holds is handed over as data (`KeyboardHeader`), not as finished parts of the screen. A voice that is missing or found does not move the keys either. `AdaptiveGrid.inTwo` arranges the two keys of last resort.
- **A line of text is as high as Compose makes it** (Phase 8; `lineHeightIn` in `:core:ui`, `LineHeightTest`). Android enlarges large letters less than small ones when someone chooses larger type. Above 105 %, Compose therefore keeps the proportion between a line and its letters and does not convert the line's height by itself, so a line becomes higher than a plain conversion says (read in AndroidX's source; feasibility report, source files). Whoever reserves room for lines must use this function.
- **Every label is whole** (Phase 8; ADR-008, TP-INST-13). `FittedLabel` (`:core:ui`) measures the words of a label and `LabelFit` (`:core:engine`, pure) chooses the largest type at which no word is broken or cut, on one or two lines; only a long suggested word may be shortened, in its middle. Quick answers uses it too. Buttons, switches and choices, which grow with their text, use `ButtonLabel`: the phone's type size, smaller only where one word is wider than the control.
- **On a phone held sideways** (a window lower than 480 dp and wider than high; Phase 8), the texts stand in a column at the left and the keys beside them, below the pause button. Everything keeps its place there too while the user types; the line of state may take three lines there, and the texts give way in the same order as above the keys (ADR-008, TP-INST-12).
- A **compact form** (`KeyboardScreen(compact = true)`) serves the keyboard spike (§20.2): no header, one line of typed text, and only the height that the grouped keys need to fit on one page.
- Clear asks first; Cancel asks only when the text changed.

**Greek rules:** as planned. At Level A the Accent key cycles through tonos, dialytika and both for the next vowel; final sigma is written on Space, punctuation and Done.

**Prediction:** `Predictor` offers the three most frequent words that start with the typed letters, from the FrequencyWords 2018 English and Greek lists (50,000 words each). The lists are downloaded at build time from a pinned commit, checked against SHA-256, and shipped unmodified with attribution; letters-only, tokeniser-fragment and blocklist filtering happens on the device, in memory (ADR-016, `docs/LEXICON_LICENCES.md`). Greek matching ignores accents and the form of sigma. Nothing typed is learned.

**Text entry** (ADR-027):

- `TextEntryCoordinator` in `:app` implements `TextEntryRequester`. It holds at most one request; a new request ends the open one as `Cancelled`.
- While a request is open, the navigation shows the full-screen keyboard route on top. The route key holds no text, so nothing typed enters the saved back stack.
- The open request holds its keyboard with what is typed so far (`OpenKeyboard`, in memory only), so the text is still there after Android has rebuilt the screen, for example because the phone was turned. Closing the app ends the request (Phase 8).
- Callers launch requests from `AppContainer.uiScope`, never from a screen's composition, because `NavDisplay` removes the screens below the top entry from composition.
- Phase 5 must launch the address bar's and page fields' requests the same way and handle `Cancelled`.

**Field kinds:** text (suggestions; a capital at the start of each sentence), search (suggestions, no automatic capitals), web address (address symbols, no suggestions or capitals) and password.

**Passwords:** the preview shows bullets, and accessibility services get only "Password, hidden" and the length; there are no suggestions; the window is marked secure (`FLAG_SECURE`) while the password keyboard is open and cleared when it closes (`KeyboardTest`).

**Typing test:** the screen for TP-UX-02 shows frozen phrases (`TypingPhrases`) and, after each block, the measures of ADR-028, computed from counts and times only. The results are not stored and disappear when the screen closes.

**Not yet built:** a system input method (Phase 7, ADR-010). Page fields, the address bar and password detection in pages came in Phase 5 (§11), and Level C, the keyboard operated by scanning, in Phase 6 (§12).

---

## 11. Browser design and WebView hardening (Phase 5)

**Status:** built in Phase 5 and tested on emulators only (API 28 with WebView 69, API 36 with WebView 133). TP-UX-03, the browsing tasks without touch, has not been run.

**Screen layout.** The page fills the screen above a toolbar of large dwell targets in two rows:

- **Back**, **Address** (shows the page's website; choosing it opens the gaze keyboard) and **Menu**;
- **Up**, **Links**, **Area** and **Down**.

The address button names the website, not the whole address, and never cuts the end of the name, which says whose website it is (`NavigationPolicy.shownSite`, `SiteLabel`; ADR-030). Screen readers get the whole address. Back and Menu take at most 30% of the width each, so that the name has room in the largest type too.

While a panel (menu, tabs, bookmarks, the list of links) or Area selection is shown, the toolbar keeps its space, hidden, and a loading line keeps its place too, so the page never changes size: what was listed stays where it was, and content fixed to the bottom of a page stays in the area the user chose. An early build removed the toolbar instead; this was found while the browser screen test (TP-INST-09) was written, and its Area test checks the fix.

The menu holds Forward, Reload or Stop, Tabs ("Tabs: 2 of 4"), Bookmarks, Bookmark this page, Clear browsing data, the Safe Browsing state and Close the browser. The app-wide Pause stays in the gaze overlay (ADR-023). **Deviation from the Phase 0 plan:** there are no separate scroll zones and no Page up/Page down; Up and Down move the page by half a screen (`SCROLL_FRACTION` 0.5), so the same two targets serve both.

**On a phone held sideways (Phase 8, ADR-008).** In a window lower than 480 dp and wider than high, the buttons stand at the left of the page over the whole height, in three rows: Back and the address; Menu, Links and Area; Up and Down. One layout places both forms (`PageWithButtons`). The page has the same place in the composition in both forms, so a change of the window's shape alone does not take its `WebView` out and put it back. Area selection's *Cancel* bar takes the toolbar's place in both forms and never changes the page's size.

**What covers a page (Phase 8).** A notice, a website's question (a JavaScript dialog) and a new tab's page can be longer than their space. Up and Down move that text first, and the page only when the text is at its end, because without a touch nothing else could. A page that waits for an answer does not move. The buttons of a notice or a question stay in view while its text scrolls above them, as in Android's own dialogs; where that would leave the text less than about three lines, as on a phone held sideways, everything scrolls (`CoverCard`). All three keep clear of the gaze pause button: below it, or beside it in a low window (`clearOfPauseButton`, ADR-023).

**Tabs.** Up to 4, each with its own `WebView`, owned by `BrowserSession` for the life of the app process (ADR-031) and destroyed when the tab closes. A new tab shows a start page with up to 3 bookmarks and the "experimental" notice. The list of tabs names each one by its page's title, or by its website while there is none, and says *Shown now* below the name of the open one. After Back, Forward or Reload the title comes from WebView's own list of the tab's pages, in memory (ADR-031).

**Selecting things in a page.** Page elements are never dwell targets themselves: they are usually too small and too close together for front-camera gaze (§9). **Deviation:** the "direct dwell on large elements" planned in Phase 0 was not built.

1. **Links.** A page script, run with `evaluateJavascript`, lists the visible links, buttons, fields, lists, checkboxes and radio buttons: kind, accessible name, rectangle and an opaque token. Elements whose centre is covered by something else are not listed. A checkbox, round button, list or field that a website makes transparent, to draw its own, is listed when a tap at its centre reaches it, and a checkbox or round button that only its label works, in the label's place (ADR-029, Phase 8). EyeAccess shows all of them as large buttons, 5 to a page.
2. **Area (zoom-to-select).** The page is divided into 6 areas (3 rows, 2 columns); a dwell on one lists only the elements inside it. Since Phase 8 a low page has fewer rows, so that no area is lower than the chosen button size where that can be helped, and three columns if it is wide enough for them (ADR-008).

**Actions (ADR-029, from the R7 spike).** Links, buttons and other controls get a finger tap at the centre of the element, measured again just before the tap; the page's measures are converted with the view's width alone, because a page learns late of a new height. The exception is a checkbox or round button that the website hides behind its label: its label gets a script's click. Fields are focused by script; their text (never a password's) is read, edited on the gaze keyboard, and put back with the browser's `insertText` editing command, with the value setter as fallback. The keyboard starts with English letters for the address and for a page's web or e-mail address fields, in which addresses are nearly always written, and with the app's language for other fields; its Language key still switches. There is no Enter key for pages: a form is sent with its own button (a search button, for example), chosen from Links. Lists (`<select>`) are shown as EyeAccess's own list. Script results are **untrusted input**: size-limited, parsed against a schema (`PageElementParser`, `ScriptValues`), addresses checked with the navigation policy, and never shown as HTML.

**The phone's own windows (Phase 8, ADR-054).** The pointer can use only what EyeAccess draws, so nothing else opens for it. The phone's keyboard never opens in EyeAccess; a finger's touch on a page's text field opens the gaze keyboard for it. For 6 seconds after each tap by the app the web views have no activity, and without one WebView opens no calendar, colour picker or list. After a finger's touch it does. What cannot be filled in this way: fields inside frames, and for the pointer fields for a date, a time, a colour or a range.

**Hardening (ADR-030, ADR-032).** The test column names the CI check; "device" marks what only a device can show.

| Setting or handler | Value | Checked by | Threat addressed (Android security risks index) |
|---|---|---|---|
| JavaScript bridge and message channels (`addJavascriptInterface`, `addWebMessageListener`, `addDocumentStartJavaScript`, web message ports) | **Never used** | Source audit (TP-PRIV-05); TP-SEC-03 checks that pages see no bridge object | "WebView – Native bridges" |
| `allowFileAccess`, `allowContentAccess`, file-URL access | `false`, set explicitly | TP-INST-06; TP-SEC-04. **Note:** `file:///android_asset` and `file:///android_res` stay readable whatever `allowFileAccess` says (WebSettings reference), so the navigation policy is the only defence for app assets; TP-SEC-04 checks typed, linked and fetched asset addresses | "WebViews – Unsafe File Inclusion" |
| Navigation policy (`NavigationPolicy`) in `shouldOverrideUrlLoading(WebView, WebResourceRequest)` and before every `loadUrl` | `https` pages only; addresses that would open another app refused; `file:`, `content:`, `javascript:`, `data:`, `blob:`, `chrome:` and `about:` refused as pages; frames may also use `about:blank`, `about:srcdoc`, `data:` and `blob:`. Redirects and frames are reported to the handler; **forms sent with POST are not** (WebViewClient reference), see the next row | TP-UNIT-08; TP-SEC-02 (links and redirects) | "Webviews – Unsafe URI Loading", "Intent redirection" |
| Cleartext `http` | Refused by the policy, typed addresses upgraded to https. The app's network security configuration (`cleartextTrafficPermitted="false"`, system certificate authorities only) also makes WebView's network stack refuse cleartext, including form POSTs the policy cannot see (Chromium enforces it for apps targeting Android 8.0 or later, ADR-030) | TP-SEC-02 (`aFormPostToCleartextNeverLeaves`), TP-SEC-05, TP-SEC-09; manifest audit (TP-PRIV-01) | "Cleartext communications" |
| `onReceivedSslError` | `handler.cancel()`; **never `proceed()`** (the source audit fails on it). A notice names the problem: the date (WebView reports expired and not-yet-valid certificates as one `SSL_DATE_INVALID` error), another site's certificate, or an untrusted one. The notice comes from this callback, because WebView may report no main-frame error afterwards | TP-SEC-01 | "Unsafe X509TrustManager" / "Unsafe HostnameVerifier" |
| Mixed content | `MIXED_CONTENT_NEVER_ALLOW` | TP-INST-06; TP-SEC-05 (no request reaches the cleartext server) | Downgrade attacks |
| Safe Browsing | **Off unless the user turns it on** in Settings (ADR-032); then `WebViewCompat.startSafeBrowsing` once; on `onSafeBrowsingHit`, `backToSafety(false)`: no report | TP-INST-06; TP-SEC-07 with WebView's built-in test address | Phishing and malware |
| Renderer crash or kill | `onRenderProcessGone`: the tab destroys its WebView, makes a new one and explains; `detail.didCrash()` tells a crash from a kill; Reload opens the page again, from the notice or, once that is closed, from the menu. A list of the page's links that is open then closes, so that it does not hide the notice (Phase 8) | TP-SEC-08 (`chrome://crash`, `chrome://kill`; skipped where WebView runs pages in the app's process), TP-INST-09 | Denial of service, app crash |
| Multiple windows | `setSupportMultipleWindows(false)`, `javaScriptCanOpenWindowsAutomatically` false: a new-window link opens in the same tab | TP-INST-06; TP-SEC-09 | Pop-ups |
| Web permission requests (camera, microphone and others) | `onPermissionRequest` → `deny()`, with a notice | TP-SEC-06 | Privacy |
| Geolocation | `setGeolocationEnabled(false)`; the prompt is answered "deny, do not remember", with a notice | TP-SEC-06 | Privacy |
| Downloads, file chooser | Downloads refused with a notice; the file chooser is answered with no file, with a notice | TP-SEC-09, TP-SEC-06 | "Unsafe Download Manager"; usability |
| JavaScript dialogs | Shown in EyeAccess's own gaze dialog; at most 3 per page, then refused with a notice | TP-INST-09 from Phase 8 (read whole and answered); the limit of 3 is not tested | Usability; dialog loops |
| Third-party cookies | Off (`CookieManager.setAcceptThirdPartyCookies(view, false)`) | TP-INST-06 | Tracking |
| Enterprise authentication app links | Off (`WebSettingsCompat`), so WebView never opens an authentication app | TP-INST-06 | Leaving the app |
| WebView Media Integrity API | Disabled for every site (`WebSettingsCompat.setWebViewMediaIntegrityApiStatus`, where WebView supports it), so pages cannot ask for integrity tokens that can name the app. Found in CI run 48714409984: WebView 133 on API 36 gives pages a `window.android` object, which the bridge check (TP-SEC-03) reported | TP-INST-06, TP-SEC-03 | Privacy |
| Autofill | Page fields marked not important for autofill; Android does not guarantee that services obey | TP-INST-06 | Privacy |
| History and session | Back and forward list in memory only; no saved history, no session restore (ADR-031). "Clear browsing data" closes the tabs and clears cookies, the cache and site storage; Delete all data does the same and also deletes bookmarks | TP-INST-07 (`BrowsingDataTest`); TP-PRIV-06 (typed canary) | Privacy |
| Recent-apps overview | `setRecentsScreenshotEnabled(false)` from Android 13 (ADR-033) | Device | Privacy |
| Diagnostics | The About screen shows the WebView package and version (`WebViewCompat.getCurrentWebViewPackage`) | Device | Support |

---

## 12. Accessibility and alternative input (module G)

**Works with Android's own accessibility services:**

- Every gaze target is also a normal Compose control with a semantic label.
- EyeAccess can therefore be operated with **TalkBack, Switch Access or Voice Access**.
- This lets caregivers help, gives a route through the first-run paradox (feasibility report §5.2), and lets users with hardware switches use EyeAccess through Switch Access with no extra code.

**Visual design:**

- High-contrast theme; large type that respects the system font scale.
- No information conveyed by colour alone.
- A reduced-motion option.
- Clear, unambiguous tracking-state indicators.

**As built in Phase 1 (`:core:ui`):**

- **Four colour schemes:** high contrast (the default) and standard, each in light and dark. The dark variants follow the system setting.
- **Contrast.** The ratios below were computed with the WCAG 2.x relative-luminance formula from the colour values in `Theme.kt`. WCAG 2.x asks for 4.5:1 for normal text (7:1 at level AAA) and 3:1 for the parts of controls that identify them (success criterion 1.4.11).

  | Pair | Use | HC light | Standard light | HC dark | Standard dark |
  |---|---|---:|---:|---:|---:|
  | `onPrimary` on `primary` | Label of a filled button | 13.0:1 | 9.6:1 | 16.1:1 | 7.7:1 |
  | `onSurface` on `surface` | Body text | 21.0:1 | 16.4:1 | 21.0:1 | 14.4:1 |
  | `onPrimaryContainer` on `primaryContainer` | Text of a selected option or an "on" switch row | 13.3:1 | 13.3:1 | 13.1:1 | 7.2:1 |
  | `onSurfaceVariant` on `surfaceVariant` | Secondary text | 16.2:1 | 7.2:1 | 15.2:1 | 5.5:1 |
  | `outline` on `surface` | Control borders (non-text) | 21.0:1 | 4.3:1 | 21.0:1 | 7.4:1 |
  | `primary` on `surface` | Dwell progress line on an outlined button; the two colours of the pointer and of the scanning highlight (non-text) | 13.0:1 | 9.2:1 | 16.1:1 | 10.9:1 |
  | `primary` on `primaryContainer` | Dwell progress line on a selected row (non-text) | 10.1:1 | 7.4:1 | 10.0:1 | 5.5:1 |
  | `outline` on `primaryContainer` | Border of a selected row (non-text) | 16.3:1 | 3.5:1 | 13.1:1 | 3.7:1 |

  The fill of a selected row alone is not enough to show its state: against the surface it reaches only 1.2:1 to 2.0:1. The state is therefore also shown by:
  - the radio button or switch;
  - a border twice as thick;
  - bold text (options) or the visible words "On" and "Off" (switches).

  Computed ratios are not a substitute for checking with users and on real screens. From Phase 6 the Accessibility Test Framework checks contrast on the emulators (below); checks on real screens are device procedure D-11. In Phase 8 the blue of the standard light scheme became darker (`2459A8` to `1A4480`), for the next point.
- **Over web pages (Phase 8, ADR-052).** A page can have any colour, whatever the phone's mode. What EyeAccess draws over it therefore has two: the pointer (`GazePointer`) and the scanning highlight are a line in `primary` with a border in `surface`, and the frame of an area (`DwellButtonStyle.Frame`) is a line in `onSurface` with a band of `surface` under it. The two colours of each differ by at least 9:1 in all four schemes. Then one of them has 3:1 or more against any single colour, though not against every picture or pattern. Outlined buttons, such as *Pause*, have a ground of their own, so that a page's text does not mix with their words. `OverPagesTest` draws all of this over a white page, a black one and the hardest grey, in the four schemes, and counts the pixels that stand out (TP-A11Y-03).
- **Size.** The base target height is 64 dp, multiplied by the target-scale setting: 1.0, 1.25 (the default) or 1.5. All text sizes are in sp, so the system font scale applies on top.
- **Controls.** `DwellButton` (a Material `Button` or `OutlinedButton`), `DwellToggle` (`toggleable` with the switch role) and `DwellOption` (`selectable` with the radio-button role). TalkBack, Switch Access and Voice Access therefore see ordinary controls. Dwell progress is drawn as a line that runs around the inside of the control's outline; it is drawn only while a gaze source is active.
- **Back.** Every secondary screen has a large on-screen Back target, in addition to the system back gesture.
- **Scrolling (open design issue for Phase 3).** Each screen scrolls as a whole, including its Back target and heading, and keeps its scroll position when the user returns to it. Measured on the Pixel 2 test emulator (1080 × 1920 px at 420 dpi) at the default target scale, the Settings content is 3,275 px (about 1,250 dp) tall. The visible area is 1,794 px on API 36 and 1,731 px on API 28, so the screen scrolls by 1,481 px and 1,544 px respectively. These figures come from the semantics tree that a failing test printed in CI run 48228211826. In run 48197126047 the Settings heading existed but was off screen after a return from Privacy, because the screen had kept its scroll position. Touch, TalkBack and Switch Access users can scroll today. A gaze user cannot yet, so Phase 3 must add gaze-operable scrolling for app screens and keep Back reachable. One option is a fixed header, but it would take a large share of a phone screen in landscape. The choice is recorded in PROJECT_PLAN Phase 3.
- **The frame of the screens (Phase 3; Phase 8, ADR-008).** Since Phase 3, `EyeAccessScreen` keeps Back and the title above the content and Scroll up and Scroll down below it, so that every screen can be read and left by gaze. Since Phase 8 the content gets its room first. The title scrolls with the content where the content would otherwise have less than the height of two buttons, and always in a low window, where the scroll buttons stand beside the content. The content keeps one place in the composition in every form. The app's root tells the frame through `LocalPauseButtonShown` when the pause button lies over the top right corner; a title without Back above it then keeps to the left half.

**As built in Phase 6 (ADR-036 to ADR-042):**

Settings has a **Control methods** screen (`ControlSettingsScreen` in `:feature:settings`) with two independent choices: what moves the pointer (eye gaze, the default, or head control) and how a target is selected (dwell, the default, or scanning). It also holds the gesture switch, drift correction, rest reminders and Quick answers; speech and the language are on the Settings screen itself. The pointer never switches to a method that cannot work yet: choosing head control before its centre is set opens the head-control setup, and choosing eye gaze without a calibration for the current orientation keeps head control and offers calibration. Every Phase 6 mode starts off, so a new installation still uses dwell with eye gaze (ADR-007). Blinking is never a default: closing both eyes for at least 0.8 seconds exists only as one of the opt-in gestures of the scanning switch (ADR-040).

- **Scanning (ADR-036).**
  - `ScanningController` (`:core:engine`, pure) steps through the same visible targets that dwell uses, in reading order: one at a time with 6 targets or fewer, otherwise rows and then the items of the selected row.
  - `GazeInteractionController` and `InteractionHost` (`:core:ui`) drive it from the pointer's samples, `ScanHighlight` draws the highlight, and `ScreensWithSelectBar` puts the full-width **Select** bar below every screen or, in a low window, at its left (Phase 8).
  - Scanning keeps time with camera frames, so it runs only while eye control is on and a pointer is ready (an eye-gaze calibration or a captured head centre), and not while a calibration shows its targets. Android's Camera Switches cannot share the front camera with EyeAccess (feasibility report §4.4), which is why EyeAccess scans with its own camera session.
  - The highlighted row or item is selected by dwelling on or tapping the Select bar, by Space, Enter or numeric-keypad Enter from a keyboard or switch interface (`MainActivity.dispatchKeyEvent`, only while scanning runs), or by the optional facial gesture.
  - In scanning mode only targets with `TargetRole.SWITCH`, the Select bar and the pause control, respond to dwell, so two selection methods never compete.
  - While eye control is paused, the bar reads **Paused** and does nothing, and the gesture is ignored: only Resume reacts (ADR-023).
- **Head control (ADR-037).**
  - `HeadCentreCapture` takes the median of 2 seconds of head angles as the neutral pose, and asks the person to keep still when the angles' standard deviation exceeds 2 degrees on either axis. Only the two angles are stored, with the settings; head control needs no calibration profile.
  - `HeadPointer` maps the angles to the screen: a turn of the chosen range (15 degrees by default; 10 to 30) reaches the screen's edge. The point is filtered with the gaze pointer's One Euro settings.
  - The Head control screen (`HeadControlScreen` in `:feature:calibration`) captures the centre. When it turns head control on for the first time, the person must select **Keep head control** within 20 seconds, or within 12 scanning steps when that is longer; otherwise, or if they leave the screen, the pointer goes back to eye gaze. A person who cannot use head control is therefore not left without a pointer.
  - Sizes that come from the eye-gaze calibration apply to the eye pointer only (`gazePitchCm()` in `AppNavigation`). With head control the selection test offers its two fixed grids but not the calibration-sized one, and the keyboard and the typing test use the smallest key pitch, 1.2 cm; the typing test and *Try the keyboard* say why.
- **Drift correction (ADR-038).** `DriftCorrector` (pure) moves an offset of the eye pointer 20% of the way towards the error of each dwell selection, within limits, in memory only. It is off by default and labelled experimental until TP-REPLAY-01 runs on recorded traces.
- **Rest reminders (ADR-039).** `RestReminder` (pure) counts active control time; `RestReminderBanner` (`:app`) shows a banner with **OK** for 20 seconds. Off by default; it never pauses or blocks anything. The scanning highlight and the pointer are drawn after everything else, also after this banner (Phase 8).
- **Facial-gesture switch (ADR-040).** `FacialGestureSwitch` (pure) reads a few blendshape scores from each frame (`GazeFrame.blendshapes`, memory only). It works only in scanning mode. The Gesture switch screen (`GestureSwitchScreen`) has a **Try it** part: it shows the live strength of the chosen gesture, the level at which it selects, and how often it was detected. While that screen is open, the gesture selects nothing.
- **Quick answers, the pursuit panel (ADR-040).** `PursuitDetector` (pure) correlates the iris position with the paths of Yes, No, Help and Recalibrate as they move round one circle (`QuickAnswersScreen`). No calibration is needed. Every answer also works by dwell and by touch; with reduced motion on, the answers stand still and pursuits are off. Help calls no one, and the help text above the answers begins with that note, which stays whole in every type size. All of the help can be read before the first answer, because it has the answer's place until then and takes smaller type where it must; after an answer only the sentences stay that are whole above it (`TitleAndHelp`). In Phase 8 the answers became larger, and in a wide panel wider than high (`PursuitPanelLayout`, pure), so that their words fit on small phones.
- **Speech (ADR-041).** `SpeechSession` (`:core:engine`, pure) implements the `SpeechOutput` port. It uses only an installed voice for the text's language that needs no network (`VoiceChoice`), opens a new connection when the engine no longer takes a text, and reads the voices again whenever the app comes back to the front. `AndroidSpeechEngine` (`:app`) is one such connection, over the system's `TextToSpeech`. `SpeakButton` (`:core:ui`) appears in the keyboard (never for password fields) and in the browser's links list; Quick answers speaks what is chosen. Without a voice or an engine they say so, the keyboard in a few words, and *Settings* says what can be done. Off by default.
- **Language (ADR-042).** On Android 13 and later, Settings offers the phone's language, English or Ελληνικά through `LocaleManager` (`AppLanguage` in `:app`); Android keeps the choice. The build generates the locale configuration and keeps only English and Greek resources (`localeFilters`).

**Automated accessibility checks (TEST_PLAN TP-A11Y-01).** From Phase 6, `AccessibilityChecksTest` runs the Accessibility Test Framework checks, the checks behind Accessibility Scanner, on every screen the emulators reach, on API 34 and later. Errors fail the test; warnings are written to the test log. In CI run 50335351434 the only error was the empty answer display of Quick answers, now labelled "Chosen answer: none yet". In run 50596638915, on the final Phase 6 code, the framework reported no error on any of the 14 screens it checked, on the API 36 emulator and on the 16 KB emulator. The warnings, the same in both runs, were all low contrast of controls that were disabled at that moment: the Scroll up button at the top of a screen, a calibration button and four browser toolbar buttons with no page open (2.41:1 to 2.49:1). WCAG 2.x sets no contrast requirement for the text of an inactive user interface component (success criterion 1.4.3) and exempts inactive components from non-text contrast (1.4.11), so they are recorded, not changed. The manual checks with TalkBack, Switch Access, Voice Access and Accessibility Scanner are procedures D-11 and D-12 (`docs/DEVICE_TESTS.md`).

From Phase 8 the test visits every screen in all four colour schemes, and too little contrast fails it, except of controls that are inactive and of texts of which only a part is on the screen (ADR-043, ADR-052).

**Text-to-speech engines.** Greek voice availability varies by device and engine (D-13 checks it). The emulators have no offline voice, so the release check brings an engine of its own (`TestSpeechEngine` in `:releasecheck`), which writes down what it is asked to speak (TP-INST-18).

**Localisation:** English and Greek UI strings from Phase 1. Formatting is locale-aware.

---

## 13. Privacy and security architecture (module H)

### 13.1 Data inventory

| Data | Where | Kept for | Leaves the device? | User control |
|---|---|---|---|---|
| Camera frames | Memory, `:core:tracking` | One analysis cycle | **Never** | Turn eye control off (Settings, ADR-022); leave the app; revoke the camera permission. Pausing stops selections, not the camera. |
| Camera preview | Screen only | While the Camera setup screen or the calibration intro is shown | **Never** | Leave the screen |
| Light measurement (a 16 × 12 grid of mean brightness values) | Memory, `:core:tracking` | Until the frame's face result arrives | **Never** | n/a |
| Landmarks, features, gaze samples | Memory, engine and UI | Milliseconds (latest value only) | **Never** | n/a |
| Calibration profile (parameters and summary metrics) | DataStore, app-private | Until recalibration or deletion | No | Recalibrate; delete all data |
| Settings | DataStore | Until changed or deleted | No | Settings screen; delete all data |
| Bookmarks (title, URL) | DataStore | Until removed | No | Remove; delete all data |
| Typed text | Memory: the keyboard while it is open, then the requesting screen's field (Phase 4: the practice screen, which clears its texts when it closes); from Phase 5 the page or address bar | Until the requesting screen closes | Phase 4: **never**. From Phase 5, only to the website the user is typing into | Cancel; Clear; password masking and `FLAG_SECURE` |
| Typing-test measures (counts and times per phrase) | Memory, typing test screen | Until the results screen closes | **Never** | Leave the screen |
| Web cookies, cache, web storage | WebView's app-private data directory | Until cleared | To the websites themselves | "Clear browsing data"; delete all data |
| What a browser sends to websites: requests, the internet address, the phone's model and Android version, and the app's identifier in the header `X-Requested-With` (ADR-051) | Sent by Android System WebView | EyeAccess saves no list of visited pages | To the websites that the user opens, and to the servers that their pages load things from | The user chooses the pages. The header cannot be turned off without breaking pages (ADR-051) |
| Web addresses for Google Safe Browsing | Sent by Android System WebView, only when Safe Browsing is on | Not by EyeAccess | To Google | Off (the default) |
| Performance counters (fps, latency, data loss, thermal status, battery level) | Memory | Session | **Never** | Tester panel on the Camera setup screen (numbers only) |
| Selection-test results (counts and times) | Memory, selection test screen | Until the results screen closes | **Never** | Leave the screen |
| Head-control neutral pose (two angles) | DataStore, with the settings (Phase 6) | Until it is captured again or data is deleted | No | Head control screen; delete all data |
| Head angles and the scores of a few blendshape categories | Memory, engine and UI (Phase 6) | The current frame | **Never** | n/a |
| Drift-correction offset (two numbers) | Memory, `FaceGazeTracker` (Phase 6) | Until the profile, the pointer mode or the screen changes, or the process ends | **Never** | Drift correction off (the default) |
| Scanning position, gesture-switch state, rest-reminder counters | Memory (Phase 6) | Session | **Never** | n/a |
| Text that is spoken | Passed to the system's text-to-speech engine (Phase 6) | While it is spoken; EyeAccess keeps no copy | To the speech engine, another app on the device. EyeAccess uses only voices that need no network, but cannot check what the engine does with the text (ADR-041) | Speech off (the default) |
| In-app interface language | Kept by Android (`LocaleManager`), not by EyeAccess (Phase 6) | Until changed; delete all data resets it | No | Settings, Language; Android's App languages page |
| Crash and performance reports of Android (Phase 8, only if the app is installed from Google Play) | Android and Google Play, not EyeAccess | Google decides | To Google, and from there to the developer, if the user has agreed in Android to share usage and diagnostics data. EyeAccess writes no picture, typed text or web address into its error messages | Android's own setting |
| Text that Android's Content Capture could read from the screen (Phase 8) | Android | n/a | EyeAccess turns the feature off for its activity on Android 10 and later (ADR-048) | n/a |
| System pointer consent (one yes or no; Phase 7 `spike` build only) | App-private preferences of the spike build | Until withdrawn on the explanation screen; Delete all data does not clear it (ADR-046) | No | Withdraw consent |
| Text typed with the keyboard spike (Phase 7, an app of its own) | Memory, the keyboard spike's process | Until Done sends it to the other app's field, or Cancel drops it | Into the other app's field only; the spike has no network permission | Cancel; Hide keyboard |
| Text that Android passes with a field to the keyboard spike (`EditorInfo`'s initial surrounding text, API 30 and later) | Memory, in Android's `EditorInfo` object in the keyboard spike's process | While the field is being typed in | No: the spike never reads it, which TP-PRIV-05 checks (ADR-047) | n/a |

### 13.2 Controls

- **No analytics, crash-reporting or advertising SDKs** (R-6; ADR-015).
- **Logging policy:**
  - A small logging facade accepts only constant message keys and numbers.
  - Free text, URLs and typed characters cannot be logged.
  - Release builds strip debug logging.
  - As built in Phases 1 and 2, production code does not log at all: the source audit (TP-PRIV-05) rejects `android.util.Log` and `println`. The facade will be written when a log is first needed.
- **Manifest** (as built in Phase 1, and checked in CI by TP-PRIV-01):
  - `android:allowBackup="false"`.
  - **Data-extraction rules** (`res/xml/data_extraction_rules.xml`) exclude every domain from both `cloud-backup` and `device-transfer`. This is needed because, for apps that target Android 12 or higher, `allowBackup="false"` turns off cloud backup but **not** device-to-device transfer, and a missing section leaves that mode fully enabled (verified in the Auto Backup guide). `fullBackupContent` excludes everything for Android 11 and lower.
  - **Cross-platform transfer (Android 16 QPR2 and later; open item).** A `<cross-platform-transfer platform="ios">` section must name the counterpart iOS app (`bundleId`, `teamId`). EyeAccess has no iOS app, so it declares none. The guide says that a backup mode with no rules is fully enabled. Whether that applies to cross-platform transfer when no counterpart app is declared is **not stated**. It is to be tested on an Android 16 QPR2 device before bookmarks are stored (Phase 5; TEST_PLAN TP-PRIV-07).
  - Exported components: the launcher activity, plus `androidx.profileinstaller.ProfileInstallReceiver`, which a library adds. That receiver is protected by `android.permission.DUMP`, which third-party apps cannot hold (TP-PRIV-01 justification).
  - **Permissions.** `android.permission.CAMERA` (since Phase 2) is the only runtime permission. It is requested on the Camera setup screen, after an explanation, and the camera hardware features are declared as not required. The other is `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, declared by AndroidX Core at signature level. `android.permission.INTERNET` came with the browser in Phase 5 (§11). There are no storage, location, microphone or contacts permissions and no special access in any phase. On Android 17 the installed app also holds `ACCESS_LOCAL_NETWORK`, which Android grants by itself while the app targets an API below 37 (ADR-004).
  - Cleartext traffic disabled; only the system's certificate authorities are trusted (ADR-032).
  - **Package visibility (Phase 6).** One `<queries>` entry, for the `android.intent.action.TTS_SERVICE` action, lets Android 11 and later show EyeAccess the text-to-speech engines for the optional speech (ADR-041). TP-PRIV-01 allows no other query.
- **`FLAG_SECURE`** during password entry (§10).
- **Delete all data:** clears DataStore files, WebView cookies, cache and web storage, then restarts onboarding. From Phase 6 it also sets the in-app language back to the phone's language, last, because that change recreates the activity (ADR-042).
- **Content Capture off (Phase 8, ADR-048).** Android's service that reads the text on screens for AI features is turned off when the activity starts. This works only while the app targets API 36.
- **No picture of the app in the recent-apps view** on Android 13 and later (ADR-033).
- **The release build is audited, not only the debug build (Phase 8):** its merged manifest (TP-PRIV-01), its libraries and the native code in them (TP-PRIV-02), its files, log and network traffic while it runs (TP-PRIV-03 and TP-PRIV-04), and what a website receives from it (TP-PRIV-08).
- **Privacy policy (Phase 8, ADR-051).** The texts in the app are the only source. The web pages in `docs/privacy-policy/` are made from them, and CI fails if they differ. Every row of §13.1 that concerns the user must agree with the policy and with [PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md).
- **Optional cloud features:** none are planned. Any future one must be off by default and need informed consent (ADR-015).

### 13.3 Threat model (summary)

| Threat | Example | Mitigation |
|---|---|---|
| Malicious web page | Tries to reach app code, local files or other apps | No JS bridge; file and content access off; scheme allowlist; Safe Browsing; untrusted parsing of script results |
| "Gaze-jacking" | Page content moves under the cursor to capture a dwell | Dwell progress resets when the resolved element changes; zoom-to-select confirms dense targets |
| Network attacker | TLS interception, downgrade | Certificate errors are always cancelled; no cleartext; mixed content never allowed. Certificate transparency, which Android 17 turns on for apps that target API 37, concerns the platform's own connections; EyeAccess makes none, and WebView checks certificates itself (ADR-004) |
| Other apps on the device | Screen recording; launching exported components | `FLAG_SECURE` for passwords; one exported activity; Phase 7 services protected by system bind permissions |
| Lost or stolen device | Reading app data | Minimal data; no images or typed text stored; backup disabled |
| Supply chain | Malicious or vulnerable dependency | Small dependency set; pinned versions in the version catalog; every library of the release build must be known, with its licence (TP-PRIV-02, TP-REL-04); the Gradle distribution, the wrapper, the face model, the word lists and bundletool are checked against pinned SHA-256 values. **Not done:** Gradle's dependency verification, which would pin the libraries' checksums too. Its list must be made by a build that can reach every repository, and reviewed by someone. Recommended before an open release |
| Over-reliance | Using EyeAccess as the only communication or emergency channel | Explicit warnings in onboarding and the README; never presented as AAC or an emergency channel (risk R11) |

---

## 14. Persistence (`:core:data`)

**Stores:**

- **Three DataStore stores:** settings, calibration profiles and bookmarks.
- **Serialisation:** each is a JSON document using kotlinx.serialization.
- **Schema:** each document has a `schemaVersion` field. Migrations are pure functions with unit tests.

**Corruption:**

- A corruption handler replaces a damaged store with defaults.
- The user is told that settings were reset.

**Why not Room:**

- There are no relational queries.
- There is no persisted history (ADR-012).

**As built in Phase 1 (settings only):**

- One DataStore file, `settings.json`, in the app's private DataStore directory. It is created through `DataStoreFactory` with `SettingsSerializer`.
- `SettingsDocument` holds exactly seven fields, including `"schemaVersion": 1`. Unknown keys are ignored; out-of-range values are clamped.
- A damaged file is replaced with defaults by a `ReplaceFileCorruptionHandler`. The defaults carry `settingsWereReset = true`, so the home screen tells the user, who acknowledges the notice.
- The corruption exception's message contains no file content (unit-tested).
- **Delete all data** (`LocalDataEraser`) restores the default settings and returns to onboarding. Later phases add calibration, bookmarks and WebView data to the same eraser.

---

## 15. Failure handling and degraded modes

| Condition | Detection | Behaviour |
|---|---|---|
| Camera permission denied | Permission result | Explain why the camera is needed, with caregiver instructions. The app stays operable through Switch Access or TalkBack. |
| Camera in use by another app (for example Camera Switches) | CameraX error state | A message names the likely cause. Retry on resume. |
| No face, or face lost | Landmark result empty; low presence | Selections suspended; banner shown; automatic resume when the face is stable |
| Poor lighting | Brightness and landmark confidence heuristics | Warning; Low Light Boost where supported |
| Low tracking quality | Data loss or jitter above thresholds | Suggest repositioning, recalibration or larger targets |
| Thermal status high | Thermal listener (API 29+) | Lower the frame rate; warn; suggest a break |
| GPU delegate fails (since Phase 8 it runs only when a tester chooses it) | Landmarker creation error, or an error while it runs | Fall back to the CPU delegate |
| Device rotated | Configuration change | Switch to that orientation's profile, or ask for calibration. **Phase 3:** the switch is built; with no profile for the new orientation, gaze control turns off (no cursor, camera off) and nothing asks for calibration yet. For mounted use, lock the screen rotation. **Phase 8:** a half-typed text is kept (ADR-027); a phone that is flipped straight from one landscape side to the other, for which Android need not rebuild the screen, gets that side's calibration and an upright camera picture (ADR-006) |
| WebView renderer gone | `onRenderProcessGone` | Recreate the tab; show a message |
| WebView provider unavailable | WebView creation fails | Explain; the browser is disabled; the other features keep working |
| DataStore corrupted | Corruption handler | Reset to defaults; tell the user |

---

## 16. Build configuration and folder structure

**Build toolchain (ADR-005):**

| Item | Setting |
|---|---|
| Gradle wrapper | 9.6.0, with `distributionSha256Sum` pinned, so the wrapper rejects a modified distribution. The wrapper JAR was generated with Gradle 8.14.3, the only Gradle in the research container. Its SHA-256 equals the published checksum for that version, and CI checks it before every build. Regenerating it with `./gradlew wrapper` on 9.6.0 is optional housekeeping. It needs a machine that can download Gradle, such as a local Android Studio build, and the CI checksum must then be updated in the same change. |
| Android Gradle Plugin | 9.5.3 |
| JDK | 17 |
| Kotlin | Built-in Kotlin (no `org.jetbrains.kotlin.android` plugin). KGP pinned to **2.4.21** by declaring `org.jetbrains.kotlin.jvm`, `org.jetbrains.kotlin.plugin.compose` and `org.jetbrains.kotlin.plugin.serialization` at 2.4.21 (with `apply false`) in the top-level `plugins {}` block. The built-in Kotlin guide states that Gradle then aligns KGP to that version (verified). |
| JVM target | Android modules: `compileOptions` source and target compatibility 17; with built-in Kotlin, `jvmTarget` follows `targetCompatibility` (verified). JVM modules (`:core:model`, `:core:engine`): `java { sourceCompatibility/targetCompatibility = 17 }` and `kotlin { compilerOptions { jvmTarget = JVM_17 } }`. **No Gradle toolchains**, so the build needs no JDK download: it runs on the JDK 17 that starts Gradle. |
| SDK levels | compileSdk **37.1** (`compileSdk { version = release(37) { minorApiLevel = 1 } }`, required by Compose 1.13; ADR-004), targetSdk 36, minSdk 28 |
| Annotation processing | None: no kapt, no KSP in the MVP |
| Source folders | `src/main/kotlin` in the JVM modules; `src/main/java` (holding Kotlin files) in the Android modules, the AGP default |
| Lint | `abortOnError = true`; `:app` uses `checkDependencies = true`, so its lint run covers the library modules. The JVM modules apply the standalone `com.android.lint` plugin so that lint analyses them too (added after the Phase 1 CI log showed lint skipping them). |
| Gradle properties | `org.gradle.jvmargs=-Xmx4g`, parallel builds, official Kotlin code style. No configuration cache yet. |
| Instrumented tests | Gradle-managed devices `api28` and `api36` in `:app` and `:core:ui`: a Pixel 2 hardware profile with Google APIs images. Set with `sdkVersion`, because `apiLevel` is deprecated in the AGP DSL reference, and with an explicit `testedAbi`: `x86` for API 28 and `x86_64` for API 36. AGP 10 changes the default tested ABI to `arm64-v8a`. On an x86_64 host the API 28 device uses the 32-bit image, because `require64Bit` defaults to false. The Compose tests use the v2 test rules (`androidx.compose.ui.test.junit4.v2`), which run composition on a `StandardTestDispatcher`. The v1 rules are deprecated. |

**Packaging:**

- **An Android App Bundle for release** (Phase 8, ADR-049). Google Play makes the APKs for each phone from it. Both languages are in every download, because the app has its own language setting. The build output is unsigned: only the owner signs it ([RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) §5).
- **Processor types:** `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`, all that MediaPipe ships. A phone downloads only its own: between 12.9 MB (`armeabi-v7a`) and 15.9 MB (`x86`), 14.1 MB for `arm64-v8a` (bundletool's estimate, CI run 51413585631).
- **R8 and resource shrinking in release builds.** MediaPipe, Flogger and protobuf-javalite ship no R8 rules, and without them the face model could not start in the release build. `core/tracking/consumer-rules.pro` has the rules and explains each one (ADR-049). Because building a release does not show such a fault, every CI run also runs it (TP-REL-03).
- **The publisher's data** (application ID, developer's name, privacy contact, address of the policy) is in `config/publisher.json`. The build, the Privacy policy screen and the web pages read it from there (ADR-051). `scripts/release_readiness.py --strict` fails while a decision is missing.
- **16 KB alignment check** on every release build (Phase 2 gate; ADR-006), and since Phase 8 on the App Bundle (`PAGE_ALIGNMENT_16K`) and on the APKs made from it. The Phase 1 APK already contains two native libraries from AndroidX, `libandroidx.graphics.path.so` (Compose graphics) and `libdatastore_shared_counter.so` (DataStore). The check covers them as well as MediaPipe's. The CI log notes that AGP packages them unstripped, because no NDK is installed; this affects size only.

**Folder structure:**

```
eyeaccess/
├── README.md
├── PROJECT_PLAN.md
├── ARCHITECTURE.md
├── DECISIONS.md
├── TEST_PLAN.md
├── docs/                          (feasibility report, device and pilot procedures; Phase 8:
│                                   RELEASE_GUIDE.md, PLAY_DECLARATIONS.md, THIRD_PARTY.md,
│                                   privacy-policy/, store-listing/)
├── settings.gradle.kts            (Phase 1)
├── build.gradle.kts               (Phase 1)
├── gradle.properties              (Phase 1)
├── gradlew, gradlew.bat           (Phase 1)
├── build-logic/                   (Phase 2: build plugins of the project, §3.1)
├── config/                        (Phase 1: manifest-audit.json, dependency-denylist.txt;
│                                   Phase 8: native-audit.json, publisher.json)
├── scripts/                       (Phase 1: audit_manifest.py, audit_dependencies.py,
│                                   audit_sources.py, annotate_results.py; Phase 7:
│                                   camera_probe.py; Phase 8: release_check.py,
│                                   android_device.py, face_picture.py, check_bundle.py,
│                                   audit_native.py, network_capture.py,
│                                   third_party_notices.py, privacy_policy.py,
│                                   release_readiness.py, store_graphics.js)
├── gradle/
│   ├── libs.versions.toml         (Phase 1)
│   └── wrapper/                   (Phase 1)
├── app/                           (Phase 1)
├── core/
│   ├── model/                     (Phase 1, JVM)
│   ├── engine/                    (Phase 1, JVM)
│   ├── data/                      (Phase 1)
│   ├── ui/                        (Phase 1)
│   └── tracking/                  (Phase 2)
├── feature/
│   ├── settings/                  (Phase 1)
│   ├── calibration/               (Phase 3)
│   ├── keyboard/                  (Phase 4)
│   └── browser/                   (Phase 5)
├── releasecheck/                  (Phase 8: tests of the release build, never part of the app)
└── spike/                         (Phase 7 decision spikes; never in the debug or release app)
    ├── pointer/                   (Spike A, used only by :app's `spike` build)
    ├── keyboard/                  (Spike B, an app of its own)
    └── cameraprobe/               (the TP-SPIKE-04 test fixture, never published)
```

**Continuous integration (ADR-017).** `.github/workflows/eyeaccess-android.yml`, at the repository root, builds `eyeaccess/` on every push that touches it. The build job runs the Gate G1 command with `--continue`, turns compiler diagnostics, test results and lint findings into GitHub annotations, runs the privacy audits and builds the release version, and uploads the reports. Since Phase 8 the release build is required and has checks of its own (below). The instrumented job runs the Compose and navigation tests on Gradle-managed API 28 and API 36 emulators, with `--continue`, so that one module's failures do not hide another's results. Before that, it installs the API 28 system image and accepts that package's SDK licence, which the runner image had not accepted (ADR-017). It writes the full text of every failing test to the job log, because the session cannot download artifacts.

**CI for the release build (Phase 8, ADR-049).** The build job makes the App Bundle with R8 and checks its manifest, libraries, native code, notices, 16 KB alignment and contents. Then the job "Release build on …" runs on emulators with API 28, API 30, API 33, API 36, API 36 with 16 KB pages, and API 37. On each, `scripts/release_check.py`:

1. lets bundletool make the APKs that Google Play would make and installs them, signed with a key that exists only for this run;
2. checks the installed app: not debuggable, its version, its permissions, 16 KB alignment;
3. runs the `:releasecheck` tests, which operate the app in English and Greek and inspect every screen with the Accessibility Test Framework;
4. runs a camera session, on API 36 and API 37 with a still portrait in front of the emulator's camera, and compares the app's files before and after (TP-PRIV-03). On API 28 the emulator itself fails when an app starts the camera, so nothing can be measured there;
5. counts the packets that the app sends, and on API 36 records and analyses all traffic of a browsing session (TP-PRIV-04).

With `--serial` the script is meant to work on a connected phone too, where the checks that need root (4 and 5) are reported as not measured. So far it has run only on emulators.

**Code identity:**

- Kotlin packages use the root `eyeaccess.*`, for example `eyeaccess.core.engine.interaction`.
- The application ID is `io.github.xman70.browser`, the owner's decision (ADR-018). It differs from the Kotlin packages on purpose, and it is set in `config/publisher.json`. The spikes that are apps of their own (`:spike:keyboard`, `:spike:cameraprobe`) keep `com.example.eyeaccess.spike.*`, because they are never published.

---

## 17. Dependency matrix

**Status labels:**

- **verified**: the version was read in an official source in December 2026: the AndroidX versions table, release notes, the Kotlin documentation, or an official guide or sample. The source is named in the row.
- **resolved**: the coordinate resolved from Google Maven or Maven Central and was built in CI (Phase 1 and Phase 2 runs; TP-PRIV-02 checks every runtime module against the deny list).
- **pin in Pn**: to be chosen in phase n from official sources.

Lint's `NewerVersionAvailable` warnings are recorded in the notes column. A newer version is adopted only after its compatibility with the rest of the toolchain is verified.

| Dependency | Version | Used by | Phase | Status and notes |
|---|---|---|---|---|
| Android Gradle Plugin | 9.5.3 | build | 1 | verified (9.5.0 release notes; 9.5.3 patch listed); resolved |
| Gradle | 9.6.0 | build | 1 | verified (AGP 9.5 minimum and default); used in CI. Lint reports 9.9.3 as available; KGP 2.4.21 is documented up to Gradle 9.7.0, so it stays at 9.6.0 (ADR-005). |
| Kotlin Gradle plugin (`kotlin.jvm`, `plugin.compose`, `plugin.serialization`) | 2.4.21 | build | 1 | verified (Kotlin releases page); resolved. Lint reports 2.5.0; deliberately not adopted yet (ADR-005). |
| `com.android.lint` (standalone lint) | AGP version | `:core:model`, `:core:engine` | 1 | named by AGP's own build output; resolved in the Phase 1 closing CI run |
| `androidx.compose:compose-bom` | 2026.12.00 (UI 1.13.1, Material3 1.5.0) | `:app`, `:core:ui`, features | 1 | verified (BOM mapping); resolved. Requires compileSdk 37.1 (ADR-004). |
| `androidx.activity:activity-compose` | 1.13.0 | `:app`, `:feature:calibration` (permission request) | 1 | verified; resolved |
| `androidx.core:core` | 1.19.0 (transitive) | all Android modules | 1 | resolved; not declared directly. It adds a signature-level permission to the merged manifest (TP-PRIV-01). `core-ktx` 1.19.1 is verified but not needed yet. |
| `androidx.lifecycle:lifecycle-runtime-compose` | 2.11.1 | `:app`, `:core:tracking`, `:feature:calibration` | 1 | verified; resolved. `-viewmodel-compose` is not used in Phases 1 and 2. |
| `androidx.navigation3:navigation3-runtime`, `navigation3-ui` | 1.2.2 | `:app` | 1 | verified (release notes and API reference); resolved (ADR-019) |
| `androidx.datastore:datastore` | 1.3.0 | `:core:data` | 1 | verified; resolved |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.9.0 | `:core:data` | 1 | verified (the version in Google's DataStore guide, "JSON serialization" setup); resolved. Lint reports 1.13.0, the version that the Kotlin serialization guide pairs with Kotlin 2.5.0. Its compatibility with Kotlin 2.4.21 could not be checked, because the kotlinx.serialization release notes on GitHub were not reachable. The upgrade is therefore tied to the Kotlin 2.5 move (ADR-005). |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | 1.11.0 | `:core:model` and, transitively, all modules | 1 | verified (Kotlin coroutines guide); resolved |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.11.0 | `:core:tracking` | 2 | the same release as `-core`; resolved |
| `androidx.camera:camera-core`, `-camera2`, `-lifecycle`, `-compose` | 1.7.0 | `:core:tracking` | 2 | verified (CameraX release notes); resolved. `camera-compose` provides `CameraXViewfinder`, which shows the preview. |
| `com.google.mediapipe:tasks-vision` (and `tasks-core`, transitive) | 1.3.0 | `:core:tracking`; `:app` instrumented tests | 2 | verified (official sample; minSdk 28 in its manifest); resolved. Native libraries for arm64-v8a, armeabi-v7a, x86 and x86_64; every 64-bit library in the APK is 16 KB-aligned (TP-REL-02, checked in each CI run). Ships no R8 rules (§18). `com.google.android.datatransport` and `com.google.ai.edge.litertlm` are excluded, and the usage logger is replaced at build time (ADR-020). |
| Face Landmarker model asset (`face_landmarker.task`, float16, version 1) | 3,758,596 bytes; SHA-256 `64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff` | `:core:tracking` | 2 | verified. Downloaded from Google's public MediaPipe model storage (`storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/`). The storage listing shows this file, stored on 3 May 2023, with the same MD5 checksum as the `latest` alias, so version 1 is the current version. The Face Landmarker guide on ai.google.dev, which gives the model downloads, cannot be reached from the build session, so its link was not re-read in Phase 2. The hash was computed from that file and is pinned in `core/tracking/build.gradle.kts`, and the build fails on any mismatch. The bundle holds four stored entries: the face detector (229,746 bytes), the landmark model (2,553,590), the geometry metadata (19,376) and the blendshape model (955,312). Each model's card gives the Apache License 2.0: BlazeFace short range (Kartynnik and Ablavatski, 2021), Face Mesh V2 (Yan and Grishchenko, 2022) and Blendshape V2 (Grishchenko et al., 2022). The model is packed uncompressed in the APK (`noCompress`). |
| `androidx.webkit:webkit` | 1.18.0 | `:feature:browser` | 5 | verified |
| `androidx.profileinstaller:profileinstaller` | 1.4.0 (transitive) | `:app` | 1 (transitive) | resolved. Its exported receiver is protected by `android.permission.DUMP` (TP-PRIV-01). Not declared in Phase 8 either, because EyeAccess has no baseline profile of its own (ADR-049). |
| `androidx.benchmark:benchmark-macro-junit4` | none | not used | | A baseline profile may only be added if its effect can be measured, and that needs a physical device (ADR-049). The Phase 2 measurements come from the tracker's own counters (TEST_PLAN TP-PERF-01). |
| `androidx.test.uiautomator:uiautomator` | 2.4.1 | `:releasecheck` | 8 | verified (release notes and the UI Automator guide); resolved. It operates the installed release build from outside (ADR-049) |
| `junit:junit` | 4.13.2 | unit tests | 1 | verified (the AndroidX Test release notes move to JUnit 4.13.2); resolved |
| `androidx.test:core`, `androidx.test:runner`, `androidx.test.ext:junit`, `androidx.test.espresso:espresso-core` | 1.7.0, 1.7.0, 1.3.0, 3.7.0 | instrumented tests | 1 | verified (AndroidX Test release notes, "declaring dependencies" section); resolved by the instrumented job |
| `androidx.compose.ui:ui-test-junit4`, `ui-test-manifest` | From the BOM | instrumented UI tests (`:core:ui`, `:app`) | 1 | verified through the BOM; resolved by the instrumented job. The tests use the v2 rules (`createComposeRule`, `createEmptyComposeRule` in `androidx.compose.ui.test.junit4.v2`), following the Compose "v2 testing APIs" migration guide; `waitUntil`, `isDisplayed`, `printToString` and `isRoot` checked in the API reference. Under these rules a composition's effects run on a `StandardTestDispatcher`, whose queued work runs only when the test advances the clock (same guide), so the camera session runs on `Dispatchers.Main` (§3.4) |
| `androidx.compose.ui:ui-test-junit4-accessibility` | 1.13.1 | `:app` instrumented tests (TP-A11Y-01) | 6 | Named, with `enableAccessibilityChecks` and `tryPerformAccessibilityChecks`, by the Compose "Accessibility testing" guide (developer.android.com, updated 9 December 2026); the androidx-main build file of the artifact declares the Accessibility Test Framework 4.1.1. The artifact is not in the BOM mapping, so it is pinned to the version that BOM 2026.12.00 gives `ui-test-junit4`. Resolved and run in CI from run 50335351434. |
| `com.google.android.apps.common.testing.accessibility.framework:accessibility-test-framework` | 4.1.1 | `:releasecheck` | 8 | The version that `ui-test-junit4-accessibility` 1.13.1 uses (its build file); resolved. The checks of Accessibility Scanner, run on the release build (TP-REL-06) |
| `com.google.guava:guava` | 33.7.2-android | `:releasecheck` | 8 | Test only: its types are in the framework's API. The app itself contains 33.2.1-jre, through MediaPipe |
| `org.jsoup:jsoup` | 1.23.1 | `:releasecheck` | 8 | Test only: the framework needs it at run time |
| bundletool | 1.18.3; SHA-256 `a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29` | CI | 8 | Google's own release on GitHub. The hash was computed from that file and is pinned in the workflow. It makes the APKs that Google Play would make, and reads the App Bundle |

**Not used, by decision:**

- Hilt or Dagger: needs annotation processing (ADR-013).
- Room: no relational data (ADR-012).
- Firebase or any analytics or crash SDK (ADR-015).
- Third-party browser engines (ADR-009).
- OpenCV (feasibility report §4.1).

---

## 18. APIs to verify before use

| API or fact | Intended use | Phase | How to verify |
|---|---|---|---|
| `ImageAnalysis` keep-only-latest back-pressure constant | Back-pressure | 2 | **Done in Phase 2**: `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` (CameraX API reference), used in `CameraFaceTracker` |
| `ImageInfo.getRotationDegrees()` and `ImageProcessingOptions` rotation setter | Orientation | 2 | **Done in Phase 2**: `getRotationDegrees()` is used; `ImageProcessingOptions.Builder.setRotationDegrees(int)` exists in 1.3.0 (class signatures printed by the dependency-facts job), but Phase 2 rotates the bitmap instead (§3.4) |
| `FaceLandmarker.close()` (through `BaseVisionTaskApi`) | Release native resources | 2 | **Done in Phase 2**: `BaseVisionTaskApi` implements `AutoCloseable` with `close()` (class signatures, dependency-facts job). The tracker closes the model when a session ends or the delegate changes. |
| Iris centre indices 468 and 473; eye-corner and lid indices; left/right convention | Features | 2 | **Done in Phase 3 from source (MediaPipe v1.3.0):** in the Tasks API, LEFT and RIGHT are the person's own sides (derived from the canonical face model, whose right-eye contour lies at negative x, and the pose, which is a proper rotation); 468 and 473 are the iris centres and 469–472 and 474–477 the edge points; lid pairs (160, 144), (159, 145), (158, 153) and (387, 373), (386, 374), (385, 380) share x in the canonical model. Device check D-3 now only confirms. |
| Blendshape category names (e.g. eye blink) | Blink gate, scanning switch | 2 | **Done in Phase 2**: the metadata of `face_blendshapes.tflite` in the pinned model lists 52 categories, including `_neutral`, `eyeBlinkLeft`, `eyeBlinkRight`, the `eyeLook…`, `eyeSquint…` and `eyeWide…` categories, and brow, cheek, jaw, mouth and nose categories (52 coefficients, as the Blendshape V2 model card states; Grishchenko et al., 2022). Which are reliable enough for a blink gate is a Phase 3 and Phase 6 question. |
| Facial transformation matrix layout and units | Head pose, distance | 3 | **Done in Phase 3 from source (MediaPipe v1.3.0):** a flat **column-major** 4 × 4 array (`FaceLandmarkerResult` Javadoc; Eigen storage copied in order) mapping the canonical face model to camera space **in centimetres**; uniform scale, a rotation without reflection and a translation; the virtual camera sits at the origin looking along −z with a 63° vertical field of view. EyeAccess reads element (row r, column c) at index 4c + r. Distance is estimated from the canonical mid-eye point; it assumes that field of view and an average face size (TP-ACC-04 checks it). |
| Face Landmarker model asset location, licence notice, checksum | Packaging | 2 | **Done in Phase 2** (§17) |
| MediaPipe native-library ABIs and 16 KB alignment for 1.3.0 | Release gate | 2 | **Done in Phase 2**: the AAR's libraries were checked in CI run 48243383591 (dependency-facts job), and the APK's in every run since 48276495565 with `zipalign -c -P 16 -v 4` and `scripts/check_16kb_alignment.py` (TP-REL-02) |
| MediaPipe consumer R8 rules | Release build | 2 | **Build part done in Phase 2, run part in Phase 8.** MediaPipe 1.3.0 ships no consumer rules, so `core/tracking/consumer-rules.pro` keeps its classes. The rules of Phase 2 let the release build be built, but the face model could not start in it: Flogger and protobuf-javalite needed rules too (found in CI run 51413585631; ADR-049). |
| Whether MediaPipe ships an `x86` library; if not, a 64-bit API 28 test image (`require64Bit = true`) and its licence | API 28 emulator tests | 2 | **Done in Phase 2**: it ships one (23,724,156 bytes in the debug APK), so the API 28 device keeps its 32-bit x86 image |
| `ManagedVirtualDevice.pageAlignment` values for a 16 KB emulator image | TP-REL-02 runtime check | 2 | **Done in Phase 2** (AGP DSL reference, `ManagedVirtualDevice.PageAlignment`, added in AGP 8.9 and incubating): `DEFAULT_FOR_SDK_VERSION`, `FORCE_16KB_PAGES` and `FORCE_4KB_PAGES`. The reference says the default image is 4 KB-aligned up to API 35, and that device setup fails if no 16 KB image exists. The `api36ps16k` device uses `FORCE_16KB_PAGES`. |
| `WebChromeClient.onPermissionRequest` / `PermissionRequest.deny()` | Deny web permissions | 5 | **Done in Phase 5** (§11; TP-SEC-06) |
| Geolocation deny path | Privacy | 5 | **Done in Phase 5:** `setGeolocationEnabled(false)`, and the prompt is answered "deny, do not remember" (§11; TP-SEC-06) |
| `shouldOverrideUrlLoading` coverage (redirects, sub-frames, POST) | Navigation policy | 5 | **Done in Phase 5:** redirects and frames are reported, forms sent with POST are not (WebViewClient reference; §11, ADR-030) |
| Whether WebView honours the network-security-config cleartext setting | Cleartext policy | 5 | **Done in Phase 5:** yes, for apps that target Android 8.0 or later (Chromium's source; ADR-030); TP-SEC-02 sends such a form and nothing arrives |
| Whether `ACCESS_LOCAL_NETWORK` (Android 17) affects WebView | Target 37 | 8 | **Done in Phase 8 from documentation:** yes, for apps that target 37: "Traffic originating from Android Webviews that require local network access will inherit permission state from the host app" (Android Developers, 2026ap). EyeAccess targets 36, and Android 17 then grants the permission by itself (ADR-004). |
| Data-extraction rules for device-to-device transfer (targetSdk 31+) | Backup policy | 1 | **Done in Phase 1** (Auto Backup guide): `allowBackup="false"` does not stop device-to-device transfer for targetSdk 31+, and a missing section enables that mode, so both sections exclude every domain (§13.2) |
| Cross-platform transfer (Android 16 QPR2+) when no `<cross-platform-transfer>` section is declared | Backup policy | 5 | Not stated in the guide. Test on an Android 16 QPR2 or later device before bookmarks are stored (TEST_PLAN TP-PRIV-07) |
| Permissions that libraries add to the merged manifest (e.g. a signature-level permission from AndroidX Core) | TP-PRIV-01 | 1 | **Done in Phase 1** (merged manifest and merger blame in CI): AndroidX Core 1.19.0 adds `${applicationId}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (signature level), and ProfileInstaller 1.4.0 adds an exported receiver protected by `android.permission.DUMP`. Both are listed and justified in `config/manifest-audit.json`. |
| Thermal status listener (API 29+) | Thermal adaptation | 2 | **Done in Phase 2**: `PowerManager.addThermalStatusListener` and `getCurrentThermalStatus` (API 29; API reference), guarded so that API 28 runs without a thermal limit |
| `FLAG_SECURE` behaviour on supported API levels | Password entry | 4–5 | **Flag checked in Phase 4** (`KeyboardTest`: set only while a password keyboard is open). Its effect on screenshots is checked by hand (D-10) |
| Navigation 3 artifact coordinates | Navigation | 1 | **Done in Phase 1** (release notes and API reference; resolved in CI; ADR-019) |
| Minor compileSdk levels (`release(37) { minorApiLevel = 1 }`) | Build | 1 | **Done in Phase 1** (AGP DSL reference `CompileSdkSpec`; ADR-004) |
| Gradle-managed device DSL (`sdkVersion`, `testedAbi`, `require64Bit`) and the Compose v2 test rules | Instrumented tests | 1 | **Done in Phase 1** (AGP DSL reference `ManagedVirtualDevice`; Compose "v2 testing APIs" guide and API reference) |
| Play AccessibilityService and Data safety policies (primary text) | Phases 7–8 | 7–8 | **Done in Phase 7 and again in Phase 8** (Play Console Help, read directly; ADR-044, [PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md)) |

---

## 19. Working target versus experimental

| Capability | Classification | Phase |
|---|---|---|
| Camera to landmarks to calibrated gaze cursor | **Working target** (subject to Gate G3) | 2–3 |
| Dwell selection with pause, cooldown, hysteresis, magnetism | **Working target** | 1 (engine), 3 (live) |
| Grouped EN/EL keyboard, final sigma, accents | **Working target** | 4 |
| Word prediction | **Working target, if the licence review passes** | 4 |
| Hardened browser: tabs, bookmarks, links list, zoom-to-select, scrolling | **Working target** | 5 |
| Head-pointer mode | **Working target** (labelled head control) | 6 |
| Camera-based scanning | **Working target** | 6 |
| Drift correction | **Working target** | 6 |
| Pursuit Yes/No/Help/Recalibrate panel | **Experimental** | 6 |
| Facial-gesture switch; "long close to confirm" | **Experimental, off by default** | 6 |
| System-wide IME or AccessibilityService control | **Experimental decision spikes only**, outside the debug and release app; not ready for users. Gate G7: not in the Phase 8 release (PROJECT_PLAN §8.8) | 7 |
| Appearance-based CNN estimator | **Research track** | After the MVP |

---

## 20. Phase 7 decision spikes (experimental, not part of the MVP)

**Status.** Built in Phase 7 to answer one question each: can EyeAccess offer system-wide control within Android's rules and Google Play's policy (ADR-044), and what would a production version need? Neither spike is part of the debug or release app, neither is ready for users, and neither has been used with a real face. **Gate G7 (22 December 2026):** neither goes into the Phase 8 release; afterwards the system pointer may be developed further under stated conditions, and the keyboard only together with it (PROJECT_PLAN §8.8). The Phase 0 plan for this section (an accessibility-service pointer on the Project Gameface pattern, and an input method) was kept; the open questions it named are answered in ADR-044 (policy) and ADR-045 (the camera: on the API 36 and API 37 emulators Android let both kinds of service use it while their app showed no screen).

### 20.1 Spike A: the system pointer (`:spike:pointer`, ADR-046)

```
front camera ──▶ :core:tracking ──▶ GazeTracker samples ──▶ SystemPointerService
 (the app's own camera session,       (the app's calibration    ├─ PointDwell ──▶ dispatchGesture: one tap at the fixation
  shared through SystemPointerHost)    and settings)             └─ bar target ─▶ performGlobalAction (Back, Home, Recent apps,
                                                                                  Notifications), a scroll stroke, Pause, Turn off
nothing is read back from the screen; the only stored item is the consent
```

- **Build.** An Android library used only by `:app`'s `spike` build type (application ID suffix `.spike`), whose `SpikeApplication` gives the service the app's gaze tracker, calibration profiles, settings, visibility and camera through `SystemPointerHost`. The debug and release builds do not contain it, and their manifest audit (TP-PRIV-01) fails if a spike component appears.
- **What it asks Android for.** Gestures only: `canPerformGestures="true"`, `canRetrieveWindowContent="false"`, no accessibility event types, `isAccessibilityTool="true"`. The service's settings screen is its explanation screen.
- **Consent.** The explanation screen says what the pointer does, that the camera then runs while other apps are in front with Android's camera indicator, what is kept and how to stop it, and needs *I agree*. A service turned on without consent opens the explanation and turns itself off; withdrawing consent turns it off.
- **Running.** An accessibility overlay that takes no touches shows the pointer ring with dwell progress and a bar of large targets (Back, Home, Recent apps, Notifications, Scroll up, Scroll down, Pause, Turn off), with a status line below them that never moves them. The camera runs only while consent is given, eye control is on, a calibration fits the screen (or head control is set up), the screen is on and no EyeAccess screen is visible. It runs on while the pointer is paused, because Resume is selected by looking at it; the explanation screen says so.
- **Tests.** TP-SPIKE-01 (`PointDwellTest`, `PointerAvailabilityTest`, `PointerGesturesTest`) and TP-SPIKE-02 (`SystemPointerServiceTest`, API 36 emulator).

### 20.2 Spike B: the keyboard spike (`:spike:keyboard`, ADR-047)

```
another app's field ──(inputType, imeOptions only)──▶ GazeInputMethodService ──▶ FieldPolicy rules
                                                       │  KeyboardWindow: bar + the app's KeyboardScreen
                                                       └─ Done: commitText(typed text) ──▶ the field
no network permission, no storage, no learning; the field's text is never read
```

- **Build.** An application of its own whose manifest requests no permission, so it has no network and no camera; the merged manifest adds only the signature permission that AndroidX Core defines for its own receivers, as in the app. It reuses the app's keyboard in its compact form (§10.1). `GazeInputMethodService` hosts Compose in the input method's window: it is its own lifecycle, saved-state and back-press owner, and it restores no saved state.
- **Field rules** (`FieldPolicy`): passwords give the masked keyboard without suggestions in a window marked `FLAG_SECURE`; no-suggestions, address, e-mail, number, phone and date fields get no word suggestions; nothing is ever learned.
- **The window.** As high as the bar, the typed text and the keys need, and at most 80 % of the screen's height; never fullscreen; shown even with a hardware keyboard. The bar has Enter in field, Delete in field, Next keyboard or Choose keyboard, and Hide. Text goes to the field only on Done. Back, Hide and Next keyboard ask before they drop typed text; the app opts out of predictive back so that Android 16 does not close the keyboard without asking it.
- **Tests.** TP-SPIKE-01 (`FieldPolicyTest`) and TP-SPIKE-03 (`GazeInputMethodTest`, API 36 emulator).

### 20.3 The camera probe (`:spike:cameraprobe`, ADR-045)

A test fixture, never published, that answers the camera question for both spikes. It has no activity. It has a broadcast receiver that only the shell can reach (it requires `DUMP`), an accessibility service with the same configuration as Spike A, and an input method with no keys. Each counts the frames the front camera delivers in 3 seconds and closes every frame unread. `scripts/camera_probe.py` drives it through adb, without instrumentation, with three controls (TEST_PLAN TP-SPIKE-04); the `camera-probe` CI job runs it on API 36 and API 37 emulators with an emulated front camera, and D-14 on a test phone.

### 20.4 Privacy controls for the spikes

- **TP-PRIV-01:** separate manifest audits for the `spike` build (`config/manifest-audit-spike.json`: the pointer's service and explanation screen and nothing else), the keyboard spike (`manifest-audit-keyboard.json`: no permission but AndroidX Core's signature permission; only the system can bind the input method; backup off) and the probe (`manifest-audit-cameraprobe.json`: CAMERA only; its parts reachable only by the system and the shell; backup off).
- **TP-PRIV-02:** the dependency audit covers the `spike` build's, the keyboard spike's and the probe's runtime classpaths.
- **TP-PRIV-05** (`scripts/audit_sources.py`): in `:spike:pointer`, no window-content, event-source, screenshot, screen-capture or key-event APIs, and only the consent stored; in `:spike:keyboard`, no `InputConnection` text or cursor reads, no `EditorInfo` field other than `inputType` and `imeOptions`, no dictionary, spell checker or saved state, and the typed-text rules; in the probe, no image data, files, screen content, keys, gestures, fields, activities or foreground services. The typed-text rules apply to the keyboard spike as to the app.
