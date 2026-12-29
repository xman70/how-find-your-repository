# EyeAccess: Architecture Decision Records

**Status:** Phase 0 baseline, 8 December 2026. Updated at the end of Phase 1, 9 December 2026: ADR-004, -005, -017 and -019. Updated in Phase 2, 9 December 2026: ADR-006, -014 and -015, and the new ADR-020. Updated in Phase 3, 9 December 2026: the new ADR-021 to ADR-025. Updated in Phase 4, 9 and 10 December 2026: ADR-016 (licence review outcome) and ADR-022 (eye-control switch), and the new ADR-026 to ADR-028. Updated in Phase 5, 10, 11 and 16 December 2026: ADR-009 (Safe Browsing becomes opt-in) and the new ADR-029 to ADR-035; on 16 December, ADR-032 gained the Media Integrity setting and a corrected source for the Safe Browsing test address. Updated in Phase 6, 18 December 2026: the new ADR-036 to ADR-042, recorded before the code that depends on them; on 20 December, ADR-036, -037 and -039 to -042 were corrected or completed to match the code as built, and ADR-043 was added. Phase 7, 20 December 2026: Gates G2 to G6 were re-assessed first and all stay not assessed, because no device, pilot or study results exist (PROJECT_PLAN §8.8); no decision record changed because of them. On 21 December 2026 the primary Google Play policy text was read (ADR-044), and ADR-045 to ADR-047 were added for the two Phase 7 spikes. On 22 December 2026 ADR-044 was extended with the complete Developer Program Policy, the health-app and the target-API rules, ADR-046 and ADR-047 were corrected to match the code, and the camera probe's result (ADR-045) and the Gate G7 decision (ADR-010, -046, -047) were recorded. Phase 8, 23 December 2026: Gates G2 to G6 were re-assessed first and all stay not assessed (PROJECT_PLAN §8.9). The Google Play pages were read again (ADR-044), the target-37 review was done (ADR-004), ADR-015, -018 and -020 were completed with what the release build showed, and ADR-048 to ADR-051 were added. On 24 December 2026 ADR-008 gained the rule for labels, and ADR-040 the new sizes of Quick answers; ADR-043 was tightened, and ADR-052 was added. On 25 December 2026 ADR-006 changed (the face model runs on the main processor; the camera follows a phone that is flipped over), ADR-022, -036, -037 and -039 were amended for the calibration's pages, and ADR-053 was added. On 27 December 2026 ADR-023, -029, -031, -040, -041, -051 and -053 were amended for the faults that the tests with the pointer alone and with speech had shown, ADR-008 gained the rule that the keyboard's keys get their room first, and ADR-054 was added. On 28 December 2026 that rule was extended to every screen and to web pages, and ADR-036 and ADR-039 were amended accordingly.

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
| 004 | API levels: minSdk 28, targetSdk 36, compileSdk 37.1 | Accepted (compileSdk raised from 37 to 37.1 in Phase 1; targetSdk 36 confirmed by the Phase 8 review) |
| 005 | Build toolchain: AGP 9.5.3, Gradle 9.6.0, JDK 17, built-in Kotlin with KGP 2.4.21 | Accepted (built and tested together in CI in Phase 1) |
| 006 | Camera pipeline: CameraX RGBA analysis to MediaPipe LIVE_STREAM; frames never persisted | Accepted (built in Phase 2; since Phase 8 the face model runs on the main processor; the device benchmark is pending) |
| 007 | Dwell is the default selection method; blinking never is | Accepted |
| 008 | Accuracy-adaptive UI; grouped two-step keyboard by default on phones | Accepted |
| 009 | Browser: hardened Android System WebView | Accepted (amended in Phase 5 by ADR-032: Safe Browsing off unless the user turns it on) |
| 010 | In-app first; system-wide control only as a Phase 7 experiment | Accepted; Gate G7 keeps it for the release |
| 011 | No foreground service in the MVP | Accepted |
| 012 | Persistence: DataStore and kotlinx.serialization; no Room, no history, no backup | Accepted |
| 013 | Manual dependency injection | Accepted |
| 014 | Modularisation: pure-Kotlin core, modules added when first needed | Accepted |
| 015 | Privacy by architecture: no analytics, WebView-only network, no images stored | Accepted |
| 016 | Languages: English and Greek; lexicons only with compatible licences | Accepted (licence review done in Phase 4; legal confirmation D3 open) |
| 017 | Build verification in GitHub Actions | Accepted for Phase 1 (option A, by assumption; the owner may revoke it) |
| 018 | Code licence and application identity | Proposed (owner's decision, needed before the first upload) |
| 019 | Navigation: Navigation 3 with an app-owned back stack | Accepted (artifacts and APIs confirmed in Phase 1) |
| 020 | MediaPipe without usage logging: its own no-op logger, set at build time; data transport and LiteRT-LM excluded | Accepted (Phase 2) |
| 021 | Gaze model: ridge regression chosen by leave-one-target-out cross-validation and the one-standard-error rule | Accepted (Phase 3; awaits pilot data) |
| 022 | Background gaze session: image analysis only, no preview, only while a profile is active, eye control is on and the app is visible | Accepted (Phase 3; amended in Phases 4 and 8) |
| 023 | Pause keeps the camera on; only Resume reacts to gaze | Accepted (Phase 3; amended in Phase 8) |
| 024 | Live cursor without fixation gating; I-DT only for validation | Accepted (Phase 3; review with TP-UX-01) |
| 025 | Calibration storage: parameters only; replay traces kept outside the repository | Accepted (Phase 3) |
| 026 | Keyboard layouts: generated alphabetical pages; phone-keypad letter groups at Level B | Accepted (Phase 4; review with TP-UX-02) |
| 027 | Text entry: one request at a time through `TextEntryRequester`, served by a full-screen keyboard route | Accepted (Phase 4) |
| 028 | Typing-test measures from counts and times only, shown on screen; the MSD error rate bounds the not corrected error rate | Accepted (Phase 4; awaits TP-UX-02) |
| 029 | Page actions (risk R7): a measured finger tap for links and controls, script focus for fields; covered elements are not listed | Accepted (Phase 5; amended in Phase 8) |
| 030 | Navigation policy: https pages only, nothing opens another app, no search engine | Accepted (Phase 5) |
| 031 | Tabs live as long as the app process; nothing about browsing is saved | Accepted (Phase 5; amended in Phase 8) |
| 032 | WebView hardening, one network security configuration, and Safe Browsing only by the user's choice | Accepted (Phase 5; amends ADR-009) |
| 033 | No screenshot in the recent-apps overview, from Android 13 | Accepted (Phase 5; not yet checked on a device) |
| 034 | Bookmarks: a private file of https addresses and titles, saved only on request; no history | Accepted (Phase 5; TP-PRIV-07 not yet run) |
| 035 | A certificate authority for the browser's tests, trusted only by their test APK | Accepted (Phase 5) |
| 036 | Camera-based scanning: reading-order rows, then items; a Select bar, a key or a facial gesture selects | Accepted (Phase 6; awaits the intended-user study) |
| 037 | Head control: head angles from a captured neutral pose, mapped to the screen; always called "head control" | Accepted (Phase 6; awaits the intended-user study) |
| 038 | Drift correction from selections: an offset kept in memory, off by default until recorded traces show it helps | Accepted (Phase 6; TP-REPLAY-01 not yet run) |
| 039 | Rest reminders: off by default, an interval the user chooses, never blocking | Accepted (Phase 6) |
| 040 | Facial-gesture switch and pursuit panel: experimental and off by default | Accepted (Phase 6; experimental) |
| 041 | Speech: Android `TextToSpeech` with on-device voices only, off by default | Accepted (Phase 6) |
| 042 | Language choice inside the app on Android 13 and later; the phone's language on Android 9 to 12 | Accepted (Phase 6) |
| 043 | Automated accessibility checks on the emulators: errors fail, warnings are recorded; low contrast of disabled controls accepted | Accepted (Phase 6; from Phase 8 other low contrast fails too) |
| 044 | Google Play requirements for system-wide control, from the primary policy text | Accepted (Phase 7) |
| 045 | Camera use while no EyeAccess screen is visible: tested with a separate probe app on emulators with a front camera | Accepted (Phase 7); result: allowed for both spikes on API 36 and API 37 |
| 046 | Spike A, a system pointer: an accessibility service in its own module, only in a separate `spike` build | Accepted (Phase 7; experimental, not for users) |
| 047 | Spike B, an input method that reuses the gaze keyboard: its own app, with no network permission, no reading of the field and no learning | Accepted (Phase 7; experimental, not for users) |
| 048 | Android's screen reading for AI features (Content Capture) is turned off | Accepted (Phase 8; effect not yet seen on a device) |
| 049 | The release build, and how it is tested: App Bundle, tests from outside the app, no baseline profile | Accepted (Phase 8) |
| 050 | Third-party notices from one register that CI compares with the release build | Accepted (Phase 8; legal confirmation open) |
| 051 | The privacy policy comes from the app's own texts, and says what others learn | Accepted (Phase 8; the publisher's data is open, D8) |
| 052 | What lies over a web page has two colours; the tests cover all four colour schemes | Accepted (Phase 8) |
| 053 | The calibration's report says when the pointer hardly follows the eyes, and leaves the choice to the person | Accepted (Phase 8; the limit awaits pilot data) |
| 054 | No window of the phone itself opens for the pointer: no keyboard, calendar, colour picker or list | Accepted (Phase 8) |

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

## ADR-004: API levels: minSdk 28, targetSdk 36, compileSdk 37.1

- **Context.**
  - MediaPipe tasks-vision declares minSdkVersion 28.
  - Google Play requires target API 36 or higher for new apps and updates from 31 August 2026.
  - The AGP 9.5 release notes give API 37 as the highest level that AGP 9.5 supports.
  - Platform releases can now have a **minor API level** (36.1, 37.1, …). AGP selects one with the expanded syntax `compileSdk { version = release(37) { minorApiLevel = 1 } }` (AGP DSL reference, `CompileSdkSpec` and `CompileSdkReleaseSpec`, added in AGP 8.13).
  - **Phase 1 finding.** The first CI build failed in `checkDebugAarMetadata`. The AAR metadata of Compose UI, Foundation, Foundation Layout and Animation 1.13.1 (Compose BOM 2026.12.00) requires every consumer to compile against API **37.1 or later**. AGP's own message suggested "at least 37.1, for example 37.2". The AndroidX release notes for Activity 1.14.0-alpha02 and Lifecycle 2.12.0-alpha03 record the same change: "compileSdk for Compose libraries updated to 37.1".
- **Decision.**
  - minSdk **28**.
  - targetSdk **36**.
  - compileSdk **37.1**: `release(37) { minorApiLevel = 1 }` in every Android module. This is the lowest level that the pinned Compose libraries accept.
  - compileSdk does not change runtime behaviour; targetSdk does.
  - **Phase 8 review, 23 December 2026: targetSdk stays 36.** Google Play asks for 36 or higher and says nothing yet about 37 (n.d.l). Every change that Android lists for apps that target 37 was compared with the code (Android Developers, 2026b, read again on that day):

    | Change at target 37 | What it means for EyeAccess |
    |---|---|
    | **Content Capture can no longer be turned off** except by blocking screenshots | A step back for privacy: ADR-048 |
    | **Local network permission.** "Traffic originating from Android Webviews that require local network access will inherit permission state from the host app" (Android Developers, 2026ap) | A web page could reach devices in the user's home network only if EyeAccess asked for `ACCESS_LOCAL_NETWORK`. At target 36 the `INTERNET` permission is enough. This is an advantage of 37 |
    | **Encrypted Client Hello**, which hides a site's name from the network. "WebView: Support is coming in WebView M161." (Android Developers, 2026aq) | An advantage of 37, not yet available in WebView |
    | **Certificate transparency** by default | Concerns the platform's own connections. EyeAccess makes none; WebView checks certificates itself |
    | Lock-free `MessageQueue`, unmodifiable static final fields, read-only native libraries, activity security | No code of EyeAccess uses reflection on these, `System.load` or starts from the background (searched). Libraries would need the full test run |
    | Large screens: orientation and size limits ignored without an opt-out | EyeAccess has no such limits |
    | App widgets, SMS, contacts, Bluetooth, background audio, physical-keyboard passwords, keyboards for complex scripts | Not used |

    **On Android 17 the installed app holds `ACCESS_LOCAL_NETWORK` all the same**, although its manifest does not ask for it: the release check on the API 37 emulator found it (CI run 51413585631). Android adds it by itself: "Apps with INTERNET permission receive an implicit permission grant for ACCESS_LOCAL_NETWORK", if they target an API below 37 (Android Developers, 2026ap). It gives the app nothing that `INTERNET` does not already give on Android 16. The check accepts it only on API 37 or higher and only while the app targets a lower API.

    The two advantages are real, but staying at 36 keeps typed text and web pages away from Android's screen-reading features and needs no new permission. **It is a trade-off, to be made again when Google Play sets a date for 37 or when WebView gets Encrypted Client Hello.**
  - Android 17 also changes some things for every app, whatever it targets: memory limits, the keyboard after a rotation, background audio (Android Developers, 2026ac). So CI also tests the release build on an API 37 emulator (ADR-049).
- **Alternatives.**
  - minSdk 26: incompatible with MediaPipe.
  - targetSdk 37 now: brings Android 17 behaviour changes (certificate transparency by default, `ACCESS_LOCAL_NETWORK`, read-only native libraries, removal of the large-screen opt-out) before the core is stable.
  - compileSdk 37.2: also accepted by AGP, but nothing needs it yet.
  - Compose BOM older than 2026.12.00, to keep compileSdk 37.0: rejected, because it would mean unpinning a verified version for no gain.
- **Consequences.**
  - Android 16 behaviours apply from Phase 1:
    - edge-to-edge is mandatory;
    - predictive back is the default (`onBackPressed` is not called);
    - orientation and resizability restrictions are ignored on screens with sw ≥ 600 dp.

    For gaze users, rotation therefore has to be handled through per-orientation calibration profiles.
  - Every new Android module must use the same `compileSdk` block.
  - A future Compose or AndroidX upgrade can raise the required minor level again. The AAR-metadata check reports it at build time.
- **Evidence.**
  - FR §5.1.
  - Android Developers (2026a, 2026b, 2026c, 2026k; for the Phase 8 review also 2026ac, 2026am, 2026an, 2026ap, 2026aq, 2026ar and 2026as). Google Play Console Help (n.d.l), read on 22 and 23 December 2026, states the same target-API rule.
  - Phase 1: CI run 48194877390 (the AAR-metadata failure) and run 48195824680 (the build with 37.1); the AGP DSL reference for `CompileSdkSpec`; the "Configure your build" guide.
- **Review trigger.**
  - A Play target-level announcement for API 37.
  - Encrypted Client Hello in WebView (announced for M161), or a new way to turn Content Capture off.
  - A dependency that requires a higher minor level.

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
  - **Built together in Phase 1.** CI run 48197126047 ran `./gradlew --continue assembleDebug testDebugUnitTest lintDebug :core:model:test :core:engine:test` on Gradle 9.6.0, AGP 9.5.3 and KGP 2.4.21 (JDK 17, ubuntu-26.04 runner) with `BUILD SUCCESSFUL in 2m 17s` (206 tasks). The R8 release build also succeeded. The log contains no Kotlin compiler warnings and no Kotlin Gradle plugin compatibility warnings.
  - **Compatibility evidence, with one gap.** The AGP built-in Kotlin guide accepts KGP 2.2.10 or later. JetBrains' compatibility table lists AGP 8.5.2–9.3.1 as fully supported by KGP 2.4.20–2.4.21, and Gradle 7.6.3–9.7.0. AGP 9.5.3 is newer than that AGP range. The CI build shows that the combination works for this project, but it is not formally in JetBrains' table. AGP 9.6, whose default KGP is 2.4.20, closes the gap when it is stable.
  - The Kotlin version must stay identical across the three plugin declarations.
  - **Support window.** The Kotlin releases page gives the 2.4 release line an end of support of **3 December 2027**, and the 2.5 line 2 June 2028. A move to the 2.5 line must therefore be scheduled before December 2027.
- **Evidence.**
  - Android Developers (2026k): AGP 9.5 compatibility table.
  - Android Developers (2026l): built-in Kotlin.
  - JetBrains (2026): Kotlin releases; Kotlin Gradle plugin compatibility table.
  - Phase 1 CI runs (PROJECT_PLAN §8.2).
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
  - Performance depends on the processor that runs the face model (*Delegate*, below).
  - The 16 KB status of MediaPipe 1.3.0 was unverified at Phase 0 (risk R5). **Phase 2:** every native library in tasks-vision 1.3.0 and tasks-core 1.3.0 has 16 KB-aligned LOAD segments (ELF check in CI run 48243383591). The APKs are checked with `zipalign -c -P 16 -v 4` and the ELF check in every CI run; in run 48288739609 all 20 native libraries of the debug and release APKs passed (TEST_PLAN §3.2).
- **Evidence.** FR §5.3; ARCH §5. CameraX release notes and the MediaPipe source were verified.
- **As built in Phase 2** (ARCH §3.4; the signatures below were read from the published 1.7.0 and 1.3.0 classes with `javap` in CI run 48243383591):
  - **Streams.** `Preview` and `ImageAnalysis` on the default front camera, both with the 4:3 aspect-ratio strategy so that the preview shows the analysed field of view. Analysis asks for 640×480 (`ResolutionStrategy`, closest higher then lower), RGBA_8888 output and `STRATEGY_KEEP_ONLY_LATEST`.
  - **Rotation.** The frame is rotated upright as a bitmap before `detectAsync`, as in MediaPipe's own Android sample. `ImageProcessingOptions.setRotationDegrees` is the documented alternative; it was not needed. Landmarks therefore refer to the upright, **unmirrored** image; only the on-screen overlay flips x, because the front preview is mirrored.
    - **Changed in Phase 8: a phone that is flipped over.** After a quarter turn Android rebuilds the screen, and the camera starts with the right rotation. When a phone goes straight from one landscape side to the other (a tablet also from upright to upside down), the window keeps its size and Android need not rebuild anything. Google's guide says: "A DisplayListener lets you update the target rotation of the camera use cases in certain situations, such as when the system doesn't destroy and recreate the Activity after the device rotates by 180 degrees" (Android Developers, 2026bh). EyeAccess had none. After a flip the face would have stood upside down in the analysed picture, and the calibration of the other side would have stayed in use. The camera and the choice of the calibration now follow the display's rotation (`displayRotations`). TP-INST-17 shows it for the calibration; the picture needs a phone (D-15). CameraX 1.7.0 can follow a rotation by itself, but "from device sensors" (Android Developers, 2026i). What counts here is the side that the screen shows, also while Android's rotation is locked.
  - **Frame identity.** Each submitted frame gets a strictly increasing millisecond timestamp, which MediaPipe returns with the result. Latency is measured from the analyzer receiving the frame to the result, per frame.
  - **Delegate.** In Phase 2: GPU first, CPU on failure, both when the model is created and when it fails while running (`createWithFallback`; the error listener switches to the CPU). The class name of a GPU failure is shown to testers (TP-PERF-05).
  - **Changed in Phase 8: the face model starts on the CPU.** A tester can choose the GPU on the tester panel. The choice lasts until the app's process ends, and the fallback works as before.
    - *Why.* On every emulator the GPU fails and the CPU takes over. So every measurement of this project was made on the CPU, and the GPU's path had never run anywhere; on a phone it would have run first. The app can catch an error, but not a crash in a graphics driver, and such a crash would have ended the app each time the camera started. This is a precaution: no crash of this kind has been seen, and a web search found no confirmed report of one for this model.
    - *What supports it.* Google's own sample for this model starts on the CPU too (`FaceLandmarkerHelper.kt` and `FaceLandmarkerViewModel.kt` in `google-ai-edge/mediapipe-samples`, read on 25 December 2026). TP-PERF-05 asks for the faster *stable* processor, and only phones can show which one that is (D-5).
    - *Threads.* The model is now created, replaced and closed on the thread that submits the frames, as the sample asks: "When using [DELEGATE_GPU], callers should invoke this on the same thread that submits frames."
    - *Test.* After its measurements, `CameraTest` chooses the GPU in the release build. The app must say that the CPU took over, and go on processing frames. No emulator can show the GPU itself at work.
  - **Thermal adaptation.** A frame-rate limiter set from the thermal status (API 29+): at most 20, 15 and 10 frames per second at moderate, severe and critical-or-worse. Initial values, to be tuned with the soak test (TP-PERF-03).
  - **Model.** The Face Landmarker bundle (float16, version 1; 3,758,596 bytes; SHA-256 `64184e22…0bc9ff`) is downloaded **at build time** from MediaPipe's model storage, checked against the pinned hash, and stored **uncompressed** in the APK. The app never downloads it; it has no network permission in Phase 2.
  - **Lifecycle.** The camera and the model run only while the camera view is composed and the app is at least STARTED (`repeatOnLifecycle`); leaving the screen or the app unbinds the camera and closes the model.
    - The session runs on `Dispatchers.Main`, not on the composition's frame-clock dispatcher, because it is real-time work driven by CameraX (ARCHITECTURE §3.4). Under the Compose v2 test APIs the composition's dispatcher runs queued work only when a test advances its clock, which kept the session from stopping in two CI runs (PROJECT_PLAN §8.1, item 2).
    - In run 48288739609 the session stopped 103 to 383 ms after the app went to the background, on all three emulators (TEST_PLAN §3.2, TP-INST-05).
  - **Not yet optimised.** Each analysed frame allocates two bitmaps (`toBitmap()` and the rotated copy). If the soak test shows memory churn or jank, the first step is to reuse buffers.
  - **Release build.** MediaPipe 1.3.0 ships no consumer R8 rules. `core/tracking/consumer-rules.pro` keeps MediaPipe's classes and the Flogger backend, and adds two `-dontwarn` rules for protocol-buffer classes that no MediaPipe artifact contains. Run 48276495565 failed without them; run 48278004338 built the release APK with them. Running that APK on a device is still to do (TEST_PLAN TP-REL-03).
  - **Size.** Four ABIs of native libraries make the debug APK 122,943,815 bytes and the unsigned release APK 81,723,907 bytes (run 48288739609). Risk R17 (PROJECT_PLAN §6) records the response: an App Bundle or ABI splits in Phase 8.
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
  - **A label is shown whole, and words are not broken** (added in Phase 8). The size of a key comes from the person's accuracy and not from its label, so the type follows the key: it is measured and made as large as the key allows, on one or two lines. The phone's font size does not change it. Only a suggested word that would need type smaller than 10 dp is shortened, in its middle; accessibility services still read it whole. Until Phase 8 the size was estimated from the number of letters, and on a small phone "Space" was shown as "Spac" above "e" (TEST_PLAN §3.8, TP-UNIT-19 and TP-INST-13).
  - **Buttons, switches and choices grow with their text** and follow the phone's font size (Phase 8). Their type gets smaller only where one word is wider than the control. A word that would then need type under 10 dp, such as a long web address, keeps the normal type and goes on in the next line. A switch stands below its label where it would leave the label less than 7.5 times its type size: on a phone 360 dp wide, the switch and the word "Ανενεργό" left a Greek label 108 dp, and 20 dp at twice the type size (computed from the font's widths).
  - **A phone held sideways keeps the whole keyboard** (Phase 8). In a window lower than 480 dp and wider than high, the texts stand in a column at the left and the keys beside them, 8 to 15 on a page. Stacked as in portrait, there was room for two. The line of state takes up to three lines in that column; in one line it was cut ("English · Charact…"). 480 dp is Android's limit of a "compact height", which it gives for 99.78 % of phones in landscape (Android Developers, 2026be). EyeAccess does not ask for one orientation, because "Some users have their devices mounted in a fixed orientation (e.g. on the arm of a power wheelchair)" (W3C, n.d.a, on success criterion 1.3.4 of WCAG 2.1). Every other screen, and the browser, also puts its controls beside its content there (below).
  - **The keys get their room first, and the texts share the rest** (Phase 8). Above the keys stand *Cancel*, the name of the field, *Speak*, the typed text and the line of state. The keys keep room for two rows of the person's key size. Where the texts could then not keep even one line of what was typed, the keys keep at most half of the height, but never less than two fifths. The texts take what is left, and give way in this order: the typed text shows one line instead of two; the type gets smaller, down to the normal size; the name of the field goes; the line of state goes; both go (`KeyboardRoom`, pure). Accessibility services keep the name. While a question is open, the name and *Speak* make way for it and its answers. Until then the texts came first, and on small screens or in large type there could be no key at all (PROJECT_PLAN §8.9, item 35).
  - **Where not even two keys of the person's size have room,** two smaller ones share the area, side by side if it is at least as wide as high and otherwise one above the other, so that the shorter side of a key is as long as it can be (Phase 8). The line of state, where it has room, says that the keys are smaller than recommended.
  - **The content of every other screen gets its room first too** (Phase 8). The frame that the screens share (`EyeAccessScreen`) always shows *Back* and, where a screen scrolls, the two scroll buttons, because without a touch nothing else leads out of a screen or through it. The title stays above the content only where the content then keeps at least the height of two buttons; otherwise it scrolls with it. In a low window (lower than 480 dp and wider than high) it always does, the scroll buttons stand beside the content on 30 % of the width, and the *Select* bar of scanning stands at the left of the whole screen. Until then the content got what the rest had left: in very large type, or on a phone held sideways, often less than the height of one button, and sometimes nothing (PROJECT_PLAN §8.9, item 37).
  - **So does a web page** (Phase 8). In a low window the browser's buttons stand at the left of the page, over the whole height. They take 240 to 320 dp of the width, and the page keeps 320 dp where the window has room for both. W3C chose that width for content that should not have to be scrolled sideways, as "a reasonable minimum size that authors can achieve" (W3C, n.d.c, on success criterion 1.4.10 of WCAG 2.1). On the smallest phones the page is narrower. Below the page the buttons took most of the little height there is (PROJECT_PLAN §8.9, item 39).
  - **The areas of a page follow the chosen button size** (Phase 8). *Area* offers three rows of two where they fit, and otherwise one or two rows, with three columns if the page is at least 224 dp wide. A cell too narrow for its name shows its number; accessibility services still read the name.
- **Alternatives.**
  - Full QWERTY everywhere: unusable at the expected accuracy.
  - Dasher-style zooming: complex; kept as a Phase 6+ candidate.
- **Consequences.**
  - Layouts must be generated, not fixed.
  - Typing is slower, but errors are fewer.
- **Evidence.** FR §2.3 and §3.5. For the labels: TP-UNIT-19 and TP-INST-13. For the room of the keys and the phone held sideways: TP-UNIT-21 and TP-INST-12. For the room of the other screens: TP-INST-19; of web pages and their areas: TP-INST-09 and TP-REL-03.
- **Review trigger.** Gate G3 results; Phase 4 typing results. For the labels: whether participants can read the smallest type from where they sit (pilot protocol).

## ADR-009: Browser: hardened Android System WebView

- **Status.** Accepted. Amended in Phase 5 by ADR-032: Safe Browsing is off unless the user turns it on, and a hit goes back to safety without a report. The Phase 5 details of the other items are in ADR-029 to ADR-031.
- **Context.** The gaze UI must overlay and control the page. The brief requires WebView security and forbids disabling certificate validation.
- **Decision.**
  - Use `WebView` with AndroidX Webkit 1.18.0, hardened as in ARCH §11:
    - no JavaScript bridge;
    - file and content access off;
    - a scheme allowlist;
    - certificate errors always cancelled;
    - mixed content never allowed;
    - Safe Browsing with back-to-safety, **off unless the user turns it on** (ADR-032, Phase 5);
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
  - The WebView version depends on the device and updates itself. The About screen shows the WebView package and version (`WebViewCompat.getCurrentWebViewPackage`, Phase 5), so device results can record it.
  - Some sites will not work well. Synthetic input reliability is risk R7.
- **Evidence.** Android Developers (2026h, 2026m); FR §4.2.
- **Review trigger.** The Phase 5 spike finds that WebView cannot accept reliable input; or there is a security finding.

## ADR-010: In-app first; system-wide control only as a Phase 7 experiment

- **Context.**
  - Controlling other apps needs an AccessibilityService or an IME.
  - Both carry Play-policy obligations (secondary sources when this was written; read from the primary text in Phase 7, ADR-044) and unresolved background-camera questions (answered on emulators in Phase 7, ADR-045).
- **Decision.** The MVP (Phases 1–5) works only inside EyeAccess. Phase 7 holds spikes for:
  - (a) an AccessibilityService pointer, following the Gameface pattern;
  - (b) an IME.

  Each is labelled experimental, with a go/no-go after reading the primary policy text.
- **Alternatives.** Building on an AccessibilityService from the start: higher policy and technical risk before the core is proven.
- **Consequences.**
  - Users cannot control other apps with EyeAccess in the MVP.
  - First-run setup needs help (risk R4).
- **Outcome (Gate G7, 22 December 2026).** Neither option goes into the Phase 8 release, so this decision stands for the release. Afterwards the accessibility-service pointer may be developed further under stated conditions, and the IME only together with it (PROJECT_PLAN §8.8; ADR-046; ADR-047).
- **Evidence.** FR §5.2 and §5.3; ARCH §20.
- **Review trigger.** The MVP passes Gate G5, the owner wants system-wide control, and the Gate G7 conditions are met.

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
- **Phase 2.**
  - `:core:tracking` and `:feature:calibration` were added. `:feature:calibration` arrived one phase early, for the camera setup screen. It does **not** depend on `:core:tracking`: it uses the `FaceTracker` port, and `:app` passes the camera view in as a composable parameter, so rule R-1 holds (ARCH §3.4).
  - An included build, `build-logic/`, holds two Gradle plugins with a single purpose each (ADR-020 and the model download). They are not convention plugins; shared module configuration is still written out in each module.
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

**Phase 2.** MediaPipe Tasks creates a usage-statistics logger for every task and sends its reports through Google's data-transport library. EyeAccess turns this off at build time and removes the transport libraries (ADR-020). The Phase 2 app still requests no network permission; the only permission it requests is `CAMERA` (TEST_PLAN TP-PRIV-01).

**Phase 8.** The rules were checked on the release build itself (TP-REL-05, TEST_PLAN §3.8). The review found three things that the earlier phases had missed:

- Android can read an app's screens for its own AI features. EyeAccess now turns that off (ADR-048).
- Android's browser component tells every website the app's identifier. That cannot be avoided without breaking pages, so the privacy policy says it (ADR-051).
- MediaPipe's native library holds a second usage logger. EyeAccess does not start it, and nothing it could send was seen (ADR-020).

The privacy screen has become the complete privacy policy (ADR-051).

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
- **Outcome of the licence review (Phase 4, 9 December 2026; [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md)).**
  - **Used:** FrequencyWords 2018 `en_50k.txt` and `el_50k.txt` (OpenSubtitles-derived; content CC BY-SA 4.0 by its README), pinned to commit `525f9b5` and SHA-256, downloaded at build time and shipped **unmodified** with attribution. Filtering (letters only, tokeniser fragments, a profanity blocklist) happens on the device, in memory, so no adapted list is distributed.
  - **Not used:** the Hunspell dictionaries (no frequencies; el_GR is MPL 1.1/GPL 2.0/LGPL 2.1) and wordfreq (its author asks that its data not be converted).
  - **Not verified here:** the CC BY-SA 4.0 legal code and the OPUS terms; both hosts are blocked in this environment. Decision D3 (legal confirmation) stays open until before public release.
- **Review trigger.** D3's legal confirmation; a change of the lists' licence; a proposal to learn typed words.

## ADR-017: Build verification in GitHub Actions

- **Context.**
  - The cloud session has no Android SDK.
  - It cannot reach `dl.google.com` (Google Maven and SDK downloads), so it cannot build the Android modules.
  - The brief requires keeping the project compiling and not skipping tests.
- **Decision (accepted for Phase 1; option A, by assumption).**
  - The Phase 1 instruction offered three routes:
    - **A**: a GitHub Actions workflow on this repository;
    - **B**: a local Android Studio build by the owner;
    - **C**: allowlisting `dl.google.com` for the session environment.
  - The reply "Continue" chose none of them. **Option A was assumed**, because it is the only route that produces a build log without the owner's computer or a change to the environment. The owner can revoke it at any time by disabling the workflow or deleting the file.
  - The workflow is `.github/workflows/eyeaccess-android.yml`. It runs on pushes and pull requests that touch `eyeaccess/**` or the workflow itself, and on manual dispatch.
  - **Job `build`:**
    - JDK 17;
    - a checksum check of the Gradle wrapper JAR;
    - Gate G1: `./gradlew --stacktrace --continue assembleDebug testDebugUnitTest lintDebug :core:model:test :core:engine:test`;
    - annotations for compiler diagnostics, unit-test results and lint findings;
    - the privacy audits TP-PRIV-01, TP-PRIV-02 and TP-PRIV-05;
    - an informational R8 release build;
    - reports, logs and APKs uploaded as an artifact kept for 14 days.
  - **Job `instrumented`:**
    - KVM enabled;
    - installs `system-images;android-28;google_apis;x86` with `sdkmanager --install` and accepts **that package's licence only**. The runner image had not accepted it: run 48197126047 failed in `:app:api28Setup` with `LicenceNotAcceptedException`. The sdkmanager guide gives command-line acceptance as the route for CI servers. The licence that sdkmanager shows for this package is `android-sdk-arm-dbt-license`, whose text is the Android Software Development Kit License Agreement; the full text is printed in the step's log. The same command also installed an Android Emulator package, and no other licence prompt appeared (run 48230691601);
    - Gradle-managed emulators with a Pixel 2 profile: API 28 (x86) and API 36 (x86_64), run with `api28DebugAndroidTest` and `api36DebugAndroidTest` and `--continue`. The API 36 image's licence was already accepted on the runner;
    - annotations for the test results, and the full text of each failing test in the job log.
  - **Phase 2 additions** (9 December 2026; the same option A assumption):
    - `build`: the gate command is unchanged and now runs the Phase 2 tests too. The release build with R8 is now required, not informational. When R8 writes suggested rules, the job prints them. TP-REL-02 checks both APKs with `zipalign -c -P 16 -v 4` and `scripts/check_16kb_alignment.py`.
    - New job `facts` ("Dependency facts"): reads the published MediaPipe and CameraX artifacts for the versions in the version catalog, and prints their ABIs, alignment, R8 rules, manifests, dependency history and selected class signatures (`scripts/probe_dependency_facts.py`). It changes nothing in the build.
    - `instrumented`: also prints the camera and face-model measurements that the emulator tests write to logcat.
    - New job `instrumented-16k`: installs `system-images;android-36;google_apis_ps16k;x86_64` (revision 7) with the same `sdkmanager --install` command as the API 28 step, and runs the instrumented tests on the `api36ps16k` device (`FORCE_16KB_PAGES`). Until it has proved stable, it may fail without failing the run (`continue-on-error`). In run 48278004338 sdkmanager showed no licence prompt for this image: the licence it needs had already been accepted on the runner, so this job accepts nothing new.
    - Both emulator jobs also print the camera library's log lines from the background-stop test (`CameraSetupTest` step 2), without their stack frames, and the test's own stop timings. If a stop times out, the test also prints the stacks of the main, camera and analysis threads. These are emulator logs of states and counts; they contain no images.
  - The workflow has only `contents: read` permission. It uses no secrets and signs nothing.
- **Alternatives.**
  - B and C remain available.
  - B is needed in any case from Phase 2, for measurements on physical devices.
- **Consequences.**
  - The repository is public, so runs on standard GitHub-hosted runners are free of charge.
  - The session reads the results through the GitHub API: check-run annotations and job logs.
  - CI cannot replace physical devices with a real camera and a real face (Phase 2 onwards).
  - The workflow accepts the Android SDK licence of one emulator system image (`android-sdk-arm-dbt-license`) on the owner's behalf, under the same option A assumption. The owner can read the licence text in the job log and remove the step. Without that step, API 28 runs only on a machine where the licence has been accepted.
  - Because the repository is public, the CI logs are public too. They contain build output only, and the workflow uses no secrets. The logs of run 48230691601 were searched: they contain no email addresses, and the only account name in them is the repository path, which is public anyway.
- **Evidence.** The CI runs listed in PROJECT_PLAN §8.2 (Phase 1 checkpoint). Gate G1 passed in run 48230691601 (commit `bba4c28`): both jobs succeeded. The Phase 2 runs are listed in PROJECT_PLAN §8.1; all four jobs passed in run 48288739609 (commit `278ba9b`).
- **Review trigger.** The owner objects to CI on this repository, or chooses B or C.

## ADR-018: Code licence and application identity

- **Context.** The repository's licensing and the app's store identity are the owner's decisions.
- **Decision (proposed).**
  - Code licence (still open): **Apache-2.0** is proposed. This is compatible with MediaPipe, and the NOTICE obligations are clear.
  - Application ID: `io.github.xman70.browser`, **decided by the owner on 29 December 2026**; before that, the placeholder `com.example.eyeaccess`. The owner has no domain name and chose the GitHub account's name, knowing that every website opened in the app can see it, for every user (ADR-051). It can still change until the first upload, and never after it.
  - App name: **LookPilot**, chosen by the owner on 29 December 2026; the working name was "EyeAccess". A web search found no app with this exact name, which is not a trademark check: that check, on Google Play and in a trademark register, is still needed before release. Users, testers and Google Play see the new name. The project, its folders, its Kotlin packages and the records of Phases 0 to 8 keep the working name, because no user sees them.
- **New facts from Phase 8 (23 December 2026).**
  - The application ID is permanent from the first upload, internal test included: "Package names for app files are unique and permanent, so name them carefully. Package names can't be deleted or re-used." (Google Play Console Help, n.d.o).
  - **Every website that the user opens can read it** (ADR-051). An ID with "eye", "access" or a health word tells each website that its visitor probably has a disability. **Advice: choose a neutral ID**, from a domain name that the owner controls. The name shown on Google Play and on the phone can still say what the app does.
  - Since 30 September 2026 Google registers each application ID to a verified developer (n.d.n).
  - The ID now stands in one place, `config/publisher.json`, with the developer's name, contact and policy address (decision D8).
- **Alternatives.** GPL-3.0 (copyleft); proprietary.
- **Consequences.** Third-party notices must be shipped: the MediaPipe NOTICE and the model card terms.
- **Review trigger.** The owner decides. It was meant to be decided before Phase 8, which started without it; it is needed before the first upload ([RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) §2).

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
- **Consequences.**
  - **Confirmed in Phase 1.** The artifacts are `androidx.navigation3:navigation3-runtime` and `androidx.navigation3:navigation3-ui`, version 1.2.2 (Navigation 3 release notes; API reference), and both resolved in CI (TP-PRIV-02 dependency listing).
  - The APIs used, checked in the API reference, are:
    - `rememberNavBackStack(vararg elements: NavKey)`, returning `NavBackStack<NavKey>`, which saves the stack across configuration changes and process death. Every destination is therefore a `@Serializable` object that implements `NavKey`.
    - `NavDisplay(backStack, onBack: () -> Unit, transitionSpec, popTransitionSpec, predictivePopTransitionSpec, entryProvider)`.
  - The app never lets the back stack become empty: `pop()` keeps the last entry, and `resetTo()` adds the new root before removing the old entries.
  - With reduced motion on, all three transition specs are `EnterTransition.None togetherWith ExitTransition.None`.
  - **Entry content reads current state, never a captured value.** Each destination's content is built inside the `entryProvider` lambda. A value from outside the entry, such as the settings, must be read there through a `State` (`rememberUpdatedState`), not used as the plain value it had when the entry was built.
    - **Found in Phase 1.** An open Settings screen kept showing the old dwell time after it was changed (CI run 48228211826, on both emulators).
    - **Fixed** in `bba4c28`, which reads the settings through `rememberUpdatedState`. Confirmed in run 48230691601: the test first checks that the new value is stored and then that the screen shows it.
    - **Limit.** The cause is inferred from this behaviour; the Navigation 3 documentation does not state it.
- **Review trigger.** A Navigation 3 release that changes these signatures. Phase 1 found one problem, in the app's own use of the entry provider; it is fixed and described above.

## ADR-020: MediaPipe without usage logging: its own no-op logger, set at build time; data transport and LiteRT-LM excluded

- **Status.** Accepted (Phase 2).
- **Context.**
  - MediaPipe Tasks creates a usage-statistics logger for every task. In tasks-core 1.3.0, `TaskRunner.create` calls `TasksStatsLoggerFactory.create(Context, String, String)`, which returns a `TasksStatsProtoLogger`.
    - From its class file, that logger builds MediaPipe logging protocol buffers. They record session start, end and clone events and invocation reports: input type, counts, dropped frames and elapsed time. They also record error codes with details. Each report carries the app's identifier and version and the MediaPipe version.
    - It sends them through Google's data-transport library (the CCT backend, which posts to Google's Clearcut service).
    - Source: `javap` of the published classes, their string constants and their method references, in the CI dependency-facts job (run 48243383591).
  - tasks-core 1.3.0 declares the data-transport libraries as dependencies: `transport-api` 3.0.0, `transport-backend-cct` 3.1.0 and `transport-runtime` 3.1.0. So does every tasks-core release from 0.10.26 to 1.3.0, 16 releases in all (same job, POM dependencies).
    - Their manifests add `INTERNET` and `ACCESS_NETWORK_STATE`, plus an upload service and scheduler components.
    - They also bring `com.google.firebase` encoders, which are on the TP-PRIV-02 deny-list.
  - The public options of 1.3.0 (`BaseOptions`, `FaceLandmarkerOptions`) have no setting that turns the logger off.
  - The brief says "Do not record user activity". ADR-015 rules out analytics and any data flow without consent.
  - Separately, tasks-vision 1.3.0 declares LiteRT-LM 0.18.0, a runtime for language models. Every tasks-vision release since 1.1.0 declares it.
    - Its native library is about 22 MB (arm64-v8a) and 26 MB (x86_64).
    - One class in tasks-vision refers to it; face landmarking does not use it.
  - MediaPipe ships a no-op logger with the same `create` signature, `TasksStatsDummyLogger`.
- **Decision.**
  1. **Use MediaPipe's own no-op logger.** The `build-logic` plugin `eyeaccess.mediapipe-no-telemetry` is applied to `:app`.
     - It uses the Android Gradle plugin's instrumentation API (`transformClassesWith`, scope `ALL`).
     - It replaces the body of `TasksStatsLoggerFactory.create(Context, String, String)` with `return TasksStatsDummyLogger.create(context, taskName, runningMode)`.
     - Both descriptors were checked with `javap`. If the class is present but the method is not, the build fails, so an upgrade cannot quietly undo this.
  2. **Exclude both dependency groups.** `com.google.android.datatransport` and `com.google.ai.edge.litertlm` are excluded from the MediaPipe dependency of `:core:tracking` and from the test-only MediaPipe dependency of `:app`.
     - Both groups are on the TP-PRIV-02 deny-list.
     - R8 is told not to warn about their packages, and keeps `com.google.mediapipe.**`.
  3. **Check it on every CI run:**
     - `FaceModelTest` (instrumented) checks three things:
       - `TasksStatsLoggerFactory.create` returns a `TasksStatsDummyLogger`;
       - three data-transport classes are absent;
       - `liblitertlm_jni.so` cannot be loaded.
     - The manifest audit (TP-PRIV-01) allowed only `CAMERA` until Phase 5. Since then the browser needs `INTERNET`, so this audit alone would no longer notice the transport library.
     - The dependency audit (TP-PRIV-02) rejects both groups.
     - Since Phase 8, the native-library audit and the packet counter on the release build (below).
  4. **Licence.** MediaPipe is distributed under the Apache License 2.0, whose section 4(b) asks that modified files carry prominent notices that they were changed.
     - The About screen says that EyeAccess changes one MediaPipe class when the app is built so that its usage statistics are never collected.
     - This record and the README describe the change, and the third-party notices for release (TEST_PLAN TP-REL-04) must state it too.
- **Alternatives.**
  - **Exclude the transport libraries but leave the factory as it is.** `TasksStatsProtoLogger` would then fail with a missing class inside `TaskRunner.create`. Whether MediaPipe catches that is not documented. Rejected.
  - **Keep the libraries and remove only the `INTERNET` permission.** The transport runtime would still schedule uploads, and its manifest shows a job service and alarm receiver for this. By the library's design it would also keep the reports on the device until they could be sent. That would be recorded user activity. Rejected.
  - **Build MediaPipe from source without the logger.** A Bazel and NDK build of a large C++ project, and the project would lose Google's release builds. Rejected for now.
  - **A different face-landmark library.** ADR-003 chose MediaPipe for its iris landmarks and its documentation; the alternatives considered there are no better on telemetry.
- **Consequences.**
  - MediaPipe creates no usage reports in EyeAccess, and nothing can send them.
  - The APK no longer carries the LiteRT-LM libraries.
  - Every MediaPipe upgrade must be checked again against: the factory method, the dependency list (the CI dependency-facts job prints it), and `FaceModelTest`.
  - The build depends on the Android Gradle plugin's public instrumentation API.
- **Phase 8: the native library has a logger of its own.** The audit of the release build read what MediaPipe's native library contains:
  - The address `https://play.googleapis.com/log`, an HTTP client and a store for log events in files: Google's usage logger for MediaPipe's C++ tasks.
  - EyeAccess does not start it, as far as MediaPipe's public source shows (v1.3.0). Only the C++ `TaskRunner` creates that logger (`task_runner.cc`). The Java face landmarker runs a `Graph` and uses the Java logger that EyeAccess replaces (`TaskRunner.java`), and none of the native functions that Java can call reaches the C++ `TaskRunner`. Google builds the published library itself, so this is a conclusion from the source, not a proof about the binary.
  - The library imports no function that opens a connection, sends, receives or looks up a host name (CI run 51413585631: "20 native libraries read; none imports a function that opens a connection, sends, receives or looks up a host name").
  - **What counts is what happens:** the release check counts the packets that the app sends while its camera, its face model and its keyboard are in use, and the browser is not. It saw none on any emulator, in 13 to 49 minutes of use (CI run 52566583198); the same counter rose as soon as a web page was opened.
- **Phase 8: consent.** MediaPipe's notice says: "You are responsible for obtaining informed consent from your app users about Google's processing of MediaPipe metrics data as required by applicable law." EyeAccess asks for none because it sends none. If an upgrade ever made that impossible, MediaPipe could not be used without the user's opt-in.
- **Evidence.**
  - CI dependency-facts job, run 48243383591: `javap` of the MediaPipe classes, the POM dependencies of each MediaPipe release from 0.10.26 to 1.3.0, and the library manifests.
  - `FaceModelTest` results (TEST_PLAN §3.2, TP-INST-08): all five tests passed on API 28, API 36 and the 16 KB emulator in run 48288739609. `TasksStatsLoggerFactory.create` returned a `TasksStatsDummyLogger`, the data-transport classes were absent, and `liblitertlm_jni.so` could not be loaded.
- **Review trigger.**
  - Any MediaPipe upgrade.
  - A MediaPipe option to turn usage logging off: use it and remove the rewrite.
  - A failure of `FaceModelTest`, TP-PRIV-01, TP-PRIV-02 or TP-PRIV-04.

## ADR-021: Gaze model: ridge regression chosen by leave-one-target-out cross-validation and the one-standard-error rule

- **Status.** Accepted in Phase 3. It rests on synthetic tests only until the pilot (docs/PILOT_PROTOCOL.md) gives real data. Until Phase 8 it had run in unit tests only: in the app, no calibration could finish (PROJECT_PLAN §8.9, item 24).
- **Context.** Nine calibration targets give few independent points. A model with too many terms fits the calibration and fails elsewhere; ARCHITECTURE §8 left the model order and the penalty open.
- **Decision.**
  1. Features per frame: the iris position relative to the eye corners, in eye widths, averaged over both eyes; the iris centre landmark and the mean of the four iris-edge landmarks are tried separately.
  2. Candidate terms per axis: linear or quadratic in the iris position, each optionally with head yaw, head pitch and face position. A candidate is eligible only if the number of targets minus one is at least its number of coefficients, so with nine targets the quadratic model with head terms (10 coefficients) is never fitted.
  3. Weighted ridge regression (Hoerl and Kennard, 1970) on standardised terms with an unpenalised constant; each target weighs the same in total, however many frames it gave.
  4. The penalty λ (13 values from 10⁻⁴ to 100) and the terms are chosen by leave-one-target-out cross-validation. Among candidates whose cross-validated error is within one standard error of the best, the simplest, then the most penalised, is taken (Hastie, Tibshirani and Friedman, 2009, §7.10).
  5. Before fitting, frames more than 2.5 scaled median absolute deviations from their target's median are dropped (Leys et al., 2013).
  6. Quick recalibration fits only a shift or an affine correction of the output, chosen the same way.
- **Alternatives.** A fixed quadratic model (overfits with nine targets); a CNN appearance model (ADR-003: research track only); more calibration targets (longer and more tiring for the intended users; revisit with pilot data).
- **Consequences.** The fit is deterministic and cheap (milliseconds). Whether head terms help without a head-movement calibration step stays open until TP-ACC-04.
- **Evidence.** TP-UNIT-02 (TEST_PLAN §3.3): recovery of known linear and quadratic mappings, refusals, the penalty on collinear features and the selection rule.
- **Review trigger.** Pilot results: if validation errors are much larger than cross-validated errors, revisit the features and the target layout.

## ADR-022: Background gaze session: image analysis only, no preview, only while a profile is active, eye control is on and the app is visible

- **Status.** Accepted in Phase 3; amended in Phase 4 (the eye-control switch) and in Phase 8 (head control and the switch; the screen stays on; the pointer during a calibration).
- **Context.** In Phase 2 the camera ran only while the camera setup screen was shown, with a preview. Gaze control needs frames on every screen. A preview use case whose surface is never provided may keep CameraX from starting the capture session.
- **Decision.** `GazeCameraSession` runs the tracker with image analysis only while a calibration profile fits the window (or the calibration screen is shown), the camera permission is granted and the app is at least started. While a camera preview is on screen, the background session stops and the preview screen runs the camera with a preview; the camera restarts briefly at each switch. The app's own pause control and Android's camera indicator show that the camera is in use.
- **Phase 4 amendment: the eye-control switch.** The session also needs eye control to be on. *Settings → Use eye control* turns it off after a warning whose first choice is the harmless one (*Keep eye control on*). Off stops the session, hides the gaze cursor and the pause button, and keeps every calibration. Gaze cannot turn it on again, so the warning says that someone must touch the switch or calibrate again; saving a new calibration turns it on. Camera setup, calibration and the accuracy check still use the camera while eye control is off. The setting is a new key with a default (on) in the settings file, so settings written by Phases 1 to 3 keep eye control on.
- **Phase 8 amendment: head control and the switch.** Setting up head control turns eye control on, as saving a calibration does. If head control is not kept (ADR-037), eye control goes back to what it was before. Until then the setup left eye control off: there was no pointer to select *Keep head control* with, so the app went back to eye gaze after 20 seconds. While eye control is off, *Control methods* now says so and offers to turn it on; that starts the camera again if a calibration or head control is set up. The warning before the switch goes off now says that head control and scanning stop with it; it used to speak only of the gaze cursor, so someone who points with the head could have given up the only pointer without knowing it. Tests: `SettingsTest` (`:core:model`), `ControlMethodsTest`, and in the release build `HeadControlTest` (TEST_PLAN §3.8).
- **Phase 8 amendment: the screen stays on.** Android turns the screen off when nobody has touched the phone for the time set in its settings, and a selection with the eyes or the head is no touch. The phone then locks, and a person who cannot touch it cannot get it back. So EyeAccess keeps the screen on for as long as the camera follows the eyes or the head: while there is a pointer, also a paused one (it is resumed by looking, ADR-023), during a calibration, and on the screens that use the camera themselves. Compose's `Modifier.keepScreenOn()` does it. It needs no permission, and "it keeps the screen on only while your app's window is visible" (Android Developers, 2026bg). Without a pointer, or with eye control off, Android's own time applies. From Phase 3 until Phase 8 only *Camera setup* and the first page of the calibration did this. No test could show it, because every test tool of this project tells Android to keep the screen on. Tests: TP-INST-14 in the app, and in the release build `HeadControlTest`, which leaves the phone untouched under Android's own rule.
- **Phase 8 amendment: the pointer during a calibration.** The pointer, the pause button, the scanning highlight and the *Select* bar are hidden only while the calibration shows its targets, which the eyes must follow undisturbed. Until then they were hidden on all its pages, also on those with *Start*, *Save and use* and *Back*. Someone who pointed with the head, or with an earlier calibration, saw no pointer there although dwell still selected; and scanning stopped, so someone who selects with a switch could neither start a calibration nor leave the screen. A rest reminder now waits only for the targets too. Test: TP-INST-16 makes a calibration and saves it with the pointer alone.
- **Alternatives.** Binding and unbinding the preview inside one session (fewer restarts, but more paths through CameraX state that CI cannot exercise with a face); a foreground service (gaze outside the app is out of scope, and it would keep the camera on in the background). For the switch: an *off* choice next to the pause button (one dwell could leave a gaze-only user without control); an automatic switch-off after inactivity (the user could not turn it on again alone); Android's camera permission only (revoking it ends the app's process, and it is harder for a carer to find). For the screen: letting it go dark after some minutes without a face (someone who slept, looked away or was moved would come back to a dark, locked phone); asking the helper to set Android's longest time (it ends too, and it would apply to every other app). Android's guide advises keeping the screen on "for as short a time as possible" (2026bg), so dimming it while no face is seen would be a sensible next step; it is not built.
- **Consequences.** No camera image is ever kept or sent. It is shown only on the camera setup screen and on the calibration intro, which share the positioning panel (ARCHITECTURE §8 step 1). Because the camera restarts when the intro's preview hands over to the background session, calibration targets use only frames analysed after they appear, and a run stops with a message after 10 s without a frame. Battery use while gaze is active is the Phase 2 analysis cost (TP-PERF-03 on devices still open). Since Phase 4 the eye-control switch stops the camera while keeping the calibration; the privacy screen names it, and Android's camera permission remains a second way. A user who relies on gaze alone needs help to turn eye control on again, which the warning states. Since Phase 8 the camera and the screen run until EyeAccess is left, eye control is turned off or someone locks the phone; the setting says that this uses more battery. EyeAccess cannot unlock a phone; the welcome screen tells helpers so. CameraSetupTest step 5 shows on an emulator that the switch stops the background session and that turning it on starts it again.
- **Review trigger.** Device tests showing restart delays that disturb users, or a CameraX change to preview-less sessions; Phase 6 feedback on who turns eye control off and how it gets turned on again.

## ADR-023: Pause keeps the camera on; only Resume reacts to gaze

- **Status.** Accepted in Phase 3.
- **Context.** A user who cannot touch the screen must be able to stop gaze selection (reading, resting, talking) and to start it again alone.
- **Decision.** Pause keeps tracking, and nothing but the Resume button can be selected; the cursor stays visible. Resume is a dwell target in the same place and needs one and a half times the dwell time.
- **Changed in Phase 8: the dwell engine itself knows about the pause.**
  - Up to and including version 0.8.1 the app took the point out of every sample outside the Resume button. The engine lets a target answer again only after the pointer was seen elsewhere, and a sample without a point counts as a blink, not as a look elsewhere (ADR-007). After a pause by dwell it therefore waited for ever, and Resume did not answer until the camera had lost the face once.
  - Now every sample reaches the engine. Its `PauseController`, there since Phase 1 but used by no screen, lets only a target with the role `PAUSE_TOGGLE` answer while paused. The app tells it about a pause by touch (`InteractionHost`, `paused`).
  - Resting on the button after a pause does not switch it back: it answers again after a look elsewhere, and a blink is none. TP-UNIT-04, TP-INST-16 and `GazeTargetOnDeviceTest` check this.
- **Changed in Phase 8: the button covers no other control.**
  - It lies over the top right of every screen. "Παύση ελέγχου με το βλέμμα" made it so wide that on a phone 360 dp wide it covered about 88 % of the width of Back, and it overlapped Back on every phone narrower than about 445 dp (computed from the font's widths). In every language it lay over two cells of the selection test.
  - It now reads only **Pause** or **Resume** ("Παύση", "Συνέχιση"). Accessibility services read what is paused: "Pause eye control" or "Pause head control" (ADR-037).
  - It and the control at the top left (Back, Cancel or End) each take at most half of the width, whatever the language and the type size. No other control stands or scrolls under it: the cells and the reading text of the selection test, the buttons of Home, and the keys and answers of a phone held sideways begin below it. A new tab's page, the notices and the questions of the browser begin below it, or beside it on a phone held sideways.
  - Web pages are still drawn under it. *Links* and *Area* reach what it covers.
  - The title of Home is no control and can still reach under it in large type, from about 1.5 times the normal size (computed).
  - TP-INST-13 checks this on the screens of the app, in both languages, and in Greek at twice the type size.
- **Alternatives.** Turning the camera off (the user could not resume without help); a blink or gesture to resume (blinking is never the default selection method).
- **Consequences.** Paused gaze still uses the camera and battery, and since Phase 8 it keeps the screen on (ADR-022): Resume can be selected only on a screen that is lit. Midas-touch risk while paused is limited to one button in a corner.
- **Review trigger.** TP-UX-01 and Phase 6 feedback on accidental resumes; participants who do not understand what "Pause" pauses.

## ADR-024: Live cursor without fixation gating; I-DT only for validation

- **Status.** Accepted in Phase 3; to be reviewed with TP-UX-01 results.
- **Context.** A fixation filter (I-DT; Salvucci and Goldberg, 2000) would hold the cursor still during fixations but adds at least its minimum duration of delay to every movement, and the dwell engine already has a magnetism radius and hysteresis.
- **Decision.** The live pointer is the 1€-filtered estimate (Casiez, Roussel and Vogel, 2012) with a blink gate, clamped to the window. I-DT is used only to find the stable part of each validation target for the accuracy report.
- **Consequences.** The cursor follows saccades at once; jitter is handled by the filter and dwell hysteresis. If TP-UX-01 shows many timeouts from jitter, gating can be added behind a setting.

## ADR-025: Calibration storage: parameters only; replay traces kept outside the repository

- **Status.** Accepted in Phase 3.
- **Context.** ADR-015 forbids storing images; calibration samples (per-frame features) describe how a person's eyes moved and are not needed after fitting. TEST_PLAN TP-REPLAY-01 planned landmark traces as repository fixtures, but git history makes deleting a person's data on request impractical.
- **Decision.** The calibration file holds, per display rotation, only: window size, density and rotation; the model's terms, penalty, standardisation and coefficients; the output correction; the openness baseline; the validation summary numbers; the creation time and app version. It is versioned; unknown versions and invalid models are replaced and the user is told. Delete-all removes it. Replay traces stay outside the repository and are passed to the test by path; the harness is skipped without them.
- **Consequences.** A recalibration cannot reuse earlier samples. A calibration is used only on the side of the screen that it was made for; since Phase 8 that also holds when a phone is flipped straight from one landscape side to the other (ADR-006). TP-REPLAY-01 gains expected-output comparisons only when consenting team members' traces exist; the format is defined in `ReplayTest`.

## ADR-026: Keyboard layouts: generated alphabetical pages; phone-keypad letter groups at Level B

- **Status.** Accepted in Phase 4; to be reviewed with TP-UX-02 results.
- **Context.** Keys must be as large as the validated accuracy requires (ADR-008), so a phone shows few keys at a time, and how many depends on the person. A fixed layout such as QWERTY cannot be re-cut into any number of columns without losing its order, and its value (touch-typing memory) does not carry over to gaze. Greek needs the tonos and the dialytika.
- **Decision.**
  - The engine (`KeyboardLayouts`) generates the keys in order of importance: up to three word suggestions, the letters, Space, Delete, Done, Shift, Accent (Greek, Level A only), a symbols group chosen for the field kind, a digits group, Language and Clear. `AdaptiveGrid` sizes the grid from the calibration's recommended pitch (1.2 cm, the smallest, without a calibration) and the keys are cut into pages of that many cells; every page then ends with *More*.
  - Letters are in **alphabetical order**, so that they read the same at any number of columns.
  - **Level A** gives every letter its own key and is used only when every main key fits on one page; otherwise **Level B** groups the letters as phone keypads do (English `abc def ghi jkl mno pqrs tuv wxyz`; Greek `αβγ δεζ ηθι κλμ νξο πρσ τυφ χψω`). The first selection opens the group as large keys, the second types the letter.
  - At Level B each Greek vowel is followed in its group by its marked forms (α ά, ι ί ϊ ΐ), so every letter, marked or not, takes at most two selections (TP-UNIT-07). At Level A the Accent key composes with the next vowel (`GreekRules`); a word-final σ becomes ς when the word ends.
  - Passwords and web addresses get no suggestions; passwords are masked in the preview, hidden from accessibility services and typed in a secure window (`FLAG_SECURE`).
- **Alternatives.** QWERTY (familiar, but its rows do not fit at gaze pitch and break when re-cut); frequency-ordered or optimised layouts (fewer selections per character in theory, but unfamiliar; a Phase 6 option if TP-UX-02 is slow); Dasher-style continuous entry or scanning (the Phase 6 fallbacks of Gate G4, PROJECT_PLAN §4).
- **Consequences.** A letter costs one selection at Level A and two at Level B, plus *More* when its key is on another page; TP-UX-02 measures the real cost as selections per character (ADR-028). The Greek groups take the alphabet in threes; they were not checked against a published keypad standard. The document to check is ETSI ES 202 130, on letter assignments to the 12-key telephone keypad (not read: www.etsi.org is not reachable from this session). The level follows the screen and the pitch, not the user's choice; a manual override can be added if TP-UX-02 shows the need.
- **Review trigger.** TP-UX-02 speed below Gate G4, or participants' comments on finding letters.

## ADR-027: Text entry: one request at a time through `TextEntryRequester`, served by a full-screen keyboard route

- **Status.** Accepted in Phase 4.
- **Context.** Feature modules may not depend on each other (ARCHITECTURE R-4), yet the browser (Phase 5) and the keyboard practice screen need typed text. Navigation 3's `NavDisplay` removes the screens below the top entry from composition, so a coroutine started in a screen's composition is cancelled when the keyboard opens over it. Typed text must never reach saved state or storage (ADR-015).
- **Decision.**
  - `:core:model` defines `TextEntryRequester` (`suspend fun requestText(TextEntryRequest): TextEntryResult`), with a request carrying the field's label, kind (text, search, web address, password), initial text, language and maximum length, and a result that is `Done(text)` or `Cancelled`.
  - `:app` implements it with `TextEntryCoordinator`, which holds at most one pending request; a new request ends the previous one as `Cancelled`. While a request is pending, the navigation shows the keyboard route on top; when it ends, the route is removed. Back on the keyboard cancels, asking first if the text was changed.
  - Callers launch requests from the application's UI scope (`AppContainer.uiScope`, main thread), never from a screen's composition, so a request survives the keyboard covering its screen.
  - The text lives only in the keyboard's state while it is open and then in the caller's field; the route key holds no text, so nothing typed enters the saved back stack.
  - *Changed in Phase 8.* The open request holds its keyboard (`OpenKeyboard`), so that a half-typed text is still there when Android rebuilds the screen, as it does when the phone is turned. Before, the keyboard began again with the request's first text, and minutes of typing by gaze were lost. The text is in memory only, as before, and it goes with the request: closing the app now ends an open request (`KeyboardTest`).
- **Alternatives.** A keyboard drawn inside each screen (every feature would depend on the keyboard); passing the text back through the back stack (it would be saved with the navigation state); a system input method (Phase 7 experiment, ADR-010).
- **Consequences.** One keyboard at a time. If the process ends while the keyboard is open, the request and its text are lost and the restored keyboard route is removed. Phase 5 must launch page-field requests the same way and handle `Cancelled`.
- **Review trigger.** A need for two text fields at once, or the Phase 7 input-method experiment.

## ADR-028: Typing-test measures from counts and times only, shown on screen; the MSD error rate bounds the not corrected error rate

- **Status.** Accepted in Phase 4; awaits the TP-UX-02 pilot.
- **Context.** Gate G4 asks for at least 3 words per minute with at most 5 % uncorrected errors. The established analysis of corrected and not corrected errors classifies every keystroke of the input stream (Soukoreff and MacKenzie, 2003; Wobbrock and Myers, 2006), which requires recording the text as it is typed; the brief forbids recording user activity and collecting typed text (ADR-015). The input-stream paradigm also does not fit features such as word prediction (Zhang and Wobbrock, 2019), which this keyboard has.
- **Decision.**
  - For each phrase, `TypingTrial` keeps counts and monotonic times only and computes: words per minute, (|T| − 1) / S × 60 / 5 (as given by Wobbrock and Myers, 2006); selections per character, |IS| / |T|, counting every selection except Done (Soukoreff and MacKenzie, 2001); the MSD error rate of the final text, MSD(P, T) / max(|P|, |T|) (Soukoreff and MacKenzie, 2001); and the number of corrections (Delete, or Clear once confirmed). The typing-test screen shows each phrase's numbers and the block means; nothing is stored, logged or sent, and the experimenter writes them down.
  - **Not corrected errors.** With INF = MSD(P, T) and C = max(|P|, |T|) − MSD(P, T) (Soukoreff and MacKenzie, 2003, as restated by Arif and Stuerzlinger, 2009), the not corrected error rate INF / (C + INF + IF) equals MSD(P, T) / (max(|P|, |T|) + IF), which is never above the MSD error rate and equals it when no error was corrected. Gate G4's error criterion is therefore tested with the MSD error rate: it is met only if the MSD error rate is at most 5 %, a conservative test. The corrected error rate is not computed; the number of corrections stands for corrective effort.
  - **Phrases.** Own frozen sets in `TypingPhrases`: for English and for Greek, 5 practice phrases and three blocks of 10; lower case, 15 to 40 characters, every word in the pinned word lists. A unit test types every phrase exactly at both levels.
  - **Gate G4 rule (proposed).** In each language, at least 70 % of participants (at least 5) reach Block 3 means of at least 3 words per minute and at most 5 % MSD error rate; G4 passes if it passes in English and in Greek. A participant with fewer than 5 finished phrases in Block 3 counts as not reaching it ([docs/PILOT_PROTOCOL.md](docs/PILOT_PROTOCOL.md) §6.5). The study lead may change the rule before the first session and records the rule used here.
- **Alternatives.** Logging the input stream or transcription sequences for later analysis (contrary to ADR-015); a published English phrase set (better comparability with other studies, but no matching Greek set in this project, and its words were not checked against the word lists).
- **Consequences.** Results compare well within EyeAccess studies and only loosely with published ones. The error criterion is stricter than the gate's wording. Results typed by touch on a phone without calibration are not study results, which the screen states.
- **Review trigger.** An ethics-approved study protocol that allows recording input streams with consent, or TP-UX-02 results near the gate thresholds.

## ADR-029: Page actions (risk R7): a measured finger tap for links and controls, script focus for fields; covered elements are not listed

- **Status.** Accepted in Phase 5; amended in Phase 8. Activation and focus were measured in CI run 48612020473; text insertion and the certificate follow-up in CI run 48619815259 (commit `079925c`), where the whole spike ran on both emulators and repeated the activation and focus results.
- **Context.** Risk R7: a gaze browser must follow links, press buttons and fill fields in pages it does not control, without a JavaScript bridge (ARCHITECTURE §11). The R7 spike (`R7SpikeTest`, `:feature:browser` instrumented tests) compared a script's `click()`/`focus()` with a synthetic finger tap sent to the WebView at the element's centre, on a test page with an ordinary link, a `target="_blank"` link, a button, a button under a transparent overlay, text fields and a far link reached by scrolling, at page scale 1 and 2.
- **Evidence (CI run 48612020473, emulators; API 28 with WebView 69.0.3497.100 and API 36 with WebView 133.0.6943.137; results identical on both unless noted).**
  - Ordinary link: followed by script click (`hasGesture` false) and by tap (`hasGesture` true).
  - `target="_blank"` link (multiple windows are off): **not followed by script click**; followed by tap, in the same view.
  - Button: script click delivers only an untrusted `click` (`isTrusted` false); a tap delivers trusted `pointerdown`, `touchstart`, `mousedown` and `click`.
  - Button under an overlay: script click reaches the hidden button; a tap reaches the overlay, as a finger would. The element script reports the overlay at the button's centre and does not list the button (both versions, run 48619815259).
  - Field focus: script `focus()` focuses the field without focusing the WebView, and the input method stays inactive (`immActive` false). A tap focuses the WebView and activates the input method (`immActive` true, `acceptingText` true); the emulators showed no system keyboard, but a phone may, over the gaze keyboard.
  - After scrolling, and at page scale 2, taps at the centres computed by the element script landed where expected.
  - Form submission from a script works (`requestSubmit` on API 36; a hidden submit button on API 28, which lacks `requestSubmit`).
  - **Text insertion (run 48619815259)**, in four kinds of field: a plain text field, a field whose page script keeps its own copy of the value (as React and similar frameworks do), a multi-line field and an editable element; English and Greek text, including accented and diaeresis letters; WebView 69 and 133 gave the same results:
    - setting `value` directly: the text appears, but the page script's copy is not updated (0 changes seen) and the `input` and `change` events are untrusted;
    - the element type's own value setter followed by `input` and `change` events: the text and the page script's copy are both right; the events are untrusted;
    - the browser's `insertText` editing command after script focus: the text and the page script's copy are both right, the page receives one **trusted** `input` event, and the WebView stays unfocused with the input method inactive (`immActive` false);
    - the same command after a tap: the same text result, but the input method becomes active (`immActive` true).
  - TLS probe: a certificate from the test authority was trusted (the test APK's network security configuration was honoured) and a self-signed one was refused with `SSL_UNTRUSTED` (3), with no request reaching the server. Watching 3 s longer (run 48619815259), **WebView finished the refused page (`onPageFinished`) and reported no main-frame error**, on both versions.
- **Decision.**
  - **Links, buttons, checkboxes, radio buttons and other controls:** a finger tap (`ACTION_DOWN`, 60 ms, `ACTION_UP`, touchscreen source) at the centre of the element's visible rectangle, measured just before the tap by the element's token from the last listing (`ActionScripts.tapTarget`); the element is first scrolled to the middle without animation if it is not wholly in view. Nothing is listed again in between, so a tap cannot land on a different element. If the centre is now covered, nothing is tapped and the user is told the page changed.
  - **Elements whose centre is covered are not listed** by the element script, since a tap would not reach them either; the uncovered button on the same test page must still be listed (`coveredButton` test).
  - **Text fields:** script `focus()`, never a tap, so the system keyboard is not woken; then the field's text (never a password's) is read for editing, the gaze keyboard is shown, and the field's text is selected and replaced with the browser's own `insertText` editing command: in the spike it was the only method that gave the page a trusted `input` event and updated a page script's copy of the value, in every field kind and in both languages, without waking the input method. If the command reports failure or the text does not match afterwards, the element type's value setter with `input` and `change` events is used instead (the setter result above); for an editable element, its text is set directly.
  - **Lists (`<select>`):** the options are read by script and chosen in EyeAccess's own list; the choice is set by script with `input` and `change` events (a native picker cannot be operated by gaze).
  - **Certificate errors:** the notice is shown from `onReceivedSslError` itself when the refused address is on the site the main frame is loading, because WebView may report no main-frame error at all afterwards (TLS probe). A later main-frame error does not replace the notice, and an `ERROR_FAILED_SSL_HANDSHAKE` without one maps to the same notice.
- **Changed in Phase 8.**
  - *The phone's keyboard.* The spike had focused fields only on pages that nobody had tapped yet. Once a page has been tapped, also by the app, a script's `focus()` brings up the phone's keyboard as well. ADR-054 keeps it closed.
  - *The place of a tap* follows from the view's width alone. A page is scaled alike in both directions, and while the view changes its height the page still reports the old one, so that a tap worked out from the height missed its place.
  - *Transparent controls* are listed: an input, a list or a text area with opacity 0, when a tap at its centre reaches it. Many websites make the real control transparent and draw their own, for example the GOV.UK design system its checkboxes and round buttons (Government Digital Service, n.d.a; n.d.b). Transparent links and buttons stay out, and so do the fields that websites hide under other content as a trap for robots.
  - *Controls that only their label works* are listed too. Many websites hide the real checkbox or round button: they give it no size, move it far outside the page, cut it to nothing, do not display it, or lay its own label over it. A finger then uses the label. Of seven such patterns, tried in a desktop Chromium, the list had shown one. When a tap in its middle cannot reach the control, the script now looks for a label of it that is in view and not covered. The control keeps its own name and takes the label's place on the page.
  - *Such a control is chosen with `click()` on its label,* the one exception to the finger tap. A tap on the label was built first and given up: 1 px beside a link inside the label it followed the link, and on a page shown small it ticked a control of a neighbouring row. Chromium's source gives the reason: it looks for links and controls in an area of 20 to 32 density-independent pixels around a tap (`touch_adjustment.cc`). What speaks against script clicks on links and buttons weighs little here, because a label does nothing but work its control, and the page gets the same single `change` event, which Chromium marks as trusted. In a desktop Chromium, 20 such controls at three page sizes and 22 on a page 980 px wide ticked themselves and nothing else. If the label is covered by then, nothing is clicked and the user is told that the page changed, as for other controls. A control whose label is hidden as well, as in traps for robots, is not listed.
  - *A list without a label* is named by its current choice, and no longer by all its choices run together.
- **Alternatives.** Script `click()` for everything (fails `target="_blank"` links and pages that need trusted or pointer events, and reaches covered elements a user cannot see); a tap on fields too (wakes the system keyboard); listing covered elements and falling back to script click (surprising actions on hidden elements); direct dwell on page elements (elements are usually too small for front-camera gaze, ARCHITECTURE §9).
- **Consequences.** Pages see trusted input as from a finger, so they behave as for touch users; pop-up blockers treat a tap as a user gesture, and the browser still opens new-window links in the same tab. A covered element is unreachable until whatever covers it is closed, as for a touch user. Until Phase 8 this record also listed two open points as consequences, custom controls whose real input is transparent and the phone's own keyboard after a tap; both were faults for people who cannot touch the phone.
- **Review trigger.** Any TP-UX-03 task that fails because of activation or text entry; a site whose fields reject the inserted text; a WebView release that changes gesture, popup or editing-command handling (the run's WebView versions are the only ones measured).

## ADR-030: Navigation policy: https pages only, nothing opens another app, no search engine

- **Status.** Accepted in Phase 5.
- **Context.** ARCHITECTURE §11 asks for a scheme allowlist checked in `shouldOverrideUrlLoading` and before every `loadUrl`, and left open whether redirects and frames are covered. A gaze user cannot operate another app that a link opens, so such a link would strand them. Cleartext pages can be read and changed on the way. A search engine would send whatever is typed in the address field to one company by default, and the brief keeps optional third-party services off.
- **Decision.**
  - One pure function, `NavigationPolicy` in `:core:engine`, decides every address: what the user types (`forTypedAddress`), every load the app starts (`BrowserTab.load` checks again just before `loadUrl`), and every navigation WebView reports to `shouldOverrideUrlLoading` (links, forms sent with GET, scripts, server redirects and frames).
  - **Pages:** `https` only, with a host, no user name or password, none of the characters the URL Standard forbids in hosts, and at most 8,192 characters. `http` is refused as not secure. A typed `http://` address or a bare host name is opened as `https://`, and the user is told when an address was changed.
  - **Other apps:** addresses that would open another app (`intent:`, `mailto:`, `tel:`, store links and every scheme EyeAccess does not know) are refused with an explanation. The browser module never starts another app: the source audit fails on `startActivity`, `Intent.parseUri` and `PendingIntent` there (TP-PRIV-05).
  - **Local and script content:** `file:`, `content:`, `javascript:`, `data:`, `blob:`, `chrome:`, `about:` and similar addresses are refused as pages. Frames inside a page may also use `about:blank`, `about:srcdoc`, `data:` and `blob:`, which stay inside the page; any other frame address is cancelled without a notice.
  - **Words instead of an address** get the notice "not a web address": EyeAccess has no search engine. A search site is opened by its address or from a bookmark.
  - **The address button shows the website, whole** (changed in Phase 8). It used to show the whole address, of which a small phone had room for about 21 characters, so `accounts.example.com.other-site.org` could pass for a page of example.com. Chromium's guidelines say what to do: where the scheme is always HTTPS, show "just the domain"; "Omit the path, query string, fragment, and any other components of the URL because they provide opportunities for spoofing"; and "When the full hostname cannot be displayed, elide labels starting from the front" (Chromium, *Guidelines for URL Display*, read 24 December 2026).
    - A name longer than 24 characters loses whole parts at its front, and always keeps the last three: in `example.co.uk` the owner's name is the third from the end. EyeAccess has no list of public suffixes, so it cannot tell where the owner's name begins; where a suffix has three parts, the owner's name can be among the parts that are left out.
    - The type is made as large as the button allows without a break inside a name. Of a name that is too long for any type, the end stays in view. Screen readers get the whole address.
- **Alternatives.** Allowing `http` with a warning (contrary to the brief's security rules; most sites offer https); handing `mailto:` and `tel:` to other apps (strands a gaze user); a default search engine (sends typed text to a third party without the user's choice; it could be added later as an explicit option that is off by default).
- **Consequences.**
  - Sites that work only over `http` cannot be opened. Links to email addresses, phone numbers and app stores only explain why nothing happens.
  - **Forms sent with POST are not seen by the policy:** WebView does not call `shouldOverrideUrlLoading` for them ("This method is not called for POST requests", WebViewClient reference). WebView's own defences apply instead: cleartext is refused by the network security configuration (ADR-032), which Chromium's network stack enforces for apps that target Android 8.0 or later (`aw_content_browser_client.cc`: "On apps targeting API level O or later, check cleartext is enforced"; `url_request_http_job.cc` then fails the request with `ERR_CLEARTEXT_NOT_PERMITTED`); file and content access are off; and nothing in the browser opens another app. `BrowserSecurityTest.aFormPostToCleartextNeverLeaves` checks the cleartext case. A form posted to a `data:` address would be shown; that page has its own empty origin and can show only what the posting page could show itself.
- **Evidence.** TP-UNIT-08 (unit tests of the policy, including redirect, frame, typed and malformed addresses); TP-SEC-02, -04 and -05 in CI (`BrowserSecurityTest`); the WebViewClient reference; Chromium source (`android_webview/browser/aw_content_browser_client.cc`, `aw_browser_context.cc`, `net/url_request/url_request_http_job.cc`, `net/android/.../AndroidNetworkLibrary.java`, main branch, read 11 December 2026).
- **Review trigger.** TP-UX-03 or user feedback shows a need for `http` sites, `mailto:` links or search; a WebView change in which navigations it reports to `shouldOverrideUrlLoading`.

## ADR-031: Tabs live as long as the app process; nothing about browsing is saved

- **Status.** Accepted in Phase 5; amended in Phase 8.
- **Context.** The gaze keyboard is a full-screen route that covers the browser (ADR-027), and Navigation 3 removes covered entries from composition, so a WebView owned by the browser screen would be destroyed, with its page and the field being filled, whenever the keyboard opens. The brief says "Do not record user activity", and ARCHITECTURE §11 rules out saved history and session restore.
- **Decision.**
  - `BrowserSession` in `:feature:browser`, created by `AppContainer` the first time it is needed, owns up to 4 tabs, each with its own WebView, for the life of the app process. The browser screen shows the current tab's WebView and only detaches it when it leaves.
  - Every WebView is created with one `MutableContextWrapper`, which wraps the activity while the browser is on screen and the application otherwise, so a tab never keeps a finished activity alive. *Since Phase 8* it also wraps the application for 6 seconds after each tap by the app, so that the page cannot open a window of the phone (ADR-054).
  - A tab that is not on screen is paused (`WebView.onPause`); while EyeAccess is in the background, the shared JavaScript timers are paused as well (`pauseTimers`), and both resume when it returns.
  - Nothing about the tabs is saved: no history, no session restore. When the process ends, the tabs are gone.
  - *Changed in Phase 8.* A page's name is read from WebView's own list of the tab's pages (`copyBackForwardList`, in memory) whenever the page changes. WebView reports a title only when it differs from the one it already has for that page, so after Back, Forward or Reload none came, and the tab, or a bookmark made then, was named by the page's address (Chromium's `WebContentsImpl::UpdateTitleForEntry`: "Nothing changed, don't bother"; read at tags 69.0.3497.100 and 133.0.6943.137).
  - "Clear browsing data" and Delete all data close every tab before they clear cookies, the cache and site storage.
- **Alternatives.** A WebView per screen (lost whenever the keyboard opens); saving and restoring tabs (stores browsing activity); a foreground service to keep tabs alive (ADR-011).
- **Consequences.** A page stays open while the user types and while other EyeAccess screens are shown, at the cost of memory: up to 4 renderers. If Android ends the process in the background, the tabs are lost without warning.
- **Review trigger.** TP-UX-03 shows that users need tabs to survive the end of the process; memory problems on low-end devices (TP-PERF).

## ADR-032: WebView hardening, one network security configuration, and Safe Browsing only by the user's choice

- **Status.** Accepted in Phase 5. Amends ADR-009, which had Safe Browsing on.
- **Context.** WebView's own default for `safeBrowsingEnabled` is on. With it on, WebView checks the pages the user opens with Google Safe Browsing, a Google service. The brief says optional cloud services must stay disabled by default and need informed consent. Several WebView defaults depend on the target SDK or the WebView version (WebSettings reference).
- **Decision.**
  - Every tab's WebView gets every value in ARCHITECTURE §11 set explicitly (`SecureWebSettings`); TP-INST-06 reads them back from a real tab.
  - **Safe Browsing** is off unless the user turns on "Warn me about dangerous websites (Google Safe Browsing)" in Settings, whose text says what it does and that it is a Google service. The choice is stored with the settings and reaches open tabs at once. When it is turned on, `WebViewCompat.startSafeBrowsing` is called once, because before WebView 122 pages are not sure to be checked until it has started (WebViewCompat reference). A hit goes back to safety without a report (`backToSafety(false)`), and the user is told.
  - **One network security configuration** for the whole app: no cleartext, and only the system's certificate authorities (not ones the user added, and no debug overrides). Certificate errors are always cancelled; there is no way to continue.
  - Web permission requests (camera, microphone and the others) and geolocation are refused with a notice; the file chooser gets no file; downloads are refused; JavaScript dialogs appear in EyeAccess's own gaze dialog, at most 3 per page.
  - *Changed in Phase 8.* What covers a page can be read and answered without a touch. *Up* and *Down* had moved only the page, so on a phone the end of the certificate notice, and the buttons of a longer question, could be reached by touch alone. They now move the notice or the question first, and its buttons stay in view (ARCHITECTURE §11).
  - No JavaScript bridge and no message channel between pages and app code of any kind (source audit: `addJavascriptInterface`, `addWebMessageListener`, `addDocumentStartJavaScript`, web message ports).
  - Enterprise authentication app links off, third-party cookies off, and the autofill service asked to leave page fields alone.
  - WebView's experimental Media Integrity API disabled for every site, where WebView supports the setting (androidx.webkit 1.10.0 and later): its tokens can name the app, and EyeAccess tells websites nothing beyond what any browser sends (ADR-015). Added after CI run 48714409984, in which pages on API 36 saw a `window.android` object.
- **Alternatives.** Safe Browsing on by default (a Google service without consent); a blocklist from another provider (another data flow and more upkeep).
- **Consequences.** By default nothing warns the user about a dangerous site; the Settings text offers the choice. TP-SEC-07 checks blocking with WebView's built-in test address, which needs no network lookup.
- **Evidence.** WebSettings, WebViewCompat and WebViewClient references; the Safe Browsing test address that AndroidX's `WebViewClientCompatTest` uses (`chrome://safe-browsing/match?type=malware`); TP-INST-06 and TP-SEC-01 to TP-SEC-09 in CI.
- **Review trigger.** The owner chooses another default; a privacy review; a change in what Safe Browsing sends.

## ADR-033: No screenshot in the recent-apps overview, from Android 13

- **Status.** Accepted in Phase 5; not yet checked on a device.
- **Context.** TP-PRIV-06 left one copy of on-screen content outside the app's storage: the screenshot Android keeps to show the app in the recent-apps overview, which can show a web page, typed text or, on Camera setup, the user's face. `FLAG_SECURE` would also block the user's own screenshots and screen sharing, for example with someone helping them, so EyeAccess uses it only while the keyboard shows a password.
- **Decision.** From API level 33, `MainActivity` calls `setRecentsScreenshotEnabled(false)`: "the system ... should never take a screenshot of the activity to be used as a representation in recents screen" (Activity reference). On Android 9 to 12 there is no equivalent short of `FLAG_SECURE`, which stays limited to password entry.
- **Alternatives.** `FLAG_SECURE` on every screen (blocks screenshots and screen sharing the user may want); nothing (the overview can show pages and typed text).
- **Consequences.** On Android 13 and later the overview shows the theme's window background instead of EyeAccess's content. The reference says the system may still take screenshots in other contexts, such as a screenshot of the whole screen by the user or by the active assistant. On Android 9 to 12 the overview screenshot remains, and TP-PRIV-06 says so.
- **Review trigger.** A device check (TP-PRIV-06, manual part) shows content in the overview; a request to block screenshots altogether.

## ADR-034: Bookmarks: a private file of https addresses and titles, saved only on request; no history

- **Status.** Accepted in Phase 5. TP-PRIV-07, the device-transfer check that was to run before bookmarks are stored, has not been run (no Android 16 QPR2 device is available to the project).
- **Context.** Bookmarks spare a gaze user from typing addresses. The brief: store only necessary settings, do not record user activity.
- **Decision.**
  - `DataStoreBookmarkRepository` in `:core:data` keeps them in `bookmarks.json` in the app's private files, which the backup and data-extraction rules exclude from cloud backup and device-to-device transfer (ARCHITECTURE §13.2).
  - A bookmark is stored only when the user chooses "Bookmark this page": the page's https address and its title, cleaned of control characters and cut to 200 characters. At most 100; adding an existing address updates it. Nothing else: no visit history, no dates, no counts.
  - A damaged file is replaced with an empty list and the browser says so. Delete all data erases the bookmarks; "Clear browsing data" keeps them and says so.
- **Alternatives.** Room (ADR-012); storing visit history for suggestions (records activity).
- **Consequences.** Bookmarks are the only browsing data EyeAccess itself stores. Whether a device-to-device transfer to an Android 16 QPR2 or later device, or to iOS, copies any EyeAccess data is still unknown (TP-PRIV-07).
- **Review trigger.** The TP-PRIV-07 result; a request for history or synchronisation.

## ADR-035: A certificate authority for the browser's tests, trusted only by their test APK

- **Status.** Accepted in Phase 5.
- **Context.** TP-SEC-01 needs certificates that are valid, expired or for another host from an authority the device trusts, served by a local server, and WebView follows the trust anchors of the app's network security configuration (TLS probe, run 48612020473).
- **Decision.** A certificate authority made for these tests ("EyeAccess test CA - instrumented tests only"). Its certificate is in `feature/browser/src/androidTest/res/raw` and its private key in `src/androidTest/assets/testca`, so tests can issue server certificates at run time with OkHttp's test libraries. Only the network security configuration of `:feature:browser`'s test APK trusts it; the app's own configuration trusts only the system's authorities, and the manifest audit checks that the app uses that configuration. The key is public in the repository by design, so it must never be trusted anywhere else.
- **Alternatives.** Testing only refused certificates (no expired or wrong-host case from a trusted authority); a debug-only trust override in the app (`debug-overrides`), which would ship in debug builds given to testers.
- **Consequences.** Anyone can issue certificates from this authority; only the test APK would accept them. The OkHttp test libraries are test-only dependencies and are not in the app.
- **Review trigger.** Any change that would put the test authority in a shipped configuration; moving the browser tests to another module.

## ADR-036: Camera-based scanning: reading-order rows, then items; a Select bar, a key or a facial gesture selects

- **Status.** Accepted in Phase 6. It awaits the intended-user study (Gate G6).
- **Context.**
  - Some people will not reach the accuracy that dwell needs (Gate G3).
  - Android's Camera Switches cannot run while EyeAccess uses the front camera (FR §4.4; ARCH §12).
  - Switch scanning is the usual access method for people with one reliable movement.
  - A multimodal method that combined eye tracking with switch scanning was slower than eye tracking alone but produced fewer errors, and the better method differed between people (Fager et al., 2022).
  - The ".65 rule" sets the scan period from the person's reaction time: the reaction time divided by 0.65 (Simpson, Koester and LoPresti, 2007).
- **Decision.**
  - `ScanningController` (pure) steps through the same visible targets as dwell, in reading order.
    - With 6 targets or fewer it highlights them one at a time.
    - With more, it highlights rows. A row is the targets whose vertical centres lie within the first target's height. Selecting a row then steps through its items.
    - A row with one target is selected directly.
    - After two passes through a row without a selection, scanning returns to the rows.
    - After every selection it restarts at the top. The first highlight after a restart stays 1.5 steps.
  - The step time is a setting: 1,500 ms by default, from 500 to 5,000 ms in 250 ms steps. By the .65 rule, 1,500 ms suits a reaction time of about 1 s. The person, or the clinician who sets the device up, adjusts it.
  - Scanning advances on camera frames: it runs only while the camera does, and it needs no screen-refresh loop. It therefore runs only while eye control is on and a pointer is ready (an eye-gaze calibration for the current orientation, or a captured head-control centre), and not while a calibration shows its targets (ADR-022).
  - The select input:
    - Dwelling on a full-width **Select** bar at the bottom of every screen selects the highlighted row or item. The bar's height grows with the target-scale setting. Since Phase 8 the bar stands at the left in a low window, over the whole height.
    - While the pointer is on the bar, the highlight stays where it is, and after the pointer leaves the highlight stays a full step.
    - While eye control is paused, the bar reads **Paused** and does nothing, and the facial gesture is ignored: only the pause control's Resume reacts (ADR-023).
    - Space, Enter or numeric-keypad Enter from a keyboard or a switch interface also selects, while scanning runs only. `MainActivity.dispatchKeyEvent` takes these keys before any control sees them, so a key never acts twice. Lint reports that override as a restricted API, because androidx.core's `ComponentActivity` restricts its own override to the AndroidX libraries; the method is the public `Activity.dispatchKeyEvent`, so the report is suppressed there, with the reason in the code.
    - So does the optional facial gesture (ADR-040).
  - In scanning mode, the screen's own controls do not respond to dwell. Only the Select bar and the pause control do, so two selection methods never compete.
  - Dwell stays the default selection method (ADR-007).
- **Alternatives.**
  - Android Switch Access with Camera Switches: cannot share the camera with EyeAccess.
  - Linear scanning only: too slow for a keyboard with 30 or more keys.
  - Scan-rate adaptation (Simpson, Koester and LoPresti, 2006): needs data from users first.
  - Two-switch step scanning: needs a second reliable input.
- **Consequences.**
  - The Select bar takes 96 to 144 dp of every screen in scanning mode: of the height, or, since Phase 8, of the width in a low window such as that of a phone held sideways, where the height is needed more (ADR-008).
  - Scanning is slower than dwell for people whose dwell works.
  - Selecting needs the pointer to reach the bar, a key, or a gesture.
  - While scanning runs, Space and Enter from a hardware keyboard never reach a text field or a web page.
  - Scanning still needs a pointer to be set up. A person who can complete neither the calibration nor the 2-second head-centre capture (ADR-037) cannot use it yet, even with a key or a gesture as the select input.
- **Review trigger.** The intended-user study (TEST_PLAN §8.2) shows that rows, the step time or the bar do not work for the people who need scanning.

## ADR-037: Head control: head angles from a captured neutral pose, mapped to the screen; always called "head control"

- **Status.** Accepted in Phase 6. It awaits the intended-user study.
- **Context.**
  - Head pointing with a camera has given computer access to people with severe disabilities: the Camera Mouse (Betke, Gips and Fleming, 2002), which 9 of 12 people with cerebral palsy or traumatic brain injury could use in an early study (Gips, Betke and DiMattia, 2001).
  - MediaPipe's facial transformation matrix already gives the head's yaw and pitch (ARCH §18).
  - The brief requires that head control is never presented as eye tracking.
- **Decision.**
  - `HeadPointer` (pure) maps yaw and pitch, measured from a neutral pose, to the screen. A turn of the chosen range reaches the screen's edge: 15 degrees by default, with 10, 20, 25 or 30 degrees available. The point is filtered with the same One Euro settings as the gaze pointer.
  - The neutral pose is captured on the Head control screen. `HeadCentreCapture` takes the median of 2 seconds of frames and asks the person to keep still if the angles' standard deviation exceeds 2 degrees on either axis.
  - When the setup turns head control on for the first time, the person must select **Keep head control** within 20 seconds, or within 12 scanning steps when that is longer (in scanning mode the button must be reached by scanning). Otherwise, or if they leave the screen first, the pointer goes back to eye gaze, as a display-settings change does. A person who cannot use head control is therefore never left without a pointer. The setup also turns eye control on, because without it there is no pointer (ADR-022, Phase 8 amendment).
  - Control methods never switches to a pointer that cannot work yet: head control without a centre opens the setup, and eye gaze without a calibration for the current orientation keeps head control and offers calibration.
  - Sizes that come from the eye-gaze calibration apply to the eye pointer only, because the calibration measured the eyes, not the head. With head control:
    - the selection test (TP-UX-01) offers its two fixed grids but not the calibration-sized grid;
    - the keyboard and the typing test use the smallest key pitch, 1.2 cm, with keys as large as the screen allows, and the typing test says why. So does *Try the keyboard*, from Phase 8: until then it said that eye control was not calibrated and that one could still type by touch.
  - The neutral pose (two angles) is stored with the settings. Head control needs no calibration profile.
  - Samples carry `InputKind.HEAD_POINTER`. Every place that names the mode says "head control".
  - Drift correction (ADR-038) does not apply to head control: the person sees the cursor and corrects it with the head.
- **Alternatives.**
  - A relative, velocity-based mapping, like a mouse: needs a way to re-centre while moving, and dwell makes the pointer wander.
  - The position of the nose tip in the image: it also moves when the person moves without turning.
- **Consequences.**
  - The person needs about 15 degrees of head turn each way, or a narrower range with more sensitivity to tremor.
  - Nothing measures head-control accuracy yet, so key sizes cannot follow it. The keyboard's first page then has as many keys as fit at 1.2 cm (at most its column and row limits); the target-size setting does not change the keyboard. A person whose head control is coarse has only the larger keys of an open letter group. Measuring head-control accuracy, for example with the selection test, is a candidate for a later phase.
  - The neutral pose must be captured again when the person's posture changes, and when the phone is turned: the camera is then at another edge of the screen, so the same pose gives other angles. Since Phase 8 the Head control screen names both.
  - The mapping assumes that camera frames are upright for the current screen rotation, which holds when the camera session starts after a rotation (ARCH §5) and, since Phase 8, when the phone is flipped over and the session goes on (ADR-006).
- **Review trigger.** The intended-user study, or measured head-control accuracy (TP-ACC) below that of dwell with eye gaze for the people who choose head control.

## ADR-038: Drift correction from selections: an offset kept in memory, off by default until recorded traces show it helps

- **Status.** Accepted in Phase 6. TP-REPLAY-01 has not run, because no recorded traces exist yet.
- **Context.**
  - A calibration made at the start of a session drifts as the person moves.
  - Interactions can serve as implicit calibration data (Huang et al., 2016; Papoutsaki et al., 2016; FR §2.2 and §3.2).
  - ARCH §8 plans a correction from confirmed selections, kept in memory.
- **Decision.**
  - On each dwell selection with eye gaze, the mean pointer position during the dwell is compared with the target's centre. `DriftCorrector` (pure) moves an offset 20% of the way towards that error.
  - It learns on an axis only from targets no larger than 4 cm on that axis, and only from errors up to 3 cm. The offset is limited to 1.5 cm on each axis.
  - The offset lives in memory. It is reset when the profile, the pointer mode or the screen changes, and lost when the app process ends. It is never stored.
  - The setting is **off by default** and labelled experimental, until TP-REPLAY-01 shows on recorded traces that it lowers the error without adding wrong selections. Until then, only synthetic traces test it.
- **Alternatives.**
  - Refitting the whole model online, as WebGazer does: a larger change, with more ways to go wrong.
  - Storing the offset: drift belongs to one session.
- **Consequences.**
  - It learns only from selections that happen, so it under-corrects a large drift: when selections fail, it receives no data.
  - An unintended selection teaches a wrong offset, limited by the 20% step and the 1.5 cm limit.
- **Review trigger.** TP-REPLAY-01 results.

## ADR-039: Rest reminders: off by default, an interval the user chooses, never blocking

- **Status.** Accepted in Phase 6.
- **Context.**
  - Digital eye strain may affect 50% or more of computer users, and a review lists regular screen breaks among the ways to manage it (Sheppard and Wolffsohn, 2018).
  - The numbers in the "20-20-20" rule lack evidence. In a study of 30 young adults reading on a tablet for 40 minutes, breaks every 5, 10 or 20 minutes did not change symptoms, reading speed or accuracy compared with no break (Johnson and Rosenfield, 2022).
  - For a person who communicates through EyeAccess, an interruption costs communication.
- **Decision.**
  - Off by default. The person chooses 10, 20, 30, 45 or 60 minutes of active eye or head control.
  - Active time counts only while the pointer is tracked and control is not paused. A minute of pause or of no tracked face, or a minute in which no camera frame arrives (the camera stopped or the app hidden), counts as a rest and starts the count again.
  - The reminder is a banner at the top of the screen with an **OK** control. It disappears after 20 seconds. It never pauses or blocks anything. While a calibration shows its targets, it waits.
  - *Changed in Phase 8.* The pointer and the scanning highlight are drawn over the banner; before, they vanished behind it. *OK* always keeps its whole size, and on a phone held sideways it stands beside the text. On a small phone with the largest type the end of the text can be missing instead.
  - The counters live in memory only.
- **Alternatives.**
  - On by default, every 20 minutes: no evidence supports the number.
  - A reminder that blocks the screen: it would interrupt communication.
- **Consequences.** People who would benefit must turn it on, or have it turned on during setup.
- **Review trigger.** The intended-user study's fatigue measures.

## ADR-040: Facial-gesture switch and pursuit panel: experimental and off by default

- **Status.** Accepted in Phase 6, as experimental features.
- **Context.**
  - ADR-007 makes dwell the default and keeps blinking out of it.
  - Face Landmarker scores 52 facial blendshapes for each frame.
  - Pursuits select a moving target by correlating eye movement with its path over a short window, about 500 ms in both of these studies (Vidal, Bulling and Gellersen, 2013; Drewes, Khamis and Alt, 2018). Drewes, Khamis and Alt (2018) required a Pearson correlation of at least 0.8 on each axis, found slow targets hard to detect by correlation, and recommend target speeds of 5 to 15 degrees per second. Pursuits have been compared with dwell on handheld devices (Namnakani et al., 2023).
- **Decision: facial-gesture switch.**
  - Off by default, and only in scanning mode, where it selects the highlighted row or item.
  - The gestures are: open the mouth, raise the eyebrows, smile, or close both eyes for at least 0.8 seconds. A natural blink is shorter.
  - Sensitivity Low, Medium or High sets the threshold to 0.7, 0.5 or 0.35, with 0.15 of hysteresis. The gesture must last 300 ms (0.8 s for the eye close), and after a selection the switch rests for 600 ms.
  - The Gesture switch screen has a **Try it** part: the live strength of the chosen gesture, the level at which it selects, and how often it was detected. While that screen is open, the gesture selects nothing, so the person or a helper can test it safely.
  - The scores are used in memory and never stored.
- **Decision: pursuit panel.**
  - A **Quick answers** screen, off by default. Home shows it only after the person turns it on.
  - **Yes**, **No**, **Help** and **Recalibrate** move together round one circle, once every 3 seconds. The circle's radius is 34% of the shorter side of the panel that holds the answers, and each answer is 32% of it: the answers reach the panel's edge and never touch each other. In portrait on a phone about 7 cm wide the panel is about 6 cm wide, so an answer moves about 4.3 cm per second: about 6 to 8 degrees per second at 30 to 40 cm. In landscape, and on a small phone, the panel is smaller and the answers move more slowly.
  - *Changed in Phase 8.* The shares were 30% and 26%, and on a small phone "Recalibrate" and "Βοήθεια" broke inside the word (TEST_PLAN §3.8). The type of an answer now follows its size. In portrait the answers get at least 52% of the height, or the screen's full width; the help above them is shorter and begins with the note that Help calls nobody. Only a finger can scroll there, so nothing should be left to scroll to: the help has the place of the chosen answer too until there is one, and where it would still be cut, the title and the help use smaller type, down to 85% of the normal size (the smallest that Android's settings offer). After an answer the sentences stay that are whole above it, and always the note. In landscape the answers stay below the place of the gaze pause button, and they are wider than high (`PursuitPanelLayout`): 41.8% by 27.3% of the panel's height where the panel is at least 1.2 times as wide as high, on a circle with a radius of 36.4%. As squares, on the smallest phones, they had no room for "Νέα βαθμονόμηση" in type of 10 dp. They still never touch each other or leave the panel (TP-UNIT-20).
  - The motion is declared as an infinite animation, so Android's test rules and any `InfiniteAnimationPolicy` can stop it; the answers then stand at their start.
  - A target is selected when the correlation between the iris position and its path is at least 0.8 on both axes, for the same target, for 300 ms; nothing else is selected for 1 second after. The window holds the last second and must span at least 0.9 seconds and 10 frames: in a simulation, a 0.6-second window let a mirrored or quarter-turned camera image select a wrong target, and 0.9 seconds did not. Pursuits need no calibration.
  - **Yes**, **No** and **Help** show the word in large letters, and speak it when speech is on. **Help** does not call anyone. Before any answer, the answer display reads "Chosen answer: none yet" to a screen reader, so no element has nothing to read (found by TP-A11Y-01).
  - With reduced motion on, the targets stand still and pursuits are off. Every target also works by dwell and by touch.
- **Alternatives.** Blink selection: rejected by ADR-007. Gaze gestures: not planned.
- **Consequences.** At these sizes the iris moves only about 1 to 2 pixels in the camera image, close to landmark noise, so pursuits may fail often. The pilot will tell.
- **Review trigger.** The pilot or the intended-user study.

## ADR-041: Speech: Android `TextToSpeech` with on-device voices only, off by default

- **Status.** Accepted in Phase 6. Phase 8 added the renewed connection to the engine, the note on Quick answers and the short note on the keyboard.
- **Context.**
  - The brief makes speech optional.
  - Typed text must not leave the device (ADR-015).
  - A text-to-speech engine is another app, which the person chooses in Android's settings.
  - Android 11 and later need a `<queries>` entry for the `android.intent.action.TTS_SERVICE` action before an app can see the engines (Android Developers, 2026p). A voice reports whether it needs the network (`Voice.isNetworkConnectionRequired()`; Android Developers, 2026q).
- **Decision.**
  - Speech is off by default.
  - When it is on, EyeAccess speaks through the system's `TextToSpeech`, with a voice for the text's language that is installed and whose `isNetworkConnectionRequired()` is false. If there is no such voice, EyeAccess says on screen that no offline voice is available and speaks nothing.
  - Speak buttons appear in the keyboard (never for password fields) and in the browser's links list; on Quick answers, Yes, No and Help are spoken when chosen. When there is no engine, or no offline voice for the text's language, the Speak button of the links list is disabled and says why, and Quick answers says it in a few words in the text above the answers. On the keyboard, whose keys need the room, a few words stand in the place of *Speak*, for example *No voice for Greek* (Phase 8). *Settings* says below its speech switch, for each of the two languages, what is missing and what can be done.
  - **The connection to the engine is renewed when it has ended (Phase 8).** Android may end the engine's process at any time, for one when it updates the engine. Android's source shows what then becomes of an app's connection (FEASIBILITY_REPORT, source files): on Android 12 and 16 the system closes it for good; on Android 9 and 11 it comes back after a crash, but not after an update. `TextToSpeech` does not tell the app; only the result of the next call does. Until Phase 8 EyeAccess ignored that result, so *Speak* would have looked usable and stayed silent until EyeAccess was started again. Now, when the engine does not take a text, EyeAccess opens one new connection and has the text spoken once more. If that fails too, it says that there is no engine.
  - **The voices are read again whenever the app comes back to the front (Phase 8),** so a voice installed meanwhile, as the app itself advises, or another engine works without a restart.
  - Languages are compared by their three-letter codes, because Android's interface for engines uses those (`ell`), while voices mostly carry two letters (`el`).
  - The text's language is guessed from its letters: any Greek letter makes it Greek, otherwise English.
  - Nothing that is spoken is stored or logged.
- **Alternatives.**
  - Bundling a speech engine: size, licences and the quality of Greek voices.
  - Allowing network voices: the text would leave the device.
- **Consequences.**
  - Speech depends on the engine and the voices on the phone; Greek voices vary by device.
  - EyeAccess cannot check what the engine itself does with the text. The privacy text says so.
- **Review trigger.** A device without any offline voice for one of the two languages, or a change in the `TextToSpeech` API.

## ADR-042: Language choice inside the app on Android 13 and later; the phone's language on Android 9 to 12

- **Status.** Accepted in Phase 6. This settles the Phase 6 candidate "in-app UI language override".
- **Context.**
  - Android 13 added per-app languages: a page in the system settings and the `LocaleManager` API, which stay in step with each other (Android Developers, 2026o).
  - The system page cannot be reached with EyeAccess's gaze control, so a person who uses only gaze cannot use it.
  - On Android 12 and earlier, only the AndroidX backport offers per-app languages. It needs an `AppCompatActivity` and an AppCompat theme, without which the app's language does not change (same guide).
- **Decision.**
  - AGP generates the locale configuration (`generateLocaleConfig`), with `resources.properties` naming English as the default resource language. Android 13 and later then list English and Greek in the system's App languages page.
  - The build keeps only English and Greek resources (`localeFilters`), so that no screen mixes a third language, carried by a library, with English.
  - On Android 13 and later, Settings in EyeAccess offers **Language**: the phone's language, English or Ελληνικά. It sets the choice through `LocaleManager`; the system keeps it, and EyeAccess stores nothing.
  - On Android 9 to 12, EyeAccess follows the phone's language, and Settings says so.
  - Delete all data sets the language back to the phone's language. It does so last, because the change recreates the activity.
- **Alternatives.**
  - The AppCompat backport: the whole app would move to AppCompat for one setting.
  - Overriding the configuration by hand: unsupported and fragile.
- **Consequences.** On Android 9 to 12, a person whose phone is in another language needs help from someone to change the phone's language.
- **Review trigger.** minSdk rises to 33, or the owner asks for the choice on older versions.

## ADR-043: Automated accessibility checks on the emulators: errors fail, warnings are recorded; low contrast of disabled controls accepted

- **Status.** Accepted in Phase 6.
- **Context.**
  - The brief requires every control to stay touch-operable and labelled. TP-A11Y-01 asks for the checks that Accessibility Scanner runs, on every screen.
  - Accessibility Scanner runs the Accessibility Test Framework (ATF) on a device by hand. Compose tests can run the same checks through `androidx.compose.ui:ui-test-junit4-accessibility` (Android Developers, 2026s). The library's own source (`ComposeTestRuleExt.android.kt`) says the checks need API 34 or later and do not work on Robolectric.
  - CI has emulators only and no camera, so screens that need a calibration or a moving camera image cannot be reached there.
- **Decision.**
  - `AccessibilityChecksTest` (`:app`) opens, from a fresh install, every screen that a person can reach by touch without a calibration, and runs the ATF checks from the root view, on the API 36 emulators.
  - Each screen is checked twice: at WARNING level, which writes every finding to the test log, then at ERROR level, which fails the test. All screens are checked before the test fails, so one run lists every error.
  - Errors are fixed before a phase closes. Warnings are recorded in TEST_PLAN §3.6 and reviewed in each phase.
  - Low-contrast warnings for controls that are disabled at that moment are accepted. WCAG 2.x sets no contrast requirement for the text of an inactive user interface component (success criterion 1.4.3) and exempts inactive components from non-text contrast (1.4.11). The disabled state is also shown by other means: the control does not respond to dwell or touch, and it is marked as disabled for accessibility services.
  - **From Phase 8** the test visits every screen in all four colour schemes, and every other finding of low contrast fails it, although the framework calls it a warning. Texts that the framework marks with "may be only partially visible within a scrollable container" are left out, because it estimates colours from the picture, and a part of a text can mislead it. `ScreensTest` goes through each screen of the release build page by page, so there every text is whole on one of the pages (ADR-049).
- **Alternatives.**
  - Accessibility Scanner by hand only: not repeatable in CI.
  - Lowering the threshold so warnings fail too: the inactive-control warnings would then fail every screen.
  - Giving disabled controls full contrast: it would hide which controls work, which matters most to a person who selects by dwell.
- **Consequences.**
  - The calibration dots, the head-control capture, the moving Quick answers and the browser with a page open are not checked automatically. Device procedure D-11 covers them, with TalkBack, Switch Access, Voice Access and large fonts (D-11 and D-12).
  - Android 9 to 13 are not checked automatically.
  - Passing the checks does not show that EyeAccess is accessible to its intended users; only the study can (Gate G6).
- **Evidence.** CI run 50335351434 found one error, the empty answer display of Quick answers, which now reads "Chosen answer: none yet", and only inactive-control contrast warnings (2.41:1 to 2.49:1; ARCH §12).
- **Review trigger.** A new ATF version, a finding on a device that the emulators did not report, or a change to WCAG's treatment of inactive components.

## ADR-044: Google Play requirements for system-wide control, from the primary policy text

- **Status.** Accepted in Phase 7, 21 December 2026. It applies to both Phase 7 spikes (ADR-046 and ADR-047) and to any production version of them.
- **Context.**
  - ADR-010 left system-wide control to Phase 7, to be decided only after the primary Google Play policy text was read. Before Phase 7 the build environment could not reach `support.google.com`, so FR §5.3 rested on search summaries.
  - On 21 December 2026 the owner allowed that host for this build environment, and the pages below were read directly. The help pages show no date in their text. Each quote below was checked word for word against the saved page text.
  - On 22 December 2026 the complete Developer Program Policy was read as well, to look for rules about keyboards, with the health-app and target-API pages that Phase 8 needs. Their quotes were checked in the same way.
- **Requirements, as quoted.**
  - *Who may declare an accessibility tool* (Google Play Console Help, n.d.a):
    - "Only services that are designed to help people with disabilities access their device or otherwise overcome challenges stemming from their disabilities are eligible to declare that they are accessibility tools. This is done using the isAccessibilityTool attribute in the service's metadata file."
    - The examples include "Switch-based input systems which support people with motor impairments".
    - "The tools must support people with disabilities as their primary purpose."
    - "It should be obvious when reading the Google Play Store description of an accessibility tool who those users are and how the app helps them meet the challenges they face."
  - *Disclosure and the declaration* (n.d.a):
    - "Apps declaring isAccessibilityTool are exempt from the prominent disclosure and consent requirement described below."
    - A tool must still "tell us about how your app serves an accessibility need": "Describe one core feature in your app that requires a permitted use of the AccessibilityServices API."; "Which types of disability does your app serve? Select all that apply." (Motor is one of the choices); and "provide a link to a short video which shows your app being opened, the accessibility services being enabled, and the accessibility services being used."
    - "If you change how your app uses this API, you must submit the form again with updated and accurate information."
    - An app that is not a tool needs a prominent disclosure inside the app, shown in normal use, that describes the data and how it is used, and that "Must require affirmative user action for consent (for example, tap to accept, or tick a check box);".
  - *No autonomous actions* (n.d.a): "Any use of the Accessibility API that enables an app to autonomously initiate, plan, and execute actions or decisions is strictly prohibited." Deterministic, rule-based automation is allowed, and verified tools are exempt "provided this functionality is for the app's core purpose of assisting people with disabilities."
  - *Sensitive permissions and APIs* (n.d.c):
    - The Accessibility API must not be used to "Change user settings without their permission or prevent the ability for users to disable or uninstall any app or service…", to "Work around Android built-in platform security controls, privacy controls and notifications; or" to "Change or leverage the user interface in a way that is deceptive…".
    - "The use of the Accessibility API must be documented in the Google Play listing."
    - "Apps must use more narrowly scoped APIs and permissions in lieu of the Accessibility API when possible to achieve the desired functionality."
    - "Limit data collection and use strictly to the disclosed and declared purposes."
    - The preview of this policy (n.d.d) has the same accessibility wording. The changes it announces concern location, contacts, AppFunctions and the local network.
  - *User data* (n.d.e):
    - Personal and sensitive user data includes "microphone, camera, and other sensitive device or usage data."
    - Where access "may not be within the reasonable expectation of the user of the product or feature in question (for example, if data collection occurs in the background when the user is not engaging with your app)", a prominent disclosure and consent are needed. Consent "Must not interpret navigation away from the disclosure (including tapping away or pressing the back or home button) as consent;" and "Must be granted by the user before your app can begin to collect or access the personal and sensitive user data."
  - *Data safety* (n.d.b):
    - "Collect" means "transmitting data from your app off a user’s device."
    - "User data accessed by your app that is only processed locally on the user’s device and not sent off device does not need to be disclosed."
    - "Even developers with apps that do not collect any user data must complete this form and provide a link to their privacy policy."
    - An on-device transfer to another app counts as sharing, except, among others, "Transferring user data to a third party based on a specific user-initiated action, where the user reasonably expects the data to be shared".
  - *Foreground services* (n.d.f): the camera type of foreground service is for apps that "Continue to access the camera from the background. For example, video chat apps that allow for multitasking." It is declared in Play Console with a video (n.d.g).
  - *The complete policy* (n.d.h), "(effective December 9, 2026, unless otherwise stated)":
    - It names neither keyboards nor input methods. Spike B therefore falls under its general rules: User Data (above), and "Spyware is a malicious application, code, or behavior that collects, exfiltrates, or shares user or device data that is not related to policy compliant functionality."
    - "all apps distributed on Google Play are required to respect the FLAG_SECURE declaration of other apps. Meaning, apps must not facilitate or create workarounds to bypass the FLAG_SECURE settings in other apps."
  - *Permissions of other apps* (n.d.k): "Apps may not break the Android security and permissions sandbox regardless of user consent. For example, we disallow use of the Android Accessibility API to automatically consent to permissions in other apps."
  - *For the release in Phase 8*, with or without the spikes:
    - *Health apps declaration* (n.d.j): "All developers that have an app published on Google Play must complete the Health apps declaration, including apps on closed testing, open testing, or production tracks." One feature to declare, "Physical Therapy and Rehabilitation", "Includes tools for those with disabilities to improve accessibility and mobility."
    - *Health apps* (n.d.i): "Apps that are regulated because they are a medical device must be declared as such", and "Other health and medical apps must include a clear disclaimer in their app description indicating that the app is “not a medical device and does not diagnose, treat, cure, or prevent any medical condition.”" "Your app must post a privacy policy link in the designated field within Play Console, and a privacy policy link or text within the app itself."
    - *Camera permission of a health app* (n.d.k): the app "must prominently disclose how user data will be used, describe the type of data being accessed, and have the user provide affirmative consent for such use."
    - *Target API level* (n.d.l), from 31 August 2026: "New apps and app updates must target Android 16 (API level 36) or higher to be submitted to Google Play". EyeAccess targets 36 (ADR-004).
  - *The platform* (Android Developers, 2026w): for a service that does not set `isAccessibilityTool`, "If this flag is false, system will show a notification after a duration to inform the user about the privacy implications of the service."
- **Read again for the release, 23 December 2026.** All 14 pages quoted above were downloaded again and compared with the saved copies: nothing had changed, and all 45 quotations are still there word for word. More pages were read for the release. What they ask, and where EyeAccess meets it:

  | Rule | Where |
  |---|---|
  | "You must link to a privacy policy on your store listing and within your app, even if your app doesn't access personal or sensitive user data or target children." (n.d.s) | ADR-051 |
  | The policy must be "a standard, non-editable webpage (not a PDF or downloadable file)" at a public address (n.d.s) | `docs/privacy-policy/`; the owner publishes it (D8) |
  | "You do not need to declare data collection from a webview in which users are navigating the open web." (n.d.b) | [PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md) §3 |
  | "Apps must also remind users to consult a healthcare professional for medical advice, diagnosis, or treatment." (n.d.i) | Listing, welcome screen, *About* |
  | "Apps that use device sensors (e.g., camera) for health functions must clearly state device compatibility information in the app description." (n.d.i) | Listing; to be updated after the device checks |
  | Name, descriptions and pictures: lengths and sizes, no capitals, emojis, rankings or prices (n.d.o; n.d.q; n.d.r) | `scripts/release_readiness.py` |
  | "Do not use release notes for promotional purposes or to solicit user actions." (n.d.p) | Release notes; advice to testers is in a separate invitation |
  | A closed test with at least 12 testers for 14 days, for new personal accounts (n.d.m; n.d.t) | [RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) §11 |

  Two help pages could not be opened, because they lead to a host that this environment does not allow: financial features and government apps. EyeAccess has neither.
- **Decision.**
  - (a) Spike A declares `android:isAccessibilityTool="true"`. EyeAccess's primary purpose is access for people with motor disabilities, and switch-based input for motor impairments is one of the policy's own examples. The Play declaration (core feature, Motor, target users, video) and the listing text are Phase 8 work, and only if Gate G7 says go. Neither spike is uploaded to Google Play.
  - (b) Although tools are exempt from the policy's disclosure, each spike shows an explanation inside the app before it is used and needs an affirmative choice. Leaving the explanation (Back, Home or tapping away) is never taken as consent. Without consent Spike A turns itself off. The brief asks for explicit consent, and the policy text does not say whether the exemption also covers the User Data rule for camera access in the background, so the spikes meet both.
  - (c) No autonomy: one dwell (or one switch press) by the user produces at most one tap, one swipe or one global action. Nothing is planned, chained or repeated without a new dwell.
  - (d) The camera is used only as far as the platform allows it (ADR-045). Android's camera indicator is never hidden, no privacy control is worked around, and no camera foreground service is used.
  - (e) Narrower APIs first. Text entry uses an input method (Spike B), not the accessibility service. Spike A reads no window content (`canRetrieveWindowContent="false"`) and asks for no accessibility events.
  - (f) Data safety: both spikes collect nothing, because nothing leaves the device. Whether text that Spike B types into another app's field is an on-device transfer that counts as sharing is left to the Phase 8 review (TP-REL-05). The exception for a user-initiated transfer seems to apply, but the text does not settle it. *Phase 8:* the release has no input method, so the question does not arise for it; it stays open for a later keyboard.
  - (g) Neither spike captures the screen, so neither can bypass another app's `FLAG_SECURE`. The system pointer taps only where the user dwells, so a permission dialog is answered only by the user's own dwell, never automatically.
  - (h) For Phase 8: the text suggests that EyeAccess declares "Physical Therapy and Rehabilitation" and carries the disclaimer in its description, unless the regulatory adviser (D7) finds that it is a medical device. The owner completes the declaration, so the owner decides (TEST_PLAN TP-REL-05 and TP-REL-07).
- **Alternatives.**
  - Not declaring `isAccessibilityTool`: the disclosure would then be required anyway, Android would show its privacy notification after a while, and the flag would be wrongly left off for an app that qualifies.
  - Relying on the exemption and asking no consent in the app: allowed for tools, but the brief requires explicit consent.
- **Consequences.**
  - The Gate G7 decisions (PROJECT_PLAN §8.8) rest on these quotes.
  - A production version would need the Play declaration, a video, a listing that documents the API use, a privacy policy, a Data safety form and the Health apps declaration.
  - Google can change these pages without notice. They were read again for Phase 8, and must be read again before any upload.
- **Evidence.** Google Play Console Help (n.d.a; n.d.b; n.d.c; n.d.d; n.d.e; n.d.f; n.d.g), accessed 21 December 2026; (n.d.h; n.d.i; n.d.j; n.d.k; n.d.l), accessed 22 December 2026; all of these again, with (n.d.m; n.d.n; n.d.o; n.d.p; n.d.q; n.d.r; n.d.s; n.d.t), on 23 December 2026. Android Developers (2026w). FR §5.3.
- **Review trigger.** Any change to these pages, a rejected declaration, or a decision to publish either spike.

## ADR-045: Camera use while no EyeAccess screen is visible: tested with a separate probe app on emulators with a front camera

- **Status.** Accepted in Phase 7 as the test method. The results are in TEST_PLAN §3.7 (TP-SPIKE-04), and the Gate G7 decisions in PROJECT_PLAN §8.8 rest on them.
- **Context.**
  - Both spikes are meant to work while another app is in front, when EyeAccess has no visible activity.
  - What the documentation says:
    - Android 9: "If your app is running in the background on a device running Android 9, the system applies the following restrictions to your app:" … "Your app cannot access the microphone or camera." (Android Developers, 2026y).
    - Android 11 and later: "If your app starts a foreground service while running in the background, the foreground service cannot access the microphone or camera." (Android Developers, 2026z), and "The CAMERA runtime permission is subject to while-in-use restrictions." (Android Developers, 2026e).
    - The exemptions from the while-in-use restrictions include "A system component starts the service." (Android Developers, 2026f). "Your app is the device's current input method." is in a different list on the same page: the exemptions from the restrictions on *starting* a foreground service from the background.
    - `Context.BIND_INCLUDE_CAPABILITIES`: "If binding from an app that has specific capabilities due to its foreground state such as an activity or foreground service, then this flag will allow the bound app to get the same capabilities, as long as it has the required permissions as well." When the client is the top app and targets Android 11 or later, "the app needs to explicitly use BIND_INCLUDE_CAPABILITIES flag to pass all capabilities to the service so the other app can have while-in-use access such as location, camera, microphone from background." (Android Developers, 2026x).
    - Android 17's page on background audio grants while-in-use access to a "System started FGS: Foreground services are granted WIU access if they are started by system-server delegation (for example, from the Telecom jetpack library), or by system bindings representing an elevated foreground state to perform dedicated functionality (such as for a VoiceInteractionService)." (Android Developers, 2026aa).
  - No page read says whether an enabled accessibility service or an input method may use the camera when its app has no visible activity. The Android 16 and Android 17 behaviour-change pages (Android Developers, 2026a; 2026b; 2026ab; 2026ac) and the Advanced Protection Mode page (Android Developers, 2026ad) name no change to camera access or to accessibility services.
  - What the Android 16 source shows (the `android16-release` branch of the AOSP GitHub mirror; FR software sources):
    - The system binds an enabled accessibility service with `BIND_AUTO_CREATE | BIND_FOREGROUND_SERVICE_WHILE_AWAKE | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS | BIND_INCLUDE_CAPABILITIES` (`AccessibilityServiceConnection.java`).
    - It binds an input method whose keyboard is showing with `BIND_AUTO_CREATE | BIND_TREAT_LIKE_ACTIVITY | BIND_FOREGROUND_SERVICE | BIND_INCLUDE_CAPABILITIES | BIND_SHOWING_UI` (`InputMethodBindingController.java`).
    - `OomAdjuster.java` passes the client's capabilities through such a binding (`capability |= cstate.getCurCapability();`), and gives the system's own persistent processes `PROCESS_CAPABILITY_ALL`.
  - Inference, not documented: the process of an enabled accessibility service has while-in-use camera access while the screen is on, and the process of an input method while its keyboard is shown. The mirror has no Android 17 source, so for API 37 only a test can tell.
  - A confound: `OomAdjuster.java` gives a process that runs instrumentation `PROCESS_CAPABILITY_ALL_IMPLICIT`, which `ActivityManager.java` defines as the camera and microphone capabilities. An ordinary instrumented test inside the same app would therefore pass whatever the binding does.
- **Decision.**
  - The question is tested with a separate probe app, `:spike:cameraprobe`, a test fixture that is never shipped or uploaded. It is driven with `adb` only, without instrumentation.
  - A CI job starts a plain emulator (not a Gradle Managed Device) with an emulated front camera (`-camera-front emulated`), once with the API 36 and once with the API 37 Google APIs x86_64 image. On each, in this order:
    1. Control A, nothing running: a broadcast to the probe asks it to open the front camera and count frames for 3 s. Expected: refused.
    2. Accessibility service: the probe's accessibility service is enabled (`settings put secure`), Home is pressed, and the broadcast is sent again.
    3. Control B: the service is turned off and the broadcast sent again. Expected: refused, which shows that the result in step 2 came from the service.
    4. Input method: the probe's input method is enabled and chosen (`ime enable`, `ime set`), and a text field in another app (Spike B's test field) is opened. The keyboard is then shown while the probe app has no activity. As it is shown it opens the camera, keeps the count in memory, and a broadcast reads it.
    5. Control C: the keyboard is hidden and Home is pressed, and the broadcast is sent again. Expected: refused, which shows that the result in step 4 came from the keyboard being shown.
  - `scripts/camera_probe.py` runs these steps. It puts back the accessibility and keyboard settings it changes, so the same script can run on a test phone.
  - The probe counts frames from an `ImageReader` and closes each frame at once without reading it. It stores, logs and sends nothing; each result goes back as the broadcast's result string, which `am broadcast` prints.
  - The results count only if the controls were refused, the emulator has a front camera and the probe holds the camera permission. Otherwise the job reports the method as not valid on that image.
  - The job does not fail CI: it measures the platform, not EyeAccess.
  - Device check D-14 asks the same question with the real Spike A on a phone, watching Android's camera indicator.
  - If the camera is refused for a spike, that spike's Gate G7 decision is no-go. There is no workaround: no camera foreground service and no hidden or transparent activity.
- **Alternatives.**
  - An instrumented test inside the app: confounded by the instrumentation capabilities above.
  - A camera foreground service: starting it from the background loses camera access (Android Developers, 2026z), and Play limits that type to apps that "Continue to access the camera from the background" (ADR-044).
  - A transparent activity kept in front: it would work around Android's privacy controls, which the policy forbids (ADR-044).
- **Result (22 December 2026, run 51128375353).** On the API 36 and API 37.2 emulators the camera delivered frames to the probe while it had no visible activity: 81 and 87 frames in 3 s with its accessibility service on, and 89 and 88 frames in 3 s with its keyboard shown. All three controls were refused on both, so the results count (TEST_PLAN §3.7). The inference above from the Android 16 source held, and Android 17 behaves in the same way.
- **Consequences.**
  - An emulator shows what Android itself allows on that image, not what a phone maker's build does. D-14 covers a phone.
  - Android 9 to 15 (API 28 to 35) are not tested by this job.
- **Evidence.** Android Developers (2026a; 2026b; 2026e; 2026f; 2026x; 2026y; 2026z; 2026aa; 2026ab; 2026ac; 2026ad; 2026aj; 2026ak). FR software sources: the AOSP files named above, and LineageOS's copy of Android 16's camera service. TEST_PLAN §3.7.
- **Review trigger.** A new Android version, a device result that differs from the emulators, or documentation that states the rule.

## ADR-046: Spike A, a system pointer: an accessibility service in its own module, only in a separate `spike` build

- **Status.** Accepted in Phase 7 as an experiment. It is not part of the app's default experience or of any release, and it is not ready for users. **Gate G7 (22 December 2026): not in the Phase 8 release; it may be developed further afterwards, under the conditions in PROJECT_PLAN §8.8.**
- **Context.**
  - ADR-010 and the Phase 7 instruction: an accessibility-service pointer in its own optional module, off by default, enabled only in Android's own accessibility settings after an explanation in the app and the user's explicit consent, which serves only the user's assistive purpose.
  - The service guide says `android:canRetrieveWindowContent` "Must be true if your service needs to inspect the UI hierarchy (for example, to read text from the screen)", and `android:canPerformGestures` "Must be true if you intend to dispatch gestures (like swipes or taps) programmatically." (Android Developers, 2026g). A pointer that taps where the user looks needs the second and not the first.
  - The Google Play requirements are in ADR-044, and camera use without a visible activity is tested as ADR-045 describes.
- **Decision.**
  - *Where the code lives.* An Android library, `:spike:pointer`, used only by a new `spike` build type of `:app` (a copy of `debug` with the application ID suffix `.spike`). The debug and release builds, which the tests, pilots and device checks use, do not contain it. The manifest audit (TP-PRIV-01) fails for them if a spike component appears.
  - *How it reaches the gaze tracker.* In the `spike` build only, an application class (`SpikeApplication`, in `app/src/spike`) extends `EyeAccessApplication` and gives the service the app's gaze tracker, calibration profiles, settings and camera through a small interface (`SystemPointerHost`). The service and the app therefore share one camera session, one calibration and one set of settings. Outside the spike build, nothing in the app refers to the spike.
  - *What it asks Android for* (`res/xml/system_pointer_service.xml`): gestures only (`canPerformGestures="true"`), no window content (`canRetrieveWindowContent="false"`), no accessibility events (no `accessibilityEventTypes`), and `isAccessibilityTool="true"` (ADR-044 a). The service's settings activity is its explanation screen.
  - *Consent.* The explanation screen says what the pointer does, that the camera then runs while other apps are in front, that Android shows its camera indicator, what is kept (only the consent itself) and how to turn it off. It needs an affirmative choice ("I agree"), and only then offers Android's accessibility settings. If the service is turned on without that consent, it opens the explanation and turns itself off (`disableSelf`). Consent can be withdrawn on the same screen, which also turns the service off.
  - *What it does.* It draws a pointer ring with dwell progress over other apps, in an accessibility overlay that takes no touches, and a bar of large targets in two rows: Back, Home, Recent apps, Notifications, Scroll up, Scroll down, Pause and Turn off. A status line comes and goes below the two rows, so that it never moves a target while the user looks at it. A dwell outside the bar taps once at the mean of the fixation (`dispatchGesture`); a dwell on a bar target performs that one action. Each selection needs a new dwell, as in the app (ADR-044 c). The dwell time is the user's setting, and the dwell logic reuses the engine's `DwellStateMachine`.
  - *When it stops.* The camera runs only while all of these hold: consent given, eye control on in the app's settings, a calibration that fits the screen (or head control set up), the screen on, and no EyeAccess screen visible (EyeAccess then uses its own gaze control). It runs on while the pointer is paused, because Resume is selected by looking at it; the explanation screen says so. When the service stops the camera, it puts back the profile and pointer settings the app had set.
  - *What it never does.* It reads no window content, no screenshots, no accessibility events and no text. It stores nothing but the consent. It logs, prints and sends nothing. The source audit (TP-PRIV-05) fails on any use of the window-content, event-source, screenshot or screen-capture APIs in the module.
- **Alternatives.**
  - The spike inside `:app`'s main code behind a setting: every debug and release build would contain the service, and a setting could turn it on by mistake.
  - A separate app with its own camera and calibration: a second calibration and a second copy of the tracker, with no gain for the question Phase 7 asks.
  - Reading the screen to place taps on controls (`canRetrieveWindowContent`): more accurate taps, but it reads the screen content of other apps, which the brief forbids unless pointing needs it, and the narrower gesture API is enough for a tap at a point (ADR-044 e).
- **Consequences.**
  - A tap goes where the pointer is, so its accuracy is the gaze accuracy (TP-ACC-01, not yet measured on a device). Small controls of other apps will often be missed. A production version would need a way to aim more finely without reading the screen, for example a second, magnified grid of targets around the first fixation.
  - **A missed tap can still act.** A tap beside the intended control may press another one: in another app it can call, send, buy or delete, and in Android's own dialogs it can grant a permission. The pointer cannot know what is under it without reading the screen. In EyeAccess itself, selections go to its own large controls, and a page's links are chosen from a list, so this risk is new. A production version needs a second step before any tap outside its bar (the magnified grid could be that step), a pointer that starts paused, and a study of wrong taps before anyone relies on it.
  - The explanation screen is operated by touch or by another assistive service; turning the service on in Android's settings is not operable by gaze. A production version needs both to work with EyeAccess's own gaze control, or a helper's setup (risk R4).
  - Delete all data does not clear the spike's consent; withdrawing consent does.
  - Turn off needs 1.5 times the dwell time. Afterwards only Android's accessibility settings can turn the pointer on again, which a person who cannot touch the screen reaches only with help or another assistive service.
  - While the pointer cannot run (eye control off, no camera permission, no calibration that fits the screen, or no head centre), its bar stays over the other app with a message, although nothing on it can be selected by gaze then. A production version needs a smaller sign that takes no space from the app below.
  - The spike does not check for the lock screen. With the screen on and the device locked, the pointer keeps running and can tap what the lock screen shows. A production version must decide what the pointer may do there.
  - **The spike does not keep the screen on** (found in Phase 8 with ADR-022's amendment, from the code; not tested). While the user reads and nothing is tapped, the phone can go dark over another app, and the pointer stops with it. A production version must keep the screen on while the pointer is in use, and not with the window flag that apps use: the guide says it "may only be set in an activity, never in a service or other app component" (Android Developers, 2026bg).
  - Each tap ends any touch the user is making: for `dispatchGesture` the reference says "Any gestures currently in progress, whether from the user, this service, or another service, will be cancelled." (Android Developers, 2026v).
- **Evidence.** Android Developers (2026g; 2026v; 2026w). ADR-044 and ADR-045. Project Gameface declares its cursor service with `BIND_ACCESSIBILITY_SERVICE` and only the CAMERA permission (FR software sources).
- **Review trigger.** One of the Gate G7 conditions is met or fails (PROJECT_PLAN §8.8), D-14's results, or a change in the policy text (ADR-044).

## ADR-047: Spike B, an input method that reuses the gaze keyboard: its own app, with no network permission, no reading of the field and no learning

- **Status.** Accepted in Phase 7 as an experiment. It is not part of the app's default experience or of any release, and it is not ready for users. **Gate G7 (22 December 2026): not in the Phase 8 release; it may be developed further afterwards only together with Spike A (PROJECT_PLAN §8.8).**
- **Context.**
  - The Phase 7 instruction: an input method in its own optional module that reuses the gaze keyboard, with no network access, no logging of keys and no learning of typed words, and that respects each field's password and privacy flags, as the API reference defines them.
  - The API reference and the input-method guide (Android Developers, 2026ae; 2026ag; 2026ah):
    - `IME_FLAG_NO_PERSONALIZED_LEARNING`: "Flag of imeOptions: used to request that the IME should not update any personalized data such as typing history and personalized language model based on what the user typed on this text editing object."
    - `TYPE_TEXT_FLAG_NO_SUGGESTIONS`: "Flag for TYPE_CLASS_TEXT: the input method does not need to display any dictionary-based candidates."
    - For an input type it does not know: "IME authors: If the class is not one you understand, assume TYPE_CLASS_TEXT with NO variation or flags."
    - Passwords: "Hide the password in your UI, both in the input view and in the candidates view. Don't store passwords on a device." and "Users might use punctuation in passwords or user names, so your IME must provide many different characters to let users enter a password and access the device."
  - The gaze keyboard (`KeyboardScreen`, ADR-026 to ADR-028) already masks passwords, offers no suggestions for them, stores nothing and learns nothing (ADR-015, ADR-016).
- **Decision.**
  - *Where the code lives.* A separate application module, `:spike:keyboard`, with its own application ID. Its manifest requests no permission, so it has neither INTERNET nor CAMERA; the merged manifest holds only the signature permission that AndroidX Core defines for its own receivers, as the app's does. The manifest audit (TP-PRIV-01) checks that. Its release build is not made. It depends on `:feature:keyboard`, `:core:ui` and `:core:model` (the keyboard brings `:core:engine` with it), so it reuses the app's keyboard. The app's keyboard screen got a compact form for it (`compact = true`): no header, because the spike's bar has Hide; one line of typed text; and only the height that the grouped keys need to fit on one page.
  - *The input method.* `GazeInputMethodService` shows `KeyboardScreen` in the keyboard window, which is as high as the bar, the typed text and the keys need, and at most 80 % of the screen's height. The first version took a fixed 60 %; on the CI emulator's small phone the main keys then did not fit on one page. Done sends the typed text to the field with `commitText`. A bar above the keys offers Enter (the field's own action with `sendDefaultEditorAction`, or an Enter key press when the field has none), Delete in field (one Delete key press), Hide, and either Next keyboard (`switchToNextInputMethod`), when Android asks keyboards to offer it, or Choose keyboard (Android's own list).
  - *Leaving the keyboard.* Android's Back, Hide and Next keyboard all go through the keyboard's own Cancel, which asks first when typed text would be lost. Typing by eye is slow and a wrong target is easily selected, so no single selection loses the text.
  - *Back on Android 16.* The spike's app opts out of predictive back (`android:enableOnBackInvokedCallback="false"`). Without the opt-out, the Android 16 source registers the Back handling of a keyboard whose app targets API 36 as a system callback, which "indicates to the receiving process (application process) that a predictive IME dismiss animation may be played instead of invoking the callback." (AOSP `InputMethodService.java`): Android could close the keyboard, and drop the typed text, without asking it. The guide's opt-out: "To opt out, in AndroidManifest.xml, in the <application> tag, set the android:enableOnBackInvokedCallback flag to false." (Android Developers, 2026ai). The spike's practice screen keeps predictive back on, so that TP-SPIKE-03 sends Back as an app that targets Android 16 would.
  - The keyboard is never shown fullscreen (`onEvaluateFullscreenMode` returns false), so Android shows no copy of the field's text in it, and it is shown even when a hardware keyboard is attached. It declares no subtypes: the keyboard's own language key switches between English and Greek.
  - *What it reads from the field.* Only `EditorInfo.inputType` and `imeOptions`. It never reads the field's text, its selection, its hint or its extras, so the keyboard always starts empty. The source audit (TP-PRIV-05) fails on any use of the text-reading `InputConnection` calls or those `EditorInfo` fields in the input-method code.
  - Android may still give the keyboard's process some of the field's text. From API 30 the reference of `EditorInfo.setInitialSurroundingText` says: "Editors may use this method to provide initial input text to IMEs. As the surrounding text could be used to provide various input assistance, we recommend editors to provide the complete initial input text in its View.onCreateInputConnection(EditorInfo) callback." (Android Developers, 2026ag). The spike never reads it, which the audit checks, but the text is in its process.
  - *Field rules* (`FieldPolicy`, pure Kotlin):
    - The password variations (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD` and `TYPE_NUMBER_VARIATION_PASSWORD`) open the keyboard's password mode: the text is masked, no suggestions are shown, speech is off, and the keyboard window is marked secure (`FLAG_SECURE`).
    - `TYPE_TEXT_FLAG_NO_SUGGESTIONS` turns suggestions off. Address and e-mail variations open the address layout; the search action opens the search mode; any input class the spike does not know is treated as plain text, as the reference says.
    - Number, phone and date fields get the keyboard without word suggestions; a number password is a password.
    - Nothing is learned from any field, whatever `IME_FLAG_NO_PERSONALIZED_LEARNING` says, because the keyboard has no learning at all.
    - Fields of type `TYPE_NULL` also get the text through `commitText`, although the `InputType` reference says that for them "the input method will need to run in a limited 'generate key events' mode, if it supports it" (Android Developers, 2026ah). Android's `BaseInputConnection`, which such views usually return, turns committed text into key events when it is not a full editor: "only if fallback mode, a key event is sent for the new text" (AOSP `BaseInputConnection.java`). Text longer than one character arrives as one key event that carries all of it, which some such views may not accept.
  - *No camera of its own.* The keys respond to taps: from a touch, from Switch Access, or from Spike A's dwell taps. Gaze typing into another app therefore needs Spike A as well, or a camera in the input method, which ADR-045's results decide.
  - *What it never does.* It stores, logs and sends nothing; the typed-text rules of the source audit apply to the whole input-method package. The app's explanation screen has two practice fields whose text Android does not save either (`isSaveEnabled = false`).
- **Alternatives.**
  - Reading the text around the cursor to offer corrections: more useful suggestions, but it reads what the user typed in other apps.
  - The input method inside `:app`: it would give the input method the app's INTERNET permission, and a keyboard that can reach the network is what the instruction rules out.
- **Consequences.**
  - The keyboard window covers most of a small phone's screen in portrait (the height measured on the CI emulator is in TEST_PLAN §3.7), because the keys stay large enough for gaze (ADR-008). The field may be hidden behind it, so the keyboard shows the typed text itself. In landscape there is room for about one row of keys, and the others are on further pages.
  - With Spike A's bar at the top as well, almost nothing of the app below stays visible on a small phone. A production version needs a smaller keyboard, a smaller bar, or both.
  - Enter in field and Delete in field act on the field, not on text still waiting in the keyboard, so Enter does not send that text. Choosing another keyboard in Android's own list drops it.
  - The Android 16 behaviour-change page calls the opt-out temporary (Android Developers, 2026a). A production version needs Back handling that keeps typed text with predictive back on, for example by keeping the text when the keyboard is closed.
  - Whether the typed text going into another app's field counts as sharing in Play's Data safety form is left to Phase 8 (ADR-044 f).
- **Evidence.** Android Developers (2026a; 2026ae; 2026af; 2026ag; 2026ah; 2026ai). FR software sources: AOSP `BaseInputConnection.java`, `InputMethodService.java`, `ParsingPackageUtils.java` and `ImeBackAnimationController.java` (`android16-release`). ADR-015, ADR-016, ADR-044 and ADR-045.
- **Review trigger.** Spike A's Gate G7 conditions (PROJECT_PLAN §8.8), D-14's results, or a change in the input-method reference.

---

## ADR-048: Android's screen reading for AI features (Content Capture) is turned off

- **Context.**
  - "Content Capture is enabled by default on certain devices to allow on-device AI features to analyze screen contents for intelligent experiences." (Android Developers, 2026b, read again on 23 December 2026.) What it could read in EyeAccess includes typed text, the addresses of web pages and their contents.
  - The user's rule is "Never collect unrelated screen content or typed information". Android's feature is not EyeAccess's, but the app can refuse it.
  - The API is `ContentCaptureManager.setContentCaptureEnabled(false)`, from API 29. In Android 17 it is deprecated, and "For apps that target Android 17 (API level 37) or higher, calling setContentCaptureEnabled(false) no longer disables Content Capture." (*ibid.*)
  - `FLAG_SECURE` also stops it, but blocks screenshots and screen sharing as well. ADR-033 rejected that for the whole app: people who need help often share their screen with a helper.
- **Decision.**
  - `MainActivity` turns Content Capture off when it starts, on API 29 and later. The source audit (TP-PRIV-05) fails if the call disappears or if any code turns it on.
  - This works only while the app targets API 36, which is one reason to stay there (ADR-004).
- **Alternatives.**
  - `FLAG_SECURE` on every screen: see above.
  - `FLAG_SECURE` only on the keyboard and the browser: these are the screens a helper most needs to see. It remains the option to reconsider when target 37 becomes necessary.
  - Doing nothing: typed text and visited pages could be read by features that the user never chose in EyeAccess.
- **Consequences.** Android's own features that rely on Content Capture do not work in EyeAccess.
- **Evidence.** Android Developers (2026b; 2026ao). On the CI emulator with 16 KB pages, Android offered no Content Capture service, so a test can only show that the call is made. **Its effect has not been seen on a device.**
- **Review trigger.** The move to target 37; a new way to turn Content Capture off.

---

## ADR-049: The release build, and how it is tested

- **Context.**
  - Google Play takes an Android App Bundle and makes the APKs for each device from it.
  - R8 shrinks, renames and optimises the release build. Since AGP 9 it also shrinks resources and moves classes to other packages. Tests that run inside the debug app say nothing about that.
  - The app has its own language setting (ADR-042), and Google Play normally sends a phone only the languages that the phone uses. "For apps that offer a language picker inside the application … Either set the `android.bundle.language.enableSplit` property to false" (Android Developers, 2026at).
- **Decision.**
  1. **An App Bundle** with R8 and resource shrinking, and with both languages in every download (`bundle { language { enableSplit = false } }`). `scripts/check_bundle.py` asks bundletool what the bundle holds: IDs, API levels, 16 KB page alignment, both languages complete, the native libraries, the model, the word lists and the notices.
  2. **No signing configuration.** The build output is unsigned. Only the owner signs, with a key that never enters the repository or CI ([RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) §5). CI signs its test installation with a key that it makes and throws away. In the same way, with Android's `apksigner` (Android Developers, 2026bd), it signs a release APK that can be downloaded from the run and installed on a phone, so that the first phone check (D-15) needs no developer account, no key and no computer. The repository is public, so anyone who is signed in to GitHub can download that APK too, for 90 days; the debug APK has been offered in the same way since Phase 1, for 14 days at a time. The APK has the placeholder ID, and its privacy policy says that it is a test version that has not been published.
  3. **Tests of the release build from outside.** The module `:releasecheck` holds only instrumented tests. They operate the installed app with UI Automator, which "lets you test an app from outside of the app's process. This lets you test release versions with minification applied." (Android Developers, 2026ax.) `scripts/release_check.py` lets bundletool install the APKs that Google Play would make, runs these tests, and measures files, logs and network traffic meanwhile.
  4. **Six emulators:** API 28, the oldest version the app supports; API 30 and API 33, for the camera on versions older than Android 16; API 36; API 36 with 16 KB pages; and API 37, because Android 17 changes some things for every app.
  5. **No baseline profile.** A profile may only be added if its effect can be measured, and Android's guide says of emulators that one "isn't representative of real user devices … You should use a physical device to benchmark instead" (Android Developers, 2026az). There is no device here.
  6. **Both system-wide spikes stay out.** They are separate builds; the manifest audit of the release build allows no accessibility service and no input method (Gate G7).
- **Alternatives.**
  - Running the existing instrumented tests against a minified build: R8 removes what the tests call, and the tests must be signed with the app's key.
  - Split languages with on-demand download through the Play Core library: another Google library, and a language change would need the internet.
- **What the first run found: the release build could not track anyone's eyes.** On API 36 and API 37 the app said "Face detection could not start" (CI run 51413585631). Every test of the debug build had passed, and the release build had been built in every phase, but never run. R8 had broken MediaPipe in two places:
  1. *Its logging library, Flogger, finds the class that a logger belongs to by looking for `FluentLogger` on the call stack.* R8 had moved that method into its callers, so MediaPipe's `Graph` class could not be loaded ("no caller found on the stack for").
  2. *Protocol buffers read the fields of their messages by name.* MediaPipe's own messages were kept, but MediaPipe also uses messages of the library itself, such as `Any` for the options of each task ("Field typeUrl_ for … not found").

  Neither library ships rules for R8. Both faults were reproduced outside Android with the same library versions and R8 9.5.39: with either rule alone, the other fault stays; with both, both are gone. The rules are in `core/tracking/consumer-rules.pro`. **A release build therefore counts as working only when it has run**, not when it has been built.
- **Updates, and names that outlive a version.** Navigation 3 writes the class name of every open screen into Android's saved state and later looks the class up by that name (`NavKeySerializer` in its source), and R8 may choose other names in every version. If Android handed a new version the state that an old one had saved, the app could crash at its first start after the update. Android 16 does not: its source stops an app before it installs an update and removes the app's screens together with their saved state (`PackageFreezer`, `RootWindowContainer`, `WindowProcessController`). The release check confirms it on API 28, API 30, API 33, API 36, API 36 with 16 KB pages and API 37: after an update the app starts at Home. The names are kept all the same (`app/proguard-rules.pro`; `scripts/check_bundle.py` checks it), because that costs nothing and other Android versions were not tried. The release check installs the app over itself while it waits in the background, as an update does; it uses the same version, so it does not show that a later version reads what an earlier one stored.
- **A face for the emulators.** The emulator can use a picture as its front camera (Android Developers, 2026bc). `scripts/face_picture.py` fetches a portrait in the public domain, and the release build must find its face. This tests the whole way from the camera to the face model. It says nothing about eye control, because a picture looks nowhere. A picture does hold its head still, though, and head control puts the pointer of a still head in the middle of the screen. So `HeadControlTest` can test the rest of the way too: the pointer must open the button that lies there by dwell, without a touch.
- **Consequences.**
  - Testing takes longer: six more CI jobs.
  - Tests from outside can only see what accessibility services see, so a control without a name fails them. That is useful here.
  - The emulators' own limits stay: no living face, no real speed. D-15 covers those.
- **Evidence.** CI run 52566583198 (TEST_PLAN §3.8). Android Developers (2026at; 2026av; 2026aw; 2026ax; 2026ay; 2026az; 2026bc; 2026bd).
- **Review trigger.** An upgrade of AGP, R8 or bundletool; a test device, which would allow a baseline profile.

---

## ADR-050: Third-party notices from one register that CI compares with the release build

- **Context.**
  - The Apache License asks for a copy of the licence, for any NOTICE file and for a note on changed files; the BSD and MIT licences ask for their copyright notice and text; CC BY-SA 4.0 asks for attribution.
  - The release build contains 149 library modules. MediaPipe's NOTICE alone has 3.2 MB and 287 entries.
- **Decision.**
  - One register, `app/src/main/assets/notices/notices.json`, holds every component with its copyright, its licence and the modules it covers. The screen *Licences and notices* shows it, with all licence texts and MediaPipe's whole notice page by page, without the internet.
  - MediaPipe's notice is taken from its archive when the app is built (a small Gradle plugin in `build-logic/`), so it always belongs to the version in the app. If an archive has no notice any more, the build stops.
  - `scripts/third_party_notices.py` compares the register with the App Bundle: every library has an entry, its published licence matches, every notice in its archive is shown, and nothing is left over (TP-REL-04).
  - What each part asks for, the model cards' terms and the entries that need a lawyer's look are in [docs/THIRD_PARTY.md](docs/THIRD_PARTY.md).
- **Alternatives.** Google's `oss-licenses` plugin: it needs a Google Play services library, which is on the deny-list. A hand-written list: nobody would notice when it becomes wrong.
- **Consequences.** The App Bundle grew by 0.26 MB with them, from 42,263,654 to 42,523,465 bytes (CI runs of commits `47fc426` and `033470a`). An upgrade of a library can fail the build until its licence has been read.
- **Evidence.** The licence texts were compared with each project's own copy. **One exception:** the licence of libyuv, part of CameraX, was not reachable on its own site; its text comes from two mirrors that are identical. CI run 51413585631: "149 libraries of the release build are covered by 18 components and 5 licences".
- **Review trigger.** Any new or upgraded library, model or word list; legal advice (D2, D3, D7).

---

## ADR-051: The privacy policy comes from the app's own texts, and says what others learn

- **Context.**
  - Google Play asks for a privacy policy on the web and in the app, for every app (Google Play Console Help, n.d.s), and says what it must cover (n.d.e).
  - Two separate texts would soon differ.
  - Some data leaves the phone although EyeAccess sends none of its own: web pages are loaded from their servers.
  - **Every website can see the app's identifier.** Android System WebView puts it into the header `X-Requested-With` of each request. The WebKit release notes say that "the removal of the X-Requested-With header in WebView has been canceled, and the header will again be sent on all requests" (Android Developers, 2026ba). TP-PRIV-08 confirms it, together with the phone's model and Android version in the browser identification.
- **Decision.**
  1. **One source.** The policy is written in the app's string resources, in English and Greek. `scripts/privacy_policy.py` makes the two web pages from them, and CI fails when the pages differ from the app.
  2. **The publisher's data in one file.** `config/publisher.json` holds the application ID, the developer's name, the privacy contact and the policy's address. While they are missing, the app says that it is an unpublished test version, and the pages are marked as drafts.
  3. **The policy names what others learn:** what every website receives, what Google gets when the user turns Safe Browsing on, what the phone's speech engine gets, and that Android may send Google crash reports if the user has agreed to that in Android.
  4. **The header stays.** Replacing it on every request (`Profile.addCustomHeader`, Android Developers, 2026bb) would make requests to other sites need the site's permission first, according to Chromium's source (`cors_url_loader.cc`), and would break pages. That was read, not measured. Instead the policy discloses the header, and the owner is advised to choose an application ID that says nothing about eyes or disability (ADR-018).
  5. **What a web page keeps.** Text entered in a web page can appear in it again after *Back*, and the policy says so. According to Chromium's source, a tab keeps the state of form fields with each page of its history, but not of password fields and not where the page has turned autocomplete off (`html_form_control_element_with_state.cc`, `password_input_type.cc`); the same record has a place for the data of a form that was sent (`page_state_serialization.h`). EyeAccess never saves a tab's state, so all this ends when the tab closes. That was read, not measured.
  6. **Every sentence was checked against the code** on 24 December 2026. The check found what the policy had left out: that a calibration stores how wide the eyes are usually open and the estimated distance from the screen; that quick answers are spoken without *Speak*; that a touch on a field of a web page could open the phone's own keyboard, another app (since ADR-054 it opens the gaze keyboard, and the policy says that instead); and what the gesture switch looks at. It also found that eye control stayed off when head control was set up (ADR-022).
  7. **Data safety:** the draft answer is that no data is collected or shared; the reasons are in [docs/PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md) §3. The owner confirms it.
- **Alternatives.** A policy generator or a template: it would describe an app in general, not this one. A separate web page: see "One source".
- **Consequences.** Any change to the way the app handles data must change the policy text in both languages, the web pages and the declarations. The release guide says so.
- **Evidence.** TP-PRIV-08, TP-REL-05, TP-REL-07. Google Play Console Help (n.d.b; n.d.e; n.d.s; n.d.w). FR software sources.
- **Review trigger.** Any new data flow; legal advice (D7); a change of the header in WebView.

---

## ADR-052: What lies over a web page has two colours; the tests cover all four colour schemes

- **Context.**
  - EyeAccess has four colour schemes: high contrast (the default) and standard, each light and dark (ARCH §12). Until Phase 8 the tests had drawn the app's screens in the high-contrast light scheme only.
  - A web page can have any colour, whatever the phone's mode. The pointer, the scanning highlight, the frames of the areas and the *Pause* button lie over it.
  - In dark mode the pointer was a light ring with a white border. On a white page it had 1.3:1 (high contrast) or 1.7:1 (standard) and could hardly be seen. The *Pause* button had no ground: its word stood in the middle of the page's text.
- **Decision.**
  1. **Two colours.** The pointer and the scanning highlight are a line in the scheme's `primary` with a border in its `surface`; the frame of an area is a line in `onSurface` with a band in `surface`. The two differ by at least 9:1 in every scheme. W3C's technique C40 gives the reason: "As long as the two indicator colors have a contrast ratio of at least 9:1 with each other, at least one of the two colors is guaranteed to meet 3:1 contrast with any solid background color" (W3C, n.d.b).
  2. **A darker blue** in the standard light scheme, `1A4480` instead of `2459A8`: 9.2:1 on `surface` instead of 6.6:1.
  3. **Outlined buttons have a ground** in the surface colour. Only the frames of the areas are see-through, because the page has to show in them.
  4. **All four schemes are tested.** `OverPagesTest` draws these four things over a white page, a black one and the grey that is the hardest for the scheme, and counts the pixels that have 3:1 or more against the page (TP-A11Y-03). `AccessibilityChecksTest` visits every screen in each scheme (ADR-043).
- **Alternatives.** One fixed pair of colours for every scheme: the pointer would no longer have the colour of the app's other marks. Drawing the pointer in the inverse of what is under it: on a middle grey the inverse is a middle grey too.
- **Consequences.** On a picture or a pattern the rule gives no guarantee; C40 says so itself. The *Pause* button now hides the corner of the page that it lies on.
- **Evidence.** TP-A11Y-01 and TP-A11Y-03 (TEST_PLAN §3.8). W3C (n.d.b).
- **Review trigger.** A new colour scheme; anything new that lies over a page; a finding in D-11.

---

## ADR-053: The calibration's report says when the pointer hardly follows the eyes, and leaves the choice to the person

- **Status.** Accepted in Phase 8. The limit is an initial value until there is pilot data (D4).
- **Context.** After the twelve check targets, the report gives numbers: the typical distance from the target, the steadiness, the frames without a face. A person who has just calibrated, or their helper, cannot know from "4.2 cm" whether that is of any use. A calibration can also finish when the eyes followed nothing, for example with a still portrait before the camera, and the report then offered *Save and use* first, like any other.
- **Decision.** The typical distance from the check targets is compared with the distance that a pointer resting in the middle of the screen would have (`ValidationMetrics.hardlyFollowsTheEyes`). From half of that distance on, the report begins with *The pointer hardly follows your eyes*. It says what to check, names head control as another way, and puts *Calibrate again* before *Save and use*. On a phone whose screen measures 6.8 × 14.7 cm the resting distance is about 5.2 cm, so the notice comes from about 2.6 cm (computed).
- **Alternatives.**
  - Gate G3's limits (1.5 cm and 0.5 cm): they ask whether the app is good enough for a release. A person at 2 cm can still use large targets.
  - The recommended target size (ADR-008): at Gate G3's own limits it is 5 cm, 2 × (1.5 + 2 × 0.5), which fits once across a phone. The notice would come so often that nobody would heed it.
  - Not letting the person save: for someone who can reach no more, a pointer that is 3 cm off may still be better than none. The app should not decide that.
- **Consequences.** Below the limit the report says nothing about whether the result is good enough; its numbers stay. After a quick recalibration it still shows the numbers of the last check (ARCHITECTURE §8).
- **Evidence.** TP-UNIT-11, TP-INST-15 (TEST_PLAN §3.8). No data from people.
- **Review trigger.** Pilot data (TP-ACC-01, TP-UX-01): how often the notice comes, and whether people above the limit could still select what they meant.

## ADR-054: No window of the phone itself opens for the pointer: no keyboard, calendar, colour picker or list

- **Status.** Accepted in Phase 8.
- **Context.** Whoever points with the eyes or the head can select only what EyeAccess draws. A window of the phone itself lies over EyeAccess or takes half of its room. The pointer cannot use it, and EyeAccess, which has no accessibility service (ADR-010), cannot close it.
  - EyeAccess presses a page's links and buttons with a tap (ADR-029), and the page takes that for a touch. According to Chromium's source, two things follow. After the first tap, every field that gets the focus brings up the phone's keyboard: "bring up the keyboard if there's been any gesture since load" (`element.cc`). And for 5 seconds after a tap (`user_activation_state.h`) a page's script can open a calendar, a clock, a colour picker or a list.
  - **The keyboard was seen** in CI run 51702108232 on API 36: after the pointer had pressed a button and filled a field, the page had about a fifth of the screen's height left. The other windows were found by reading the source. No test had a page that asks for one.
- **Decision.**
  1. **The phone's keyboard stays closed in the whole app.** The window has the flag `FLAG_ALT_FOCUSABLE_IM`, which "prevents this window from becoming the target of the input method" (Android Developers, 2026bi). It is set before the window is shown and never cleared.
  2. **A touch on a page's text field opens the gaze keyboard for it.** So a helper who touches a field gets the same keyboard as someone who chooses it in *Links*.
  3. **For 6 seconds after each tap by the app, the web views have no activity** (ADR-031). WebView then opens no calendar, clock or colour picker, and a list closes at once with nothing chosen (`DateTimeChooserAndroid`, `ColorChooserAndroid`, `ColorPickerBridge` and `SelectPopupDialog`, read for WebView 69, 83, 109 and 133). After a finger's touch these windows open as in any browser. EyeAccess offers a page's own lists in a window of its own (ADR-029).
- **Alternatives.**
  - *Allow the phone's keyboard after a finger's touch and forbid it for the pointer.* In real use a helper touches the page first, and then the person goes on with the eyes. Android 9 can also show the keyboard for a window that was allowed to have it earlier, according to its source.
  - *Close the keyboard whenever it opens.* It would still appear for a moment and move the page while a tap is on its way, and the page can ask for it again at any time.
  - *Never give the web views an activity.* Nobody could use a page's calendar any more, not even by touch, and Android's documentation asks for an activity.
  - *Give them an activity only after a finger's touch.* TalkBack and Switch Access press without one, and their users would lose the calendar.
- **Consequences.**
  - No other keyboard app works in EyeAccess's web pages, and neither does its voice typing. The keys of a connected keyboard do.
  - **Fields inside a frame cannot be typed into at all**, except with a connected keyboard: *Links* does not list them, and a touch on one brings up no keyboard. Many card payments use such frames.
  - With TalkBack or Switch Access, activating a page's text field brings up no keyboard. *Links* offers the field.
  - A page's button that opens a calendar, a colour picker or a list does nothing for the pointer. Fields for a date, a time, a colour or a range are not listed. A form that needs one cannot be completed without a touch.
  - During the 6 seconds these windows do not open for a finger either.
  - On a tablet a page's list can open as a drop-down window (`SelectPopupDropdown`). Whether it stays closed was not checked.
- **Evidence.** TP-INST-09 on emulators with Android 9 and Android 16 (`browsingNeedsNoTouch`, `aPageOpensNoWindowOfThePhoneAfterTheAppsOwnTap`, `aTouchOnAFieldOpensEyeAccessKeyboard`), and `AppNavigationTest.thePhonesKeyboardStaysClosed`. Phone makers' own keyboards: D-15, step 3, not yet run.
- **Review trigger.** TP-UX-03 or testers who need a date field, a payment form or another keyboard. Then: a setting for helpers, or a calendar of EyeAccess's own.
