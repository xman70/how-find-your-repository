# EyeAccess: Test Plan

**Status:** Phase 1 tests implemented and run in CI. Every automated test passes (CI run 48230691601); the manual checks have not been run. Results are in §3.1. Each phase adds its tests and reports the real results.
**Date:** 8 December 2026; Phase 1 update 9 December 2026
**Related:** [Project plan](PROJECT_PLAN.md) (gates in §4) · [Architecture](ARCHITECTURE.md) · [Decisions](DECISIONS.md) · [Feasibility report](docs/FEASIBILITY_REPORT.md)

---

## 1. Principles

1. **Test what matters for safety first.**
   - Nothing is selected without deliberate dwell.
   - Tracking loss is visible.
   - Privacy and security rules hold.
2. **Pure logic is tested on the JVM.** The engine has no Android, clocks or I/O (ARCHITECTURE R-3), so dwell, filtering, calibration and the text rules are unit-tested quickly and deterministically.
3. **Replay, never record images.**
   - Regression tests for the gaze pipeline use **landmark-only traces** (numbers), recorded from **consenting team members**.
   - Traces are never taken from end users.
   - No images or video are recorded at any point.
4. **Honest reporting.**
   - Every phase report gives the actual commands, outputs and numbers.
   - A test that was not run is reported as not run.
   - Pilot results from non-disabled participants are labelled **non-representative** (Istance et al., 2012).
5. **Privacy and security rules are acceptance criteria** (§6, §7). A failure blocks the gate.

## 2. Test levels and tools

| Level | Scope | Tools | Runs where |
|---|---|---|---|
| JVM unit | `:core:model`, `:core:engine`, keyboard rules, URL policy, parsers, serializers | JUnit 4. The version is pinned in Phase 1 (ARCHITECTURE §17). | CI and locally (`testDebugUnitTest`; `test` for JVM modules) |
| Instrumented | Compose UI, navigation, DataStore, permissions, camera lifecycle, WebView configuration | AndroidX Test, Compose UI test, UI Automator 2.4.1 | Emulators (API 28, API 36, 16 KB image) and devices |
| Replay | Engine pipeline from landmark traces to cursor and selections | JVM tests with JSON trace fixtures | CI |
| Performance | fps, latency, landmark presence, thermals, battery, startup | In-app counters (in memory, shown on screen); Macrobenchmark 1.5.0 | Physical devices (§9) |
| Static | Lint, dependency deny-list, manifest audit, code-search rules | Android Lint; Gradle or unit-test checks | CI |
| Human studies | Accuracy, selection, typing, browsing, workload, usability | Protocols in §4, §5 and §8 | Lab; later, with intended users under ethics approval |

---

## 3. Unit, instrumented and replay tests

| ID | Phase | Test | Pass criterion |
|---|---|---|---|
| TP-UNIT-01 | 2 | `OneEuroFilter2D`: step response; jitter reduction on stationary noise; lag that falls as speed rises; no NaN at Δt = 0 or on timestamps out of order | Behaviour matches the filter definition (Casiez et al., 2012) within tolerance; invalid input handled |
| TP-UNIT-02 | 3 | Ridge calibration on **synthetic data** with a known linear or quadratic mapping plus noise; λ chosen by leave-one-target-out cross-validation; ill-conditioned or too-few-target inputs | Recovers the mapping within the stated tolerance; refuses to fit with fewer targets than coefficients |
| TP-UNIT-03 | 3 | I-DT fixation detection on synthetic fixation and saccade sequences with known labels | Fixation onsets and offsets within one sample of the ground truth |
| TP-UNIT-04 | 1 | **Dwell state machine invariants**, using generated random sample sequences (property-style) and fixed scenarios. Invariants: no `Select` without accumulated dwell ≥ T on one target; none while Paused or Suspended; none during cooldown; none from a blink; grace decays progress; re-arm needed for repeated selection; Resume needs the longer dwell | All invariants hold for at least 10,000 generated sequences and every fixed scenario |
| TP-UNIT-05 | 1 | `TargetResolver`: containment; magnetism radius; hysteresis margin; overlapping and disabled targets; quiet zones | Expected target, or none, for every case |
| TP-UNIT-06 | 4 | `GreekRules`: final sigma on space, punctuation and Done; no final form mid-word or for Σ; tonos and dialytika for every vowel (ά έ ή ί ό ύ ώ ϊ ϋ ΐ ΰ); backspace over a composed character; NFC output | Output equals the expected Unicode strings |
| TP-UNIT-07 | 4 | Keyboard layouts (EN 26 letters; EL 24 letters plus accented vowels) | Every character can be reached in at most 2 selections (Level B) |
| TP-UNIT-08 | 5 | `NavigationPolicy` and URL input: allowlist; blocked schemes with case, whitespace and encoding variants (`JaVaScRiPt:`, ` intent://`, `file:///`, `content://`, `data:`); https-first for typed addresses; fuzzing with generated strings | Only `https` (and nothing else in the MVP) is allowed; no crash under fuzzing |
| TP-UNIT-09 | 5 | Parser for link-extraction results: malformed JSON, oversized payloads, missing fields, hostile URLs, HTML or script in names | Invalid entries are dropped; names are shown as plain text; size limits are enforced |
| TP-UNIT-10 | 1 | Settings, calibration and bookmark serializers: round trip; schema migration; corrupted input | Round trip is lossless; migrations are correct; corrupt input gives defaults |
| TP-UNIT-11 | 3 | Validation metrics: accuracy (cm, degrees), RMS sample-to-sample precision, data loss, recommended pitch (feasibility report §2.3 heuristic) | Equal to hand-computed fixtures |
| TP-UNIT-12 | 6 | `ScanningController` timing and order; pursuit matcher (correlation threshold, false-positive rate on stationary gaze) | Matches the specification; no selection on stationary or random input in the fixtures |
| TP-INST-01 | 1 | Navigation on API 28 and API 36: on-screen Back and the system back gesture (predictive back) | Correct destination; no crash; state restored after rotation |
| TP-INST-02 | 1 | Semantics: every interactive element has a label; every screen can be operated by touch and by TalkBack | No unlabeled controls; all actions reachable |
| TP-INST-03 | 1 | Settings persist across process death | Values restored |
| TP-INST-04 | 2 | Camera permission: grant, deny, permanently deny, revoke while running | Correct explanation screens; no crash; tracking stops when revoked |
| TP-INST-05 | 2 | Camera lifecycle: the camera unbinds when the app is backgrounded; no analysis while not visible | Analyzer call count stays at 0 while in the background |
| TP-INST-06 | 5 | WebView configuration: assert every hardening value in ARCHITECTURE §11 on the created instance | All values as specified |
| TP-INST-07 | 1 (DataStore); 5 (WebView data) | Delete all data | DataStore files reset; cookies, cache and web storage empty; onboarding shown |
| TP-REPLAY-01 | 3 | Landmark traces → engine → cursor and selection events | Output matches the stored expected events. Traces contain **landmarks only**, come from consenting team members, and are stored in the repository as test fixtures. |

### 3.1 Phase 1 implementation and results

**Where the results come from.** The GitHub Actions workflow (ADR-017) runs every check below on each push. Unless a row says otherwise, the results are from CI run 48230691601 (commit `bba4c28`, 9 December 2026), in which every check passed. The earlier runs, their failures and the fixes are listed in PROJECT_PLAN §8.1.

| ID | Implementation | Result |
|---|---|---|
| TP-UNIT-04 | `:core:engine` `DwellStateMachineTest` (14 tests), `InteractionEngineTest` (8), and `DwellInvariantTest`. The invariant test generates 10,000 random sample sequences (on target, off target, blink, lost tracking, jittered sampling and rare long gaps), with a fixed seed so that failures can be reproduced. An independent oracle checks every selection the machine makes against five invariants: (1) only on a sample on that target, never on a blink, off target or without tracking; (2) only after at least the required on-target dwell since the last reset; (3) never within the cooldown; (4) no repeated selection of a target without a look-away; (5) after lost tracking, only after stable tracking plus a full dwell. It also asserts that more than 10,000 selections occurred, so it cannot pass vacuously. Pause and resume are covered by the fixed scenarios in `InteractionEngineTest`. | Pass (31 engine tests in total) |
| TP-UNIT-05 | `:core:engine` `TargetResolverTest` (8 tests): containment, magnetism radius, hysteresis margin, overlapping and disabled targets. Quiet zones arrive with the keyboard (Phase 4). | Pass |
| TP-UNIT-10 (settings part) | `:core:data` `SettingsCodecTest` (9) and `DataStoreSettingsRepositoryTest` (6): round trip; defaults from `{}`; unknown keys ignored; values clamped; malformed input rejected without file content in the message; a corrupted file replaced by defaults with the reset flag; delete all data. Calibration and bookmark serializers arrive in Phases 3 and 5. | Pass (15 tests) |
| Other JVM tests | `:core:model` `BoundsTest` (6) and `SettingsTest` (5); `:core:ui` `GazeTargetRegistryTest` (4) and `GazeInteractionControllerTest` (8); `:feature:settings` `DwellTimeFormatTest` (2: English "1.0", Greek "1,0") | Pass |
| **All JVM tests** | `./gradlew testDebugUnitTest :core:model:test :core:engine:test` | **71 tests, 0 failures, 0 errors, 0 skipped** |
| TP-INST-01 | `:app` `AppNavigationTest` (v2 Compose test rule): onboarding to home; the on-screen Back target and the system Back (`Espresso.pressBack()`) on Settings, Privacy and About; the back stack after `ActivityScenario.recreate()` (a configuration change). Run on Gradle-managed Pixel 2 emulators: API 28 (x86) and API 36 (x86_64), Google APIs images. Each check waits for the expected node, because settings reach the screen only after a DataStore write on another thread (Compose testing guide, "Wait for conditions"). It then scrolls the node into view, because a screen keeps its scroll position. A failing check prints the semantics tree of every window. The predictive-back gesture and its animation are not driven by the test: `pressBack()` sends the Back event that the gesture ends in. | **Pass** on API 28 and API 36 (`onboardingLeadsToHomeAndBothBackRoutesWork`, `backStackSurvivesActivityRecreation`). A physical back swipe on a device has not been tried (R15) |
| TP-INST-02 | `AppNavigationTest.everyActionableElementHasALabel`: every node with a click action has text or a content description, on every screen, including the parts scrolled out of view. Operation by TalkBack is a manual check (TP-A11Y-01). | **Partial.** Labels: pass on API 28 and API 36. TalkBack operation: not run |
| TP-INST-03 | Covered at file level by `DataStoreSettingsRepositoryTest` (values survive closing and reopening the store) and in the app by `AppNavigationTest` (values written through the UI are read back from the repository). A real process-death test (`adb shell am kill` while the app is in the background) is a **manual check that has not been run**. | Partial |
| TP-INST-07 (DataStore part) | `AppNavigationTest.settingsAreStoredAndDeleteAllDataRestartsOnboarding` and `DataStoreSettingsRepositoryTest`. Each change made in Settings is checked twice: first that the repository stored it, then that the open screen shows it. Delete all data restores the defaults and returns to onboarding. | **Pass** on API 28 and API 36. This test found the stale-settings bug fixed in `bba4c28` (PROJECT_PLAN §8.1) |
| Reset notice on device | `AppNavigationTest.resetNoticeAppearsAndCanBeDismissed`: when the repository reports that a damaged settings file was replaced with defaults, Home shows the notice as a heading. OK stores the acknowledgement and removes the notice (ARCHITECTURE §14). The replacement of a damaged file is covered by `DataStoreSettingsRepositoryTest`. | **Pass** on API 28 and API 36 |
| `:core:ui` on device | `GazeTargetOnDeviceTest` (5 tests, synthetic samples written by the test): registered bounds match the semantics bounds within 1 px; a 1,400 ms dwell clicks exactly once; 900 ms does not click and shows progress 0.9; face loss never clicks; a removed button is unregistered. These samples exist only inside the test. The app has no gaze source in Phase 1. | **Pass**: 5 of 5 on API 28 and on API 36 |
| **All instrumented tests** | `./gradlew api28DebugAndroidTest` and `./gradlew api36DebugAndroidTest`, each with `--continue` | **20 tests, 0 failures, 0 errors, 0 skipped**: 5 in `:app` and 5 in `:core:ui` on each device (`BUILD SUCCESSFUL in 5m 52s` on API 28, `in 5m 8s` on API 36) |
| TP-PRIV-01 | `scripts/audit_manifest.py` on the merged debug manifest, with `config/manifest-audit.json` | **Pass**, after two library entries were reviewed and justified (see the criterion in §7) |
| TP-PRIV-02 | `scripts/audit_dependencies.py` on the resolved debug and release runtime classpaths, against `config/dependency-denylist.txt` (analytics, crash reporting, advertising, remote configuration) | Pass: 115 modules from 34 groups, none denied |
| TP-PRIV-05 (Phase 1 subset) | `scripts/audit_sources.py`: no logging, printing, network, WebView, JavaScript-bridge or image-encoding calls in production Kotlin code | Pass (35 files) |
| Lint | `lintDebug`, with `abortOnError`. Since `47bb3a7` lint also analyses the two pure-Kotlin modules, `:core:model` and `:core:engine` (`com.android.lint` plugin). | 0 errors. 7 warnings, all about versions: `OldTargetApi` (targetSdk 36 by decision, ADR-004) and newer versions of Gradle, the Kotlin plugins and kotlinx-serialization (ARCHITECTURE §17) |
| TP-A11Y-01, TP-A11Y-02 | Manual: Accessibility Scanner, TalkBack, Switch Access, Voice Access and 200 % font scale on a device | **Not run.** They need a device and a person. The contrast ratios are computed in ARCHITECTURE §12, but they do not replace the scan. |

---

## 4. Accuracy and performance

### 4.1 Metric definitions

Following Holmqvist et al. (2012):

- **Accuracy:** the Euclidean distance between the estimate and the target centre. It is averaged over the stable part of each validation fixation and reported per target, as median and mean.
  - In centimetres, using the display's physical pixel density.
  - In degrees, as atan(error / viewing distance), using the estimated distance.
- **Precision (RMS-S2S):** √(mean of squared distances between successive samples) during a fixation, in cm and degrees.
- **Data loss:** the proportion of samples with no valid estimate (face lost, eyes closed, low confidence).
- **Processing latency:** from analyzer entry to `GazeSample` emission (ARCHITECTURE §7).
- **Text entry:**
  - WPM = ((|T| − 1) / S) × 60 / 5;
  - KSPC (MacKenzie, 2002);
  - MSD error rate and uncorrected error rate (Soukoreff and MacKenzie, 2003).
- **Workload and usability:** NASA-TLX; SUS. The SUS design target is ≥ 70; it is our target, not a literature claim.

### 4.2 Accuracy protocol (Phase 3 pilot and later)

| ID | Test | Conditions | Records |
|---|---|---|---|
| TP-ACC-01 | Calibration (9 points) and validation (12 separate points) | Phone on a mount at 30–40 cm, portrait, good indoor light, no glasses | Accuracy per target and per region; overall median and mean |
| TP-ACC-02 | Precision and data loss during 3-second fixations | As TP-ACC-01 | RMS-S2S; data loss |
| TP-ACC-03 | Conditions | Lighting (bright, dim, backlit; measured with a lux meter where available); glasses on or off; portrait or landscape; mounted or hand-held | The TP-ACC-01 and TP-ACC-02 metrics for each condition |
| **TP-ACC-04** | **Head roll and distance limits** | Distance 25, 35 and 45 cm; head roll 0°, about ±5° and about ±10° (the model card states an 8° limit); small yaw | How accuracy and data loss degrade; whether the positioning check warns correctly |
| TP-ACC-05 | Stability over time | 10 minutes of use after calibration; then a quick 5-point recalibration | Accuracy at 0, 5 and 10 minutes; recovery after recalibration |
| TP-ACC-06 | Fairness (stratified analysis) | Optional, consented self-description, e.g. wearing glasses and age band. Skin tone only with explicit consent, using a published scale chosen by the study lead. | Metrics reported by group; no individual published |

**Gate G3** uses TP-ACC-01 to TP-ACC-03 and TP-UX-01 (PROJECT_PLAN §4).

### 4.3 Performance

| ID | Phase | Test | Pass criterion |
|---|---|---|---|
| TP-PERF-01 | 2 | fps, processing latency (median and p95) and landmark presence rate on every matrix device, over 5 minutes in lab conditions | Reference mid-range device: **≥ 20 fps median; ≤ 70 ms median; ≤ 120 ms p95; landmarks in ≥ 95 % of frames** (Gate G2). Other devices: recorded. |
| TP-PERF-02 | Optional | End-to-end latency, from a light change to the cursor response | Needs a high-speed camera. **Out of scope unless that equipment is available**; documented as not run otherwise. |
| TP-PERF-03 | 2 | 30-minute soak with tracking active | No crash; memory stable (no upward trend); thermal-status timeline and battery drop recorded |
| TP-PERF-04 | 8 | Startup time and frame timing (Macrobenchmark) | Recorded; regressions over 10 % investigated |
| TP-PERF-05 | 2 | GPU and CPU delegate comparison | The faster stable delegate is the default; fallback verified |

---

## 5. Usability and accessibility

| ID | Phase | Task | Measures |
|---|---|---|---|
| TP-UX-01 | 3 | **Grid selection with the cursor visible:** 3 × 6 grid (phone), 2 × 4 grid (for G3 fallback a) and the adaptive grid; 30 prompted targets each. **Then a 2-minute reading passage** with the dwell targets visible but not prompted, to measure Midas-touch false activations. | Correct selections (%), time per selection, false activations per minute while reading. G3 requires ≥ 90 % correct on 3 × 6. These closed-loop results are compared with the open-loop TP-ACC-01 errors to test the sizing rule and the cursor-steering hypothesis (feasibility report §2.3). |
| TP-UX-02 | 4 | **Text entry:** fixed phrase sets in English and Greek, prepared and frozen before the study. Practice block, then measured blocks. | WPM, KSPC, MSD error rate, uncorrected error rate, NASA-TLX, SUS. G4: ≥ 3 WPM with ≤ 5 % uncorrected errors. |
| TP-UX-03 | 5 | **Ten browsing tasks without touch:** (1) open a site by typing its address; (2) follow a named link; (3) scroll to find a fact; (4) go back; (5) open a new tab; (6) switch tabs; (7) add a bookmark; (8) open a bookmark; (9) type into a site's search field; (10) use the links list to open a link | Task completion (G5: ≥ 8 of 10), time, errors, assistance needed |
| TP-UX-04 | 3–6 | 20-minute session comfort | Breaks taken, self-reported eye strain and fatigue, recalibrations needed |
| TP-A11Y-01 | 1, 8 | Accessibility Scanner on every screen; contrast; TalkBack labels; font scale 200 % | No unresolved critical findings |
| TP-A11Y-02 | 1, 8 | Every screen fully operable with **Switch Access** and **Voice Access**, including the first-run route (feasibility report §5.2) | All flows completed |

---

## 6. Security tests (Phase 5 unless stated)

Gate G5 requires zero failures in TP-SEC-01 to TP-SEC-09.

| ID | Test | Method | Pass criterion |
|---|---|---|---|
| TP-SEC-01 | Certificate errors are never bypassed | Local HTTPS test server with an expired certificate, a self-signed certificate and a hostname mismatch (the test-server library is chosen in Phase 5) | Load cancelled; error page; no `proceed()` call anywhere in the code (code search) |
| TP-SEC-02 | Blocked schemes | Pages linking, redirecting and using `window.open` to `intent:`, `file:`, `content:`, `javascript:`, `data:`, `mailto:`, `tel:` | Navigation blocked; no external app launched |
| TP-SEC-03 | No JavaScript bridge | Code search for `addJavascriptInterface`; page script checks for injected objects | None present |
| TP-SEC-04 | File and content access | Attempt to load `file:///android_asset/…`, app files and `content://` URIs | All blocked |
| TP-SEC-05 | Mixed content | HTTPS page with HTTP sub-resources | Sub-resources blocked |
| TP-SEC-06 | Web permission requests | Pages requesting the camera, microphone and geolocation | Denied; no system prompt; no permission granted to the app |
| TP-SEC-07 | Safe Browsing | Google's Safe Browsing test pages (**the exact test URLs are to verify**) | Interstitial or back-to-safety; the page is not shown |
| TP-SEC-08 | Renderer crash or kill | Trigger renderer termination in a debug build (**method to verify**) | The tab recovers; the app does not crash |
| TP-SEC-09 | Pop-ups, downloads, file chooser, cleartext | Pages with `target=_blank`, a download link, `<input type=file>` and an `http://` link | No new window; no download; chooser refused; cleartext blocked with an explanation |

---

## 7. Privacy acceptance criteria

These turn the privacy constraints of the brief into tests. A failure blocks the current gate.

| ID | Phase | Constraint (from the brief) | Test | Pass criterion |
|---|---|---|---|---|
| TP-PRIV-01 | Every phase | "Store only necessary settings"; minimal permissions | Merged-manifest audit: permissions, exported components, `allowBackup`, data-extraction rules, `debuggable` | Requested permissions are exactly:<br>• P1: no runtime, network or special permissions;<br>• P2+: `CAMERA`;<br>• P5+: `CAMERA` and `INTERNET`.<br>Any signature-level permission added by a library is listed and justified; Phase 1 has one, from AndroidX Core. Only the launcher activity is exported without a permission. A component that a library exports must require a permission that third-party apps cannot hold, and must be listed with its justification; Phase 1 has one, ProfileInstaller's receiver, which requires `android.permission.DUMP`. Backup is off. |
| TP-PRIV-02 | Every phase | No analytics; no unexpected data flows | **Dependency audit**: the resolved runtime classpath is checked against a deny-list of analytics, crash-reporting, advertising and remote-configuration groups | No match |
| TP-PRIV-03 | 2+ | "Do not save raw eye images" | **Storage audit** after a scripted 10-minute session: scan the app's data directories for image signatures (JPEG, PNG, WebP, raw buffers of frame size) | **Zero** image files or frame-sized blobs |
| TP-PRIV-04 | 5 | "Do not upload camera footage"; no hidden traffic | **Network audit** on an emulator with packet capture: (a) a session with no browsing; (b) a scripted browsing session | (a) No connections from the app, apart from any WebView services the platform starts, which are listed and explained. (b) Only the visited hosts and WebView or Safe Browsing services. |
| TP-PRIV-05 | Every phase | Frames never leave `:core:tracking`; no content logging | **Code-search rules** in CI. In `:core:tracking`: no `Bitmap.compress`, file streams or network APIs. No `Log.*` calls outside the logging facade. No `addJavascriptInterface`. | No violations |
| TP-PRIV-06 | 4+ | "Do not collect typed text"; "Do not record user activity" | **Canary test:** type a unique canary string, then search logcat, app storage (apart from a bookmark explicitly saved with it) and the caches | The canary is found nowhere |
| TP-PRIV-07 | 5 (before bookmarks are stored) | "Store only necessary settings"; no unexpected copies of user data | **Transfer check** on an Android 16 QPR2 or later device: device-to-device transfer and, where the device offers it, transfer to iOS. EyeAccess declares no `<cross-platform-transfer>` section, and the Auto Backup guide does not say what happens then (ARCHITECTURE §13.2). | No EyeAccess data arrives on the target device. If any does, add a rule or a `BackupAgent` that refuses the transfer, then repeat the check. |

---

## 8. Studies with participants

### 8.1 Pilot studies (Phases 3–5)

**Participants:** at least 10 adults, recruited for diversity: glasses, age bands, varied skin tones and eye shapes as far as recruitment allows. All give informed consent.

**Data handling:**

- **No images, video or audio recorded.**
- Metrics are stored with pseudonymous IDs.
- Landmark traces are collected only from consenting team members, for the replay tests.

**Labelling:** results are reported as **non-representative** of intended users (Istance et al., 2012).

### 8.2 Studies with intended users (Phase 6)

**Before any session:**

- **Ethics approval** from an appropriate committee.
- **Clinical partners** involved in planning and present during sessions: occupational therapists, speech and language therapists, or the participant's clinicians.
- **Accessible consent**, using the participant's own communication method, with a caregiver present where appropriate. Withdrawal is possible at any time, with no consequence.

**During the session:**

- The participant's **existing communication aid (AAC) stays available.** EyeAccess is never the only channel.
- **Fatigue monitoring and stop rules:**
  - planned breaks;
  - a session stops on any sign of distress, eye strain or fatigue, or at the participant's request;
  - the maximum session length is set with the clinicians.

**Measures:**

- the TP-ACC, TP-UX and TP-A11Y measures, adapted;
- SUS and NASA-TLX, if appropriate for the participant;
- qualitative feedback.

**Reporting:**

- Aggregated, with no identifying details.
- Safety incidents are reported to the ethics committee as it requires.

---

## 9. Device and environment matrix

| Class | Example profile | Purpose | Phase |
|---|---|---|---|
| Low-end | Android 9–10 (API 28–29), 3–4 GB RAM, arm64-v8a | Minimum profile; performance floor | 2, 8 |
| Mid-range (**reference device**) | Android 13–15, 6–8 GB RAM | Gate G2 reference; most testing | 2–8 |
| Flagship | Android 16 or 17 | Newest behaviour (target 36/37); performance ceiling | 2, 8 |
| Tablet | 10 inches or larger, Android 14+ | Larger layouts; distance effects | 3–8 |
| Foldable (optional) | Android 15+ | Large-screen orientation behaviour (API 36) | 8 |
| Emulators | Pixel 2 profile, Google APIs images: API 28 (x86) and API 36 (x86_64), Gradle-managed in CI; **16 KB page-size system image** (from Phase 2) | UI tests; 16 KB runtime test | 1, 2, 8 |
| Camera placement | At least two devices with different front-camera positions (centred punch-hole; corner) | Position-dependent error | 3 |

**Environments:**

- bright office;
- dim room;
- backlit window;
- mount on a desk;
- mount on a wheelchair or bed arm (Phase 6, with clinicians).

---

## 10. Release checklist (Phase 8, Gate G8)

| ID | Item |
|---|---|
| TP-REL-01 | targetSdk meets the current Google Play requirement; target-37 review done (ADR-004); Play pre-launch report reviewed |
| TP-REL-02 | **16 KB:** `zipalign -v -c -P 16 4 app.apk` passes; `check_elf_alignment.sh` reports ALIGNED for arm64-v8a and x86_64 libraries; the app runs on the 16 KB emulator image (Android Developers, 2026d) |
| TP-REL-03 | Release build (R8) smoke test on every matrix device |
| TP-REL-04 | Third-party notices: MediaPipe NOTICE; model card terms (not for life-critical decisions) |
| TP-REL-05 | Privacy review: TP-PRIV-01 to TP-PRIV-06 pass on the release build; privacy policy published; Data safety form consistent with it (primary policy text re-read) |
| TP-REL-06 | Accessibility: TP-A11Y-01 and TP-A11Y-02 pass on the release build |
| TP-REL-07 | Store listing and in-app text: **no medical or clinical claims**; the "not an emergency or sole communication channel" statement is present |
| TP-REL-08 | Owner decisions D2 and D7 resolved (PROJECT_PLAN §5) |
| TP-REL-09 | Release on a closed testing track only, until Gate G6 evidence supports wider release |

---

## 11. Traceability: requirement to test to gate

| Requirement | Tests | Gate |
|---|---|---|
| Real front-camera eye tracking (no fake demonstration) | TP-PERF-01, TP-ACC-01 to TP-ACC-05, TP-REPLAY-01 | G2, G3 |
| Dwell selection; blink never the default | TP-UNIT-04, TP-UNIT-05, TP-UX-01 | G1, G3 |
| Calibration with an honest accuracy report | TP-UNIT-02, TP-UNIT-11, TP-ACC-01 | G3 |
| English and Greek typing | TP-UNIT-06, TP-UNIT-07, TP-UX-02 | G4 |
| Browser: open, scroll, links, tabs, bookmarks | TP-UX-03, TP-INST-06 | G5 |
| WebView security; certificate validation never disabled | TP-SEC-01 to TP-SEC-09, TP-UNIT-08, TP-UNIT-09 | G5 |
| Local processing; no uploads; no images stored | TP-PRIV-03, TP-PRIV-04, TP-PRIV-05 | G2, G5 |
| No analytics; no typed-text collection; minimal storage | TP-PRIV-01, TP-PRIV-02, TP-PRIV-06 | G1–G5 |
| Scanning or switch alternative | TP-UNIT-12, TP-A11Y-02 | G6 |
| Not claimed ready before practical accessibility testing | §8.2 studies; TP-REL-07 | G6, G8 |
| 16 KB and target API | TP-REL-01, TP-REL-02 | G2, G8 |

---

## 12. Schedule by phase

| Phase | Tests added |
|---|---|
| 1 | TP-UNIT-04, -05, -10; TP-INST-01, -02, -03, -07 (DataStore part); TP-PRIV-01, -02, -05; TP-A11Y-01, -02 (shell screens). Status in §3.1: the automated tests pass; TP-INST-02 and -03 are partial, and TP-A11Y-01 and -02 are not run. |
| 2 | TP-UNIT-01; TP-INST-04, -05; TP-PERF-01, -03, -05; TP-PRIV-03; TP-REL-02 (alignment check on the debug and release APKs) |
| 3 | TP-UNIT-02, -03, -11; TP-REPLAY-01; TP-ACC-01 to -06; TP-UX-01, -04 |
| 4 | TP-UNIT-06, -07; TP-UX-02; TP-PRIV-06 |
| 5 | TP-UNIT-08, -09; TP-INST-06, -07 (WebView part); TP-SEC-01 to -09; TP-PRIV-04, -07; TP-UX-03 |
| 6 | TP-UNIT-12; studies in §8.2 |
| 7 | Spike-specific tests, defined at the start of Phase 7 |
| 8 | TP-PERF-04; TP-REL-01 to -09; full regression on the device matrix |

**References:** citations in this document (Casiez et al., 2012; Holmqvist et al., 2012; Istance et al., 2012; MacKenzie, 2002; Soukoreff and MacKenzie, 2003; Android Developers, 2026d) are listed in full in the [feasibility report](docs/FEASIBILITY_REPORT.md#references).
