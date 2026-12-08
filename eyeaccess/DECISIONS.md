# EyeAccess: Architecture Decision Records

**Status:** Phase 0 baseline, 8 December 2026.

Each record states:

- **Status**: Accepted, Proposed (needs the owner's decision) or Superseded.
- Context, Decision, Alternatives, Consequences and Evidence.
- A **review trigger**: the condition that reopens the decision.

The evidence references point to the [feasibility report](docs/FEASIBILITY_REPORT.md) (FR §x) and to [ARCHITECTURE.md](ARCHITECTURE.md) (ARCH §x). Citations (author, year) refer to the [feasibility report's reference list](docs/FEASIBILITY_REPORT.md#references).

| ADR | Title | Status |
|---|---|---|
| 001 | Kotlin and Jetpack Compose, single activity | Accepted |
| 002 | Keep EyeAccess in an isolated `eyeaccess/` folder of this repository | Accepted |
| 003 | Gaze estimation: MediaPipe Face Landmarker plus per-user regression, behind `GazeEstimator` | Accepted |
| 004 | API levels: minSdk 28, targetSdk 36, compileSdk 37 | Accepted |
| 005 | Build toolchain: AGP 9.5.3, Gradle 9.6.0, JDK 17, built-in Kotlin with KGP 2.4.21 | Accepted (confirm by build in Phase 1) |
| 006 | Camera pipeline: CameraX RGBA analysis to MediaPipe LIVE_STREAM; frames never persisted | Accepted |
| 007 | Dwell is the default selection method; blinking never is | Accepted |
| 008 | Accuracy-adaptive UI; grouped two-step keyboard by default on phones | Accepted |
| 009 | Browser: hardened Android System WebView | Accepted |
| 010 | In-app first; system-wide control only as a Phase 7 experiment | Accepted |
| 011 | No foreground service in the MVP | Accepted |
| 012 | Persistence: DataStore and kotlinx.serialization; no Room, no history, no backup | Accepted |
| 013 | Manual dependency injection | Accepted |
| 014 | Modularisation: pure-Kotlin core, modules added when first needed | Accepted |
| 015 | Privacy by architecture: no analytics, WebView-only network, no images stored | Accepted |
| 016 | Languages: English and Greek; lexicons only with compatible licences | Accepted (licence review pending) |
| 017 | Build verification outside this research container | Proposed (owner's choice of CI or local build) |
| 018 | Code licence and application identity | Proposed (owner's decision) |
| 019 | Navigation: Navigation 3 with an app-owned back stack | Accepted (artifact coordinates confirmed in Phase 1) |

---

## ADR-001: Kotlin and Jetpack Compose, single activity

- **Context.**
  - The app needs first-class access to CameraX, WebView and accessibility APIs.
  - Target sizes change at run time with measured accuracy.
- **Decision.**
  - Kotlin.
  - Jetpack Compose (BOM 2026.12.00) for all UI.
  - A single activity. The WebView is hosted in Compose through an Android view interop wrapper.
- **Alternatives.**
  - Kotlin with Views: more boilerplate, and harder to build adaptive layouts.
  - Flutter or React Native: bridging overhead for camera frames and WebView control, and an extra runtime.
- **Consequences.**
  - The UI is declarative, and the semantics tree serves TalkBack and Switch Access.
  - WebView interop needs care: lifecycle and focus.
- **Evidence.** FR §4.2. The Compose BOM version was verified in the BOM mapping table.
- **Review trigger.** A Compose limitation blocks gaze overlay drawing or WebView integration in Phase 5.

## ADR-002: Keep EyeAccess in an isolated `eyeaccess/` folder of this repository

- **Context.** The repository root holds an unrelated Python project. The session may push only to this repository.
- **Decision.**
  - All EyeAccess files live under `eyeaccess/`, with their own Gradle build, `.gitignore` and documentation.
  - Root files are not modified.
- **Alternatives.**
  - A new repository: cleaner, but it needs the owner's action and is outside the session scope.
  - Mixing EyeAccess into the root: confusing and risky.
- **Consequences.**
  - CI workflows, if approved (ADR-017), must use path filters and `working-directory: eyeaccess`.
  - The project can be moved to its own repository later with `git subtree split`.
- **Review trigger.** The owner creates a dedicated repository.

## ADR-003: Gaze estimation with MediaPipe Face Landmarker plus per-user regression, behind `GazeEstimator`

- **Context.**
  - The brief requires real eye tracking with the front camera, on the device.
  - Published accuracy is at the centimetre level (FR §2.2).
  - Gaze training datasets carry non-commercial or research-only licences (FR §4.3).
- **Decision.**
  - Use `com.google.mediapipe:tasks-vision` 1.3.0 (Apache 2.0) Face Landmarker for the 478 landmarks (including the iris), blendshapes and the transformation matrix.
  - Map engineered features to screen coordinates with **per-user ridge regression**, choosing λ and the model order by cross-validation (ARCH §8).
  - Put all estimators behind `GazeEstimator`.
  - **Head pointing** is a separate estimator. It is always labelled "head control".
- **Alternatives.**
  - An appearance-based CNN: kept as a research track. Better best-case accuracy, but data licences and effort count against it.
  - Commercial SDKs: not evaluated.
  - Classical OpenCV pupil detection: rejected.
  - External infrared trackers: outside the brief.
- **Consequences.**
  - No third-party gaze training data is needed.
  - Accuracy depends on calibration quality and positioning.
  - The model card restricts use to non-life-critical purposes (FR §5.4).
- **Evidence.** FR §2, §4.1. The API names were verified in `FaceLandmarker.java`.
- **Review trigger.**
  - Gate G3 fails (PROJECT_PLAN §4).
  - A licensable, more accurate on-device estimator becomes available.
  - MediaPipe deprecates the Tasks API.

## ADR-004: API levels: minSdk 28, targetSdk 36, compileSdk 37

- **Context.**
  - MediaPipe tasks-vision declares minSdkVersion 28.
  - Google Play requires target API 36 or higher for new apps and updates from 31 August 2026.
  - AGP 9.5 supports compileSdk up to 37.
- **Decision.** minSdk **28**, targetSdk **36**, compileSdk **37**. Move to targetSdk 37 in Phase 8, or earlier if Play requires it.
- **Alternatives.**
  - minSdk 26: incompatible with MediaPipe.
  - targetSdk 37 now: brings Android 17 behaviour changes (certificate transparency by default, `ACCESS_LOCAL_NETWORK`, read-only native libraries, removal of the large-screen opt-out) before the core is stable.
- **Consequences.** Android 16 behaviours apply from Phase 1:
  - edge-to-edge is mandatory;
  - predictive back is the default (`onBackPressed` is not called);
  - orientation and resizability restrictions are ignored on screens with sw ≥ 600 dp.

  For gaze users, rotation therefore has to be handled through per-orientation calibration profiles.
- **Evidence.** FR §5.1; Android Developers (2026a, 2026b, 2026c, 2026k).
- **Review trigger.** A Play target-level announcement; the Phase 8 target-37 review.

## ADR-005: Build toolchain: AGP 9.5.3, Gradle 9.6.0, JDK 17, built-in Kotlin with KGP 2.4.21

- **Context.**
  - AGP 9 compiles Kotlin with built-in Kotlin: the `org.jetbrains.kotlin.android` plugin is not applied.
  - AGP 9.0–9.5 default to KGP 2.2.10.
  - kapt is incompatible with built-in Kotlin.
  - Kotlin 2.4.21 was released on 8 October 2026 and 2.5.0 on 2 December 2026.
- **Decision.**
  - AGP **9.5.3**: the latest 9.5 patch; no public fixes were listed for it.
  - Gradle **9.6.0**: AGP 9.5's minimum and default.
  - JDK **17**.
  - KGP **2.4.21**, pinned by declaring the `org.jetbrains.kotlin.jvm`, `org.jetbrains.kotlin.plugin.compose` and `org.jetbrains.kotlin.plugin.serialization` plugins at 2.4.21 in the top-level `plugins {}` block. The built-in Kotlin guide states that Gradle then aligns KGP to that version.
  - No kapt or KSP in the MVP.
- **Alternatives.**
  - Kotlin 2.5.0: newest, but six days old at the time of writing. Reconsider at 2.5.20, planned for March 2027.
  - AGP's default KGP 2.2.10: the **fallback** if 2.4.21 shows incompatibilities.
  - Opting out of built-in Kotlin: discouraged by the migration guide.
- **Consequences.**
  - The combination is documented piece by piece but has **not been built together**. Phase 1 must prove it (FR Appendix B, item 4).
  - The Kotlin version must stay identical across the three plugin declarations.
  - **Support window.** The Kotlin releases page gives the 2.4 release line an end of support of **3 December 2027**, and the 2.5 line 2 June 2028. A move to the 2.5 line must therefore be scheduled before December 2027.
- **Evidence.**
  - Android Developers (2026k): AGP 9.5 compatibility table.
  - Android Developers (2026l): built-in Kotlin.
  - JetBrains (2026): Kotlin releases.
- **Review trigger.**
  - The Phase 1 build fails.
  - AGP 9.6 becomes stable (its default KGP is 2.4.20).
  - Kotlin 2.5.20 is released (planned for March 2027).
  - At the latest, mid-2027, ahead of the end of support for the 2.4 line.

## ADR-006: Camera pipeline: CameraX RGBA analysis to MediaPipe LIVE_STREAM; frames never persisted

- **Context.**
  - The brief requires low-latency local processing, no stored images and no uploads.
  - MediaPipe accepts `ARGB_8888` bitmaps.
- **Decision.**
  - CameraX 1.7.0 `ImageAnalysis` with RGBA_8888 output, keep-latest back-pressure and about 640×480 analysis resolution (chosen by benchmark).
  - Conversion: `ImageProxy.toBitmap()`, then `BitmapImageBuilder`, then `detectAsync` with monotonically increasing timestamps.
  - Results are mapped to landmark-only `FaceObservation` objects.
  - Frames are never written, logged or transmitted.
  - **Every release build passes the 16 KB alignment check** (a Phase 2 gate).
- **Alternatives.**
  - Camera2 directly: more control, much more code.
  - YUV input with our own conversion: possible later optimisation.
  - MediaPipe VIDEO mode with a synchronous `detectForVideo`: blocks the analyzer thread, and LIVE_STREAM's flow limiting suits live use better.
- **Consequences.**
  - Only `:core:tracking` touches frames (ARCH §3.2, rule R-1).
  - Performance depends on the GPU delegate.
  - The 16 KB status of MediaPipe 1.3.0 is unverified (risk R5).
- **Evidence.** FR §5.3; ARCH §5. CameraX release notes and the MediaPipe source were verified.
- **Review trigger.**
  - Phase 2 benchmarks miss Gate G2.
  - A 16 KB misalignment is found.

## ADR-007: Dwell is the default selection method; blinking never is

- **Context.**
  - The Midas-touch problem.
  - Eyelid-gesture accuracy of 0.69–0.76 (Fan et al., 2020).
  - The brief: "Do not make blinking the default click method."
- **Decision.**
  - Dwell selection with a progress ring, adjustable dwell (default 1,000 ms, range 400–3,000 ms), grace tolerance with decaying progress, cooldown with re-arming, a pause/resume target, magnetism and hysteresis.
  - A blink freezes the cursor and never selects.
  - Facial gestures and "long close to confirm" are optional, experimental and off by default (Phase 6).
- **Alternatives.**
  - Blink-click: rejected.
  - Pursuits or gaze gestures as the primary method: kept as experimental fallbacks.
  - Dwell-free typing: research only.
- **Consequences.** Selection is slower than touch. A clutch (pause) is essential when reading.
- **Evidence.** FR §3.1–§3.4: Jacob (1990); Majaranta et al. (2006, 2009); Istance et al. (2008); Penkar et al. (2012); Chen and Shi (2019).
- **Review trigger.** Phase 6 studies with target users show that another method is preferred and safe.

## ADR-008: Accuracy-adaptive UI; grouped two-step keyboard by default on phones

- **Context.** By the sizing rule in FR §2.3, an error of about 1 cm allows about 3 reliable columns on a phone, and larger errors allow fewer. The expected planning band is about 1–2.5 cm.
- **Decision.**
  - Target pitch comes from each user's validation result: pitch ≥ 2 × (median offset + 2 × RMS precision), at least 1.2 cm.
  - Every screen is designed for a 3×6 phone grid first.
  - Phones default to the **grouped two-step keyboard with prediction**.
  - The full layout is unlocked only by measured accuracy, or on a tablet.
- **Alternatives.**
  - Full QWERTY everywhere: unusable at the expected accuracy.
  - Dasher-style zooming: complex; kept as a Phase 6+ candidate.
- **Consequences.**
  - Layouts must be generated, not fixed.
  - Typing is slower, but errors are fewer.
- **Evidence.** FR §2.3 and §3.5.
- **Review trigger.** Gate G3 results; Phase 4 typing results.

## ADR-009: Browser: hardened Android System WebView

- **Context.** The gaze UI must overlay and control the page. The brief requires WebView security and forbids disabling certificate validation.
- **Decision.**
  - Use `WebView` with AndroidX Webkit 1.18.0, hardened as in ARCH §11:
    - no JavaScript bridge;
    - file and content access off;
    - a scheme allowlist;
    - certificate errors always cancelled;
    - mixed content never allowed;
    - Safe Browsing on, with back-to-safety;
    - renderer-crash recovery;
    - no downloads or file chooser;
    - third-party cookies off;
    - no persisted history;
    - cleartext navigation blocked in the MVP.
  - At most 4 tabs.
- **Alternatives.**
  - Custom Tabs: the content runs in another app's UI, so EyeAccess cannot overlay it or control it by gaze.
  - Embedding a third-party engine (for example GeckoView): not evaluated; larger app.
- **Consequences.**
  - The WebView version depends on the device and updates itself. `getCurrentWebViewPackage()` is recorded in diagnostics.
  - Some sites will not work well. Synthetic input reliability is risk R7.
- **Evidence.** Android Developers (2026h, 2026m); FR §4.2.
- **Review trigger.** The Phase 5 spike finds that WebView cannot accept reliable input; or there is a security finding.

## ADR-010: In-app first; system-wide control only as a Phase 7 experiment

- **Context.**
  - Controlling other apps needs an AccessibilityService or an IME.
  - Both carry Play-policy obligations (secondary sources) and unresolved background-camera questions.
- **Decision.** The MVP (Phases 1–5) works only inside EyeAccess. Phase 7 holds spikes for:
  - (a) an AccessibilityService pointer, following the Gameface pattern;
  - (b) an IME.

  Each is labelled experimental, with a go/no-go after reading the primary policy text.
- **Alternatives.** Building on an AccessibilityService from the start: higher policy and technical risk before the core is proven.
- **Consequences.**
  - Users cannot control other apps with EyeAccess in the MVP.
  - First-run setup needs help (risk R4).
- **Evidence.** FR §5.2 and §5.3; ARCH §20.
- **Review trigger.** The MVP passes Gate G5, and the owner wants system-wide control.

## ADR-011: No foreground service in the MVP

- **Context.**
  - A camera foreground service needs `FOREGROUND_SERVICE_CAMERA`, the `camera` type and the CAMERA permission.
  - A service that needs while-in-use permissions cannot be started from the background, even under the general exemptions.
- **Decision.**
  - The camera runs only while an EyeAccess activity is visible.
  - Tracking stops automatically through lifecycle binding.
- **Alternatives.** A camera foreground service to keep tracking in the background: unnecessary for an in-app MVP; adds policy and battery cost.
- **Consequences.** Simpler permissions; no background tracking. This also matches the privacy expectations of the brief.
- **Evidence.** Android Developers (2026e, 2026f).
- **Review trigger.** A Phase 7 option needs background operation.

## ADR-012: Persistence: DataStore and kotlinx.serialization; no Room, no history, no backup

- **Context.** We store only settings, calibration parameters and bookmarks. The brief says: "Store only necessary settings."
- **Decision.**
  - DataStore 1.3.0 with JSON documents (kotlinx.serialization), one store per kind, with schema versions and migrations.
  - No persisted browsing history; session restore off.
  - `allowBackup="false"`, plus data-extraction rules excluding device transfer (to verify).
  - Delete-all-data clears the stores and WebView data.
- **Alternatives.**
  - Room: no relational needs.
  - SharedPreferences: no type safety or atomic updates.
- **Consequences.**
  - A tiny data footprint.
  - Users must recalibrate on a new device.
- **Evidence.** FR §7.1; ARCH §13–§14.
- **Review trigger.** A feature needs queries over many records.

## ADR-013: Manual dependency injection

- **Context.** Built-in Kotlin does not support kapt, so Hilt would need KSP. The object graph is small.
- **Decision.** A hand-written `AppContainer` in `:app` creates the singletons (repositories, `EyeTracker`) and passes them to the screens as parameters.
- **Alternatives.**
  - Hilt with KSP: more build complexity.
  - Koin: a runtime service locator and an extra dependency.
- **Consequences.**
  - No annotation processing.
  - Wiring code grows with the app.
- **Evidence.** Android Developers (2026l).
- **Review trigger.** The wiring code exceeds about 300 lines, or scoping becomes error-prone.

## ADR-014: Modularisation: pure-Kotlin core, modules added when first needed

- **Context.** Testability, privacy boundaries and replaceability (ARCH §1).
- **Decision.**
  - `:core:model` and `:core:engine` are Kotlin/JVM modules, with no Android, no I/O and no clocks.
  - Android library modules for data, UI, tracking and each feature; `:app` composes them.
  - Each module is added in the phase that first needs it.
  - One version catalog.
  - No convention plugins at first. Shared build logic is extracted only if duplication becomes painful.
- **Alternatives.**
  - A single module: weaker boundaries; slower tests.
  - Many fine-grained modules: overhead.
- **Consequences.**
  - Dependency rules R-1 to R-6 (ARCH §3.2).
  - Engine tests run on the JVM without an emulator.
- **Review trigger.** Build times or duplication justify convention plugins.

## ADR-015: Privacy by architecture

**Context.** The privacy constraints of the brief require:

- local processing only;
- no uploads;
- no raw images;
- no activity recording;
- no typed-text analytics;
- consent for any cloud feature.

**Decision.**

- **No analytics, crash-reporting, advertising or remote-configuration SDKs.**
- **The network** is used only by WebView, for the sites the user opens and for WebView's own services such as Safe Browsing.
- **No images** are stored.
- **No typed text** is stored, except bookmark titles and URLs that the user chooses to save.
- **Logging** goes through a facade that accepts only constant keys and numbers.
- **Cloud features:** none are planned. Any future one must be **off by default and need informed consent**.
- **Privacy screen.** It explains all of this in plain language (EN/EL).

**Alternatives.** Crash reporting for quality: rejected. Crash reports can contain user content. Quality comes from testing and from voluntary, user-initiated feedback.

**Consequences.**

- There is less field telemetry.
- Bugs are found through testing and user reports.

**Evidence.**

- FR §5.3 (Data safety definitions, secondary).
- ARCH §13.

**Review trigger.** A proposal to add any network-using component.

## ADR-016: Languages: English and Greek; lexicons only with compatible licences

- **Context.**
  - The brief requires English and Greek.
  - Candidate Greek resources have GPL/LGPL/MPL or CC BY-SA terms (FR §4.3, secondary).
- **Decision.**
  - UI strings in English and Greek from Phase 1.
  - Keyboard layouts for both languages.
  - **Before Phase 4**, a licence review decides which word lists may be bundled. If none is cleared, build a frequency list from compatibly licensed text, or ship without prediction.
- **Alternatives.** Bundling the Hunspell or FrequencyWords lists now: legal uncertainty.
- **Consequences.** Prediction quality depends on the licence outcome (risk R8).
- **Review trigger.** The licence review completes.

## ADR-017: Build verification outside this research container

- **Context.**
  - The cloud session has no Android SDK.
  - It cannot reach `dl.google.com` (Google Maven and SDK downloads).
  - The brief requires keeping the project compiling and not skipping tests.
- **Decision (proposed).**
  - Phase 1 adds a GitHub Actions workflow for `eyeaccess/`, triggered on pushes that touch `eyeaccess/**`. It:
    - sets up JDK 17;
    - uses the runner's preinstalled Android SDK, installing platform 37 and build tools 36.0.0 if they are missing (to confirm on the first run);
    - runs `assembleDebug`, `testDebugUnitTest` and `lint`.
  - **This needs the owner's approval**, because it runs CI on this repository.
  - Alternatively, or additionally, the owner builds locally in Android Studio and shares the output.
- **Alternatives.** Allowlisting `dl.google.com` and installing the SDK in the session environment: possible, if the owner changes the environment's network settings.
- **Consequences.** Until a build runs somewhere, nothing can be reported as compiling. Reports must say so.
- **Evidence.** Observed in Phase 0 (risk R10).
- **Review trigger.** The owner chooses an option.

## ADR-018: Code licence and application identity

- **Context.** The repository's licensing and the app's store identity are the owner's decisions.
- **Decision (proposed).**
  - Code licence: **Apache-2.0**. This is compatible with MediaPipe, and the NOTICE obligations are clear.
  - Application ID: placeholder `com.example.eyeaccess`, not for publication, until the owner chooses one.
  - The app name "EyeAccess" needs a trademark and store-name check before release.
- **Alternatives.** GPL-3.0 (copyleft); proprietary.
- **Consequences.** Third-party notices must be shipped: the MediaPipe NOTICE and the model card terms.
- **Review trigger.** The owner decides; this is required before Phase 8.

## ADR-019: Navigation: Navigation 3 with an app-owned back stack

- **Context.**
  - Predictive back is the default when targeting API 36.
  - Gaze users press "Back" through a large on-screen target, so the back stack should be explicit, inspectable state.
- **Decision.**
  - Use AndroidX **Navigation 3** (version 1.2.2, verified in the AndroidX versions table).
  - The back stack is a list owned by `:app`.
  - Destinations are typed keys.
  - The on-screen Back target and the system back gesture both remove the top entry.
- **Alternatives.**
  - Navigation Compose 2.10.2 (also verified): mature; **fallback** if Navigation 3 artifacts cause problems.
  - Hand-rolled screen state: simplest, but loses predictive-back integration and state handling.
- **Consequences.** The artifact names must be confirmed in Phase 1 from the release notes (ARCH §18).
- **Review trigger.** Phase 1 integration problems.
