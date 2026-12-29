# EyeAccess: Project Plan

**Status:** Phase 8 is done as far as it can be without a phone, a Google Play account and the owner's decisions (§8.9); CI run 52566583198 passes every check, and for the first time the release build itself is tested, on six emulators. **Gate G8 is not passed.** Gates G2 to G6 are **not assessed**, for want of device, pilot and study data, so **the MVP is built but not complete**, and no part of EyeAccess has been tried by a person with their eyes. Gate G7 is decided: neither system-wide option is in the release (§8.8). Phase 1 is complete; Gate G1 passed (§8.2).
**Date:** 8 December 2026; Phase 1, 2 and 3 updates 9 December 2026; Phase 4 update 10 December 2026; Phase 5 update 16 December 2026; Phase 6 update 20 December 2026; Phase 7 update 22 December 2026; Phase 8 update 29 December 2026
**Related:** [Feasibility report](docs/FEASIBILITY_REPORT.md) · [Architecture](ARCHITECTURE.md) · [Decisions](DECISIONS.md) · [Test plan](TEST_PLAN.md)
**Citations** (author, year) refer to the [feasibility report's reference list](docs/FEASIBILITY_REPORT.md#references).

> EyeAccess has **not** been tested with people with disabilities. It must not be described as ready for them, as a medical device, or as a communication or emergency channel, until the Phase 6 studies and the Phase 8 review are complete.

---

## 1. Goal

**Final goal (from the brief):** "a functional Android application that allows a person to control a browser and type using only their eyes, without needing to touch the smartphone."

**Interpretation for planning:**

- *Without touching* applies **once EyeAccess is set up**.
- Installation, the camera permission and mounting the device need a helper or the user's existing access method. This is the first-run paradox (feasibility report §5.2).

## 2. MVP definition (summary)

The full definition is in feasibility report §7.

| In the MVP (Phases 1–5) | Not in the MVP |
|---|---|
| Onboarding with caregiver guidance; positioning guide | Scanning mode, drift correction, pursuit panel, text-to-speech (Phase 6) |
| Front-camera landmarks, then per-user regression, then a filtered gaze cursor; tracking-quality indicator; auto-pause | System-wide control through an AccessibilityService or IME (Phase 7, experimental) |
| 9-point calibration with 12-point validation; accuracy report; 5-point quick recalibration; per-orientation profiles | CNN gaze estimator (research track) |
| Dwell selection: progress ring, adjustable dwell, cooldown, hysteresis, magnetism, pause/resume | Any cloud feature |
| Grouped two-step keyboard in English and Greek: accents, final sigma; prediction if the licences are cleared | Claims of suitability for disabled users |
| Hardened WebView browser: address entry, scrolling, back and forward, links list, zoom-to-select, up to 4 tabs, bookmarks | Downloads, file uploads, `mailto:`/`tel:`, cleartext `http` |
| Settings and privacy screen; delete all data; English/Greek UI that follows the device language | In-app UI language override (Phase 6 candidate) |

---

## 3. Roadmap

**Effort scale** (relative, not calendar time):

- **S**: days.
- **M**: one to two weeks of focused work.
- **L**: several weeks, or work that depends on participants.

No dates are given, because staffing and access to participants are unknown.

### Phase 0: Feasibility and architecture ✅

**Delivered:**

- `docs/FEASIBILITY_REPORT.md`
- `ARCHITECTURE.md`
- `DECISIONS.md` (ADR-001 to ADR-019)
- `PROJECT_PLAN.md`
- `TEST_PLAN.md`
- `README.md`

**Exit (met):**

- Every Phase 0 topic is covered.
- Sources are verified or labelled.
- The next instruction is defined (§9).

### Phase 1: Foundation (effort M) ✅ Gate G1 passed (§8.2)

**Delivered** (details in §8.2):

- a Gradle multi-module project under `eyeaccess/`: `:app`, `:core:model`, `:core:engine`, `:core:data`, `:core:ui` and `:feature:settings`;
- the pure dwell engine with 31 unit tests, including a 10,000-sequence invariant test;
- DataStore settings with schema version, corruption handling and delete-all;
- the design system and gaze-aware controls; the onboarding, home, settings, privacy and about screens, in English and Greek;
- the CI workflow, the privacy-audit scripts and the instrumented tests.

**Objective.** A compiling, tested, multi-module Android project with the app shell, design system, settings storage and the pure dwell engine. **No camera code.**

**Scope:**

1. **Gradle build** (ADR-005, ADR-014):
   - `settings.gradle.kts`, the root `build.gradle.kts` and `gradle.properties`;
   - `gradle/libs.versions.toml`;
   - the Gradle 9.6.0 wrapper;
   - an Android `.gitignore` inside `eyeaccess/`.
2. **Modules:** `:app`, `:core:model`, `:core:engine`, `:core:data`, `:core:ui` and `:feature:settings`.
3. **`:app`:**
   - a single `MainActivity` with `enableEdgeToEdge()`;
   - Compose theme;
   - Navigation 3 back stack (ADR-019), with predictive back and an on-screen Back target;
   - destinations: Onboarding (welcome, caregiver note, the "not a medical or emergency device" notice), Home, Settings, Privacy and About;
   - `AppContainer` for manual DI (ADR-013).
4. **`:core:model`:** `Settings`, `InputKind`, `TrackingState`, `GazeSample`, `ScreenPoint`, target and dwell types, and the repository ports.
5. **`:core:engine`:** the `DwellStateMachine`, `TargetResolver` (magnetism and hysteresis) and `PauseController`. All pure, with time injected, plus **unit tests** for the invariants in ARCHITECTURE §9.1.
6. **`:core:data`:** a DataStore `SettingsRepository` with a JSON serializer, a schema version, a corruption handler and delete-all.
7. **`:core:ui`:**
   - high-contrast theme and large type;
   - `DwellButton` and the progress ring;
   - `Modifier.gazeTarget`;
   - `InteractionHost`, which takes a `StateFlow<GazeSample?>`.

   Every control is also operable by touch and accessibility services. **No gaze source exists yet, and the UI says so** ("Eye tracking arrives in a later phase"). No simulated eye tracking is shown to users.
8. **`:feature:settings`:**
   - dwell time (400–3,000 ms), target scale, high contrast and reduced motion;
   - privacy explanation;
   - delete all data.
9. **Strings** in English and Greek. The UI follows the device language.
10. **Manifest:**
    - no runtime, network or special permissions in Phase 1 (any signature-level permission added by a library is listed and justified; TP-PRIV-01);
    - `allowBackup="false"`;
    - data-extraction rules (verify the device-transfer exclusion);
    - only the launcher activity exported.
11. **Tests:**
    - JVM unit tests for the engine and the serializers;
    - Compose UI tests for Home and Settings: semantics labels, navigation, back;
    - a dependency audit (TP-PRIV-02) as a unit test or Gradle check.
12. **CI** (only if the owner approves; ADR-017): a GitHub Actions workflow running `assembleDebug`, `testDebugUnitTest` and `lintDebug` for `eyeaccess/**`. *Done under option A, by assumption (D1).*

**Exit: Gate G1** (§4).

### Phase 2: Camera and eye detection (effort L) ⏳ Built; Gate G2 needs device results (§8.1)

**Delivered** (details in §8.1):

- `:core:tracking`: the front camera through CameraX 1.7.0 and MediaPipe Face Landmarker 1.3.0, on the GPU with a CPU fallback (since Phase 8 on the CPU; ADR-006), with thermal frame pacing and frame statistics. The face model is downloaded at build time and checked against a pinned SHA-256. MediaPipe's usage logging is replaced by its own no-op logger (ADR-020);
- `OneEuroFilter2D`, `TrackingQualityMonitor`, frame pacing and the `PositioningAssessor` in `:core:engine`, with 40 new unit tests;
- the Camera setup screen in `:feature:calibration`: the permission flow with the helper card, camera errors, positioning advice and a tester panel, in English and Greek. The preview is shown on screen only;
- CI additions: an R8 release build, the 16 KB check of both APKs (TP-REL-02), a 16 KB page-size emulator, and the camera rules in the privacy audits (TP-PRIV-01, TP-PRIV-05);
- device procedures D-1 to D-7, with a results template ([docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md)).

**Not yet done:** the benchmark on three devices and the 30-minute soak test. No device has been supplied (D6).

**Objective.** Real front-camera face and iris landmarks on the device, measured for performance, without gaze mapping yet.

**Scope:**

- `:core:tracking`: CameraX `ImageAnalysis` → MediaPipe Face Landmarker → `FaceObservation` (ADR-006).
- The `CAMERA` runtime permission flow, with caregiver guidance.
- Camera-in-use and denial handling.
- **Positioning screen:** live preview on screen only, face box and quality indicators (distance, roll, light). Nothing is saved.
- **Diagnostic overlay** (developer setting): landmarks, fps, latency, data loss. Shown on screen only.
- `OneEuroFilter2D`, `TrackingQualityMonitor`, GPU→CPU delegate fallback, thermal adaptation.
- Resolve the "to verify" items for Phase 2 in ARCHITECTURE §18: landmark indices, rotation, `close()`, blendshape names, model asset, ABIs.
- **Benchmark** on at least 3 devices from the TEST_PLAN matrix. A **30-minute soak test** on each.
- **16 KB alignment check** of the APK.

**Exit: Gate G2.**

### Phase 3: Calibration and cursor (effort L) ⏳ Built; Gate G3 needs pilot data (§8.4)

**Objective.** A calibrated gaze cursor that drives dwell selection, with honestly measured accuracy.

**Scope:**

- `FeatureExtractor`, `RegressionGazeEstimator` (ridge regression, λ and model order chosen by cross-validation) and `FixationDetector` (I-DT).
- `:feature:calibration`: positioning check, 9-point calibration, 12-point validation, accuracy report, 5-point quick recalibration.
- Per-orientation profiles stored as parameters only.
- `AdaptiveGrid`.
- A live gaze cursor driving `InteractionHost`.
- **Gaze-operable scrolling of app screens** (a Phase 1 finding; ARCHITECTURE §12):
  - every screen taller than the display gets scroll targets or paging;
  - the Back target stays reachable without scrolling back to the top;
  - choose between a fixed header and the current in-content Back, and check both in portrait and landscape at every target scale.
- **Pilot study:** n ≥ 10 adult participants, informed consent, labelled **non-representative** (Istance et al., 2012).
  - Protocol: TEST_PLAN TP-ACC-01 to TP-ACC-05 and TP-UX-01.
  - No images are recorded. Landmark-only replay traces are recorded from consenting team members only.

**Exit: Gate G3, binding go/no-go.**

### Phase 4: Keyboard (effort M) ⏳ Built; Gate G4 needs the typing pilot (§8.5)

**Objective.** Gaze typing in English and Greek.

**Scope:**

- **First, the licence review** of the lexicon candidates (ADR-016).
- `:feature:keyboard`:
  - layouts at Level A and Level B;
  - `TextBuffer`;
  - `GreekRules`: tonos and dialytika dead keys, final sigma;
  - `Predictor`;
  - password masking with `FLAG_SECURE`.
- The `TextEntryRequester` port, wired in `:app`.
- A Settings switch that turns eye control and its background camera off while keeping the calibration (added from the Phase 3 limitations; ADR-022).
- **Typing pilot:** TP-UX-02 (WPM, KSPC, MSD error rate); procedure in `docs/PILOT_PROTOCOL.md` §6.

**Exit: Gate G4.**

### Phase 5: Browser (effort L) ⏳ Built; Gate G5 needs the browsing pilot and the network audit (§8.6)

**Objective.** Gaze-controlled web browsing with a hardened WebView.

**Scope:**

- **First, a spike (risk R7)** comparing script `click()`/`focus()` with synthetic touch, and testing text insertion into page fields, Greek included.
- `:feature:browser`:
  - `WebViewFactory` hardening (ARCHITECTURE §11) and `NavigationPolicy`;
  - tabs (up to 4) and bookmarks;
  - links list and zoom-to-select;
  - scroll zones and page up/down;
  - renderer-crash recovery;
  - "Clear browsing data".
- Add the `INTERNET` permission.
- Security tests TP-SEC-01 to TP-SEC-09; privacy network audit TP-PRIV-04.
- **Browsing pilot:** TP-UX-03, 10 scripted tasks.

**Exit: Gate G5. The MVP is complete when G1–G5 have passed.**

### Phase 6: Accessibility improvements (effort L) ⏳ Built; Gate G6 needs the intended-user study (§8.7)

**Objective.** Robustness and alternatives for real users, and the first studies with intended users.

**Scope:**

- **Head-pointer mode**, labelled head control.
- **Camera-based scanning mode.**
- **Drift correction.**
- **Pursuit Yes/No/Help/Recalibrate panel** (experimental).
- **Optional facial-gesture switch** (experimental, off by default).
- **Text-to-speech** (optional).
- **In-app UI language override** (candidate).
- **Rest reminders.**
- **Studies with target users**, under **ethics approval**, with occupational therapists or clinicians. They use accessible consent, keep existing AAC available, and have fatigue monitoring and stop rules (TEST_PLAN §8).

**Exit: Gate G6.**

### Phase 7: Optional system-wide control (effort M; experimental) ✅ Gate G7 decided (§8.8)

**Objective.** Decide on evidence whether EyeAccess should control other apps.

**Scope:**

- **Read the primary Play policy text:**
  - the AccessibilityService policy;
  - the `isAccessibilityTool` declaration;
  - the Data safety section.
- **Spike A:** an AccessibilityService pointer. Includes camera access while no EyeAccess activity is visible, on API 36 and 37.
- **Spike B:** an IME.

**Exit: Gate G7.**

### Phase 8: Testing and release (effort M) ⏳ Prepared; Gate G8 needs phones, an account and the owner (§8.9)

**Objective.** A release candidate in closed testing.

**Scope:**

- Full device matrix.
- Accessibility Scanner and TalkBack review.
- Privacy review, Data safety form and Health apps declaration (ADR-044 h).
- Play pre-launch report.
- 16 KB check.
- Target-37 review (ADR-004).
- Baseline profile.
- Store listing **without medical claims**, with the policy's health-app disclaimer unless the app is declared as a medical device (D7).
- Third-party notices.
- Owner decisions resolved: licence and application ID (ADR-018).
- Google Play developer account (D8). Every app on Google Play must now have its package name registered to a verified developer, so the final application ID is needed before the first upload (Google Play Console Help, n.d.n).
- Closed testing track. A personal developer account created after 13 November 2023 must run a closed test with at least 12 testers, opted in for 14 days in a row, before it can publish to everyone (Google Play Console Help, n.d.m).

**Exit: Gate G8.**

---

## 4. Gates (go/no-go criteria)

The gates are **binding**. A failed gate triggers the stated response. It is never quietly relaxed. Measurement methods are in [TEST_PLAN.md](TEST_PLAN.md).

**G1: Foundation**

- `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds in CI or a local build, **with the log attached**. In CI the command also runs `:core:model:test` and `:core:engine:test`, because `testDebugUnitTest` does not cover the JVM modules, and it passes `--continue`.
- The app launches on API 28 and API 36 emulators.
- Navigation and both back routes (gesture and on-screen) work.
- Engine invariant tests pass (TP-UNIT-04).
- The merged manifest requests no runtime, network or special permissions (TP-PRIV-01).
- **If failed:** fix before Phase 2; the toolchain fallback is ADR-005.

**G2: Camera and landmarks**

- In lab conditions (TP-PERF-01):
  - landmarks are present in **≥ 95 % of frames**;
  - **≥ 20 fps** median on the reference mid-range device;
  - processing latency **≤ 70 ms median and ≤ 120 ms p95**.
- **30-minute soak test:** no crash, and the thermal outcome is recorded (TP-PERF-03).
- **16 KB check** passes (TP-REL-02).
- **Zero image files** written (TP-PRIV-03).
- **If failed:**
  - lower the analysis resolution;
  - use the CPU or GPU delegate as appropriate;
  - raise the device minimum;
  - for 16 KB: upgrade MediaPipe or block release (R5).

**G3: Accuracy (binding go/no-go for gaze pointing)**

- Mounted phone, 30–40 cm, good light, n ≥ 10 pilot participants.
- For **≥ 70 % of participants**, both of these hold:
  - **(i) Functional:** **≥ 90 % correct selections** on a 3 × 6 grid, with the cursor visible (TP-UX-01).
  - **(ii) Accuracy:** median open-loop validation error **≤ 1.5 cm** and RMS precision **≤ 0.5 cm** (TP-ACC-01 to TP-ACC-03).
- Criterion (ii) is looser than the conservative sizing rule in feasibility report §2.3. The Phase 3 data validates or replaces that rule.
- **If failed:**
  - **(a)** If ≥ 70 % of participants reach ≥ 90 % correct selections on a **2 × 4** phone grid (by the sizing rule this needs median error + 2 × RMS precision ≲ 1.7 cm): continue with coarser layouts (2 × 4 on phones, larger grids on tablets), recommend tablets, and make two-step selection mandatory.
  - **(b)** Otherwise: make **head pointing and scanning** the primary modes, keep gaze pointing **experimental**, and start the CNN research track (ADR-003) **before** investing in Phases 4–5.

  The decision and the data are recorded in DECISIONS.md.

**G4: Text entry**

- **≥ 3 WPM** with **≤ 5 % uncorrected errors** after practice, in the pilot (TP-UX-02).
- All `GreekRules` unit tests pass.
- The licence review is complete.
- **If failed:** larger groups, stronger prediction or Dasher-style entry evaluated in Phase 6.

**G5: Browsing (MVP complete)**

- **≥ 8 of 10** scripted tasks completed without touch (TP-UX-03).
- **Zero** failures in TP-SEC-01 to TP-SEC-09.
- Privacy audits TP-PRIV-01 to TP-PRIV-06 pass.
- **If failed:** fix, or remove the failing capability from the MVP.

**G6: Intended users**

- A study with intended users completed under ethics approval.
- **SUS reported**, with a design target of ≥ 70.
- No safety incident.
- Users who fail G3-level accuracy can complete core tasks through scanning or head pointing.
- **If failed:** iterate in Phase 6. **No release.**

**G7: System-wide control**

- A written go or no-go for each option, citing primary policy text and spike results.

**G8: Release**

- The TEST_PLAN §10 release checklist is complete.
- The owner signs off.
- The store listing makes no medical claims.

---

## 5. Owner decisions and external dependencies

| # | Needed for | Decision or resource | Status |
|---|---|---|---|
| D1 | Phase 1 | **Build verification route:** approve a GitHub Actions workflow on this repository, or build locally in Android Studio, or allowlist `dl.google.com` for the session environment (ADR-017) | **Assumed: option A** (the Phase 1 reply was "Continue"). The owner can revoke it by disabling the workflow. |
| D2 | Before the first upload | Code licence (Apache-2.0 proposed), application ID and name (ADR-018). The ID is fixed for ever by the first upload, and every website sees it (ADR-051) | **ID decided** (29 December 2026): `io.github.xman70.browser`. **Name chosen:** LookPilot, not yet checked against Google Play and trademark registers. The licence is open |
| D3 | Before public release (Phase 8) | Legal review of the Greek and English lexicon licences (ADR-016) | **Engineering review done in Phase 4** ([docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md)); the legal confirmation is open. |
| D4 | Phase 3 | Pilot participants (n ≥ 10) and a consent procedure | Open |
| D5 | Before the Phase 6 study | **Ethics approval and clinical partners** (occupational therapists or speech and language therapists) for studies with intended users | **Open.** The study protocol is ready for the ethics application ([docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md), draft 0.4); its sponsor, chief investigator, clinical partners, committee and data protection officer are to be named. |
| D6 | Phase 2 onwards | Test devices: low-end Android 9–10, mid-range Android 13–15, Android 16/17 flagship, a 10-inch or larger tablet, and a stable mount. **Gate G2 cannot be assessed without at least one physical device.** | **Open.** Phase 2 was built without devices (the Phase 2 reply was "Continue"). Its device criteria wait for the procedures in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) (§8.1). |
| D7 | Before the Phase 6 study (regulatory status of the study); Phase 8 (the release) | Medical-device regulatory advice for the intended markets (feasibility report §5.4) | **Open.** Moved forward in Phase 6: a written opinion on whether the study is a clinical investigation under the MDR or national law is a precondition of the first session (STUDY_PROTOCOL §1, item 3). |
| D8 | Phase 8 | **Google Play developer account** with a verified identity: personal or organisation; the developer's name and a contact address, both shown publicly; who keeps the signing key; the closed test's testers; where the privacy policy is published. Step by step: [docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md). The pilots and device checks do not need it: an app installed with `adb` needs no registration (Android Developers, 2026al) | Open (added in Phase 7) |

---

## 6. Risk register

**Likelihood and impact scales:**

- Likelihood: Low, Medium or High.
- Impact: Medium, High or Critical.

**Owners are roles:**

- TL: technical lead.
- HCI: HCI or research lead.
- PO: product owner (the repository owner).
- LEG: legal adviser.
- CLIN: clinical partner.

| ID | Risk | Likelihood | Impact | Owner | Early-warning trigger | Response | Status |
|---|---|---|---|---|---|---|---|
| R1 | Real-world gaze accuracy is too low for usable targets | Medium–High | Critical | HCI | G3 metrics; jitter in the Phase 2 diagnostics | Adaptive layouts; two-step selection; head-pointer and scanning modes; G3 fallback (a)/(b); CNN research track | Open |
| R2 | Users cannot keep a suitable position (no mount; lying down) | High | High | HCI | Data loss > 10 % in pilots | Mount guidance and positioning UI; recommend tablets and mounts; test postures | Open |
| R3 | Able-bodied pilot results do not transfer to intended users | High | High | CLIN | First Phase 6 sessions | Early clinician involvement; ethics-approved studies; report pilots as non-representative | Open |
| R4 | First-run setup cannot be done by gaze | Certain | Medium | PO | n/a | Caregiver flow; full TalkBack, Switch Access and Voice Access operability; documentation | Accepted (mitigated) |
| R5 | MediaPipe native libraries not 16 KB aligned, or a breaking API change | Low–Medium | High | TL | G2 alignment check | Upgrade; raise an upstream issue; release blocked until fixed | **Mitigated for MediaPipe 1.3.0** (Phase 2): every native library in the debug and release APKs is 16 KB-aligned, and CI checks this on every push (TP-REL-02). **Phase 7:** every test of `:app` and `:feature:browser` passed on the 16 KB emulator (run 51128375353). **Phase 8:** the release build runs there too (TEST_PLAN §3.8). Stays open for future upgrades and for a 16 KB device. |
| R6 | Battery drain and thermal throttling | Medium | Medium | TL | G2 soak test | Adaptive frame rate; idle pause; lower resolution | Open. The thermal frame-rate limit is built (Phase 2); the soak test waits for a device (D6). |
| R7 | Synthetic input into WebView is unreliable (focus, text insertion, Greek characters) | Medium | High | TL | Phase 5 spike | Script-based insertion; links-list fallback; narrower scope | **Reduced in Phase 8:** a tap by the app no longer brings up windows of the phone (ADR-054), and a test browses with the pointer alone on every emulator (TP-INST-09). Open until TP-UX-03 |
| R8 | Greek prediction resources not licence-compatible | Medium | Medium | LEG | Licence review | Build our own frequency list; ship without prediction | **Reduced in Phase 4:** the engineering review cleared the FrequencyWords lists (ADR-016); open until the legal confirmation (D3) |
| R9 | Policy friction for system-wide features | Medium | Medium | PO | Phase 7 policy reading | Keep the MVP in-app; prepare the accessibility-tool declaration | **Reduced in Phase 7:** the primary text has been read (ADR-044). The app itself uses no accessibility service and needs no such declaration; a system pointer would need it, with a video. Open for any later release of Spike A |
| R10 | No build environment in the research container (no SDK; `dl.google.com` unreachable) | Certain (today) | Medium | PO | Observed in Phase 0 | D1: CI, a local build or an allowlist; never claim "compiles" without a build log | **Mitigated in Phase 1**: GitHub Actions builds, tests and audits every push (ADR-017). Physical-device work still needs the owner (D6). |
| R13 | Toolchain drift: AndroidX raises the required compileSdk (it rose to 37.1 in Phase 1); pinned versions fall behind (kotlinx-serialization 1.9.0 against 1.13.0); the Kotlin 2.4 line loses support on 3 December 2027 | High | Medium | TL | Lint `NewerVersionAvailable`; AAR-metadata failures in CI | Upgrade deliberately, one change at a time, with CI evidence; the ADR-005 review triggers | Open |
| R14 | CI tooling and evidence access: the session reads job logs and annotations, but not artifact downloads or GitHub's documentation; the `actions/*@v4` steps warn that Node.js 20 is deprecated | Certain (today) | Low–Medium | TL | A warning turns into an error; evidence needed from an artifact | The audit scripts print their evidence into the log, and the test annotator prints the full text of every failing test, including the semantics tree of the screen, so no artifact download is needed; move to newer action versions once verified | Open |
| R15 | Evidence comes only from CI emulators. They have no real front camera, the tests make no physical back gesture, and no accessibility service such as TalkBack runs, so problems that appear only on a device stay hidden | High | High | TL | Phase 2 starts without device results; a manual check (TP-A11Y-01, TP-A11Y-02, TP-INST-03) is still not run at a gate | D6 devices from Phase 2; the manual checks run on a device before Gate G3; every gate table says which evidence comes from emulators | **Triggered in Phase 2**: Phase 2 ended without device results, so Gate G2 is only partly assessed (§8.1). **Unchanged in Phase 8:** more is now tested on emulators (the release build, a still face before the camera, Android 17), but still nothing on a phone. |
| R16 | A dependency sends data off the device that the brief forbids. Found in Phase 2: MediaPipe Tasks reports usage statistics to Google through the data-transport library (ADR-020) | Medium | High | TL | The dependency-facts job or TP-PRIV-02 shows a new transport or telemetry library; the `FaceModelTest` telemetry checks fail | Replace or remove the reporting code at build time, exclude the transport libraries, add them to the deny-list, and test at run time that they are absent; re-check on every upgrade (ADR-020 review triggers) | **Mitigated for MediaPipe 1.3.0** (Phase 2; added in Phase 2) |
| R17 | App size. MediaPipe ships native libraries for four ABIs: the debug APK is 122,943,815 bytes and the unsigned release APK 81,723,907 bytes (CI run 48288739609), a burden on low-end devices | Certain | Medium | TL | APK size in CI | Distribute an Android App Bundle, so that each device downloads one ABI; or split APKs by ABI for direct installs (Phase 8) | **Reduced in Phase 8:** the App Bundle has 42.7 MB, and a phone downloads 13.0 to 14.1 MB, depending on its processor (bundletool's estimate). Most of it is MediaPipe |
| R11 | Over-reliance on a fragile tool for communication | Medium | Critical | CLIN | Study observations | Warnings in onboarding and the README; keep AAC and caregiver routes; never an emergency channel | Open |
| R12 | Fairness: lower accuracy for some groups (glasses, skin tone, eye shape, age) | Medium | High | HCI | Stratified pilot analysis | Diverse pilots; report by group; per-user target sizing | Open |
| R18 | Unintended selections from the Phase 6 inputs: a facial gesture made while speaking or smiling, a natural blink taken for the eye-close gesture, a pursuit matched by chance, or a switch key pressed by accident | Medium | High | HCI | D-13 step 3.2 (natural blinks counted); study observations; stop rule of STUDY_PROTOCOL §11 | All off by default; holds, hysteresis and refractory times; the Try it screen; the facial gesture works only in scanning mode; Help calls no one | Open (Phase 6) |
| R19 | The intended-user study is a clinical investigation of a medical device under the MDR or national law, which would need authorisations the protocol does not plan for | Medium | High | LEG | The regulatory adviser's written opinion (D7) | Precondition of the first session (STUDY_PROTOCOL §1, item 3); no medical claims; the protocol is revised to the adviser's opinion | Open (Phase 6) |
| R20 | The system pointer (Spike A) taps the wrong control in another app or in one of Android's own dialogs: a call, a purchase, a deletion, a permission. EyeAccess cannot know what is under the pointer without reading the screen | High | High | HCI | D-14; any unintended action in a trial | In no release build (Gate G7); before any wider use, a second step before every tap outside the bar, a pointer that starts paused, and a measured rate of wrong taps | Open (Phase 7; the spike build only) |
| R21 | The release build differs from the build that the tests run in: R8 removes or renames something that a library needs, and only users meet the fault. **It happened:** until Phase 8 no release build could start the face model (ADR-049) | Medium | High | TL | A `:releasecheck` test fails; an upgrade of AGP, R8, MediaPipe or protobuf | Every CI run operates the release build itself on emulators from Android 9 to Android 17, with a face in front of the camera on two of them (TP-REL-03); D-15 on phones | **Reduced in Phase 8** for emulators; open for phones |

**Review:** the register is reviewed at the end of every phase. New risks get the next free ID.

**Review at the end of Phase 1** (9 December 2026): R10 is mitigated by the CI workflow; R13, R14 and R15 were added during Phase 1; the other risks are unchanged.

**Review at the end of Phase 2** (9 December 2026): R5 is mitigated for MediaPipe 1.3.0; R15 was triggered, because no device results exist; R16 (third-party data flows) and R17 (app size) were added; R6 waits for the soak test; the other risks are unchanged.

**Review at the end of Phase 6** (20 December 2026): R1's responses, head control and scanning, are built but untested with a face; R3 and R11 now have the study protocol's measures (own AAC kept available, stop rules); R13: lint also reports MediaPipe Tasks Vision 1.5.0 and activity-compose 1.13.1, not adopted yet; R15 is unchanged, because no device check has been run; R18 (unintended selections from the new inputs) and R19 (regulatory status of the study) were added; the other risks are unchanged.

**Review at the end of Phase 7** (22 December 2026): R9 is reduced, because the primary policy text has been read; R20 (wrong taps in other apps) was added; R14: Google's help pages can now be read, but artifact downloads and `dl.google.com` still cannot; R15 is unchanged, because no device check has been run, although the camera probe now runs on emulators with a software front camera; R5 has its first complete run on the 16 KB emulator; the other risks are unchanged.

**Review at the end of Phase 8** (29 December 2026): R21 (the release build differs from the tested one) was added, because it had happened; it is reduced for emulators. R17 is reduced by the App Bundle. R16 has a finding: MediaPipe's native library holds a usage logger of its own; the source shows no way in which EyeAccess starts it, the library imports no function that opens a connection, and the release build sent no packet without the browser (ADR-020). R9: the policy pages were read again and had not changed. R13: lint still reports newer library versions, not adopted. R15 is unchanged and is now the largest risk before a closed test. The other risks are unchanged.

---

## 7. Working rules for every phase

Each phase report contains:

1. Objective.
2. Architecture changes.
3. Files created or changed.
4. Implementation notes.
5. Build commands and **actual output**.
6. Tests run and their results.
7. Limitations.
8. Completion criteria: the gate and its evidence.

PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md are updated in the same change.

**Standing rules:**

- **No invented APIs or versions.** Anything not verified is marked and checked before use (ARCHITECTURE §18).
- **Working, experimental or research** status is stated for every capability (ARCHITECTURE §19).
- **No fake eye tracking.** Until Phase 2–3, gaze-aware components are driven only by tests or by real input such as touch and accessibility services. The UI says that eye tracking is not yet available.
- **Privacy constraints are acceptance criteria**, not afterthoughts (TEST_PLAN §7).

---

## 8. Project checkpoints

Newest first. The section numbers do not change when a checkpoint is added, so references from the other documents stay valid.

### 8.9 End of Phase 8

**Status, 29 December 2026: what Phase 8 can do without a phone, a Google Play account and the owner's decisions is done, and CI run 52566583198 (commit `25b8fec`) passed every job. Gate G8 is not passed: of its nine items, one is met, two are met on emulators or in the drafts only, and six need the owner (TEST_PLAN §10). Nothing has been signed with a release key, sent to Google Play or published there. There is no result from a phone, and none from anyone who used it with their eyes.**

**Gates G2 to G6, assessed first,** as the Phase 8 instruction (§9e) asks: no device results (D6), no pilot data (D4) and no study results (D5) have arrived, so G2, G3, G4, G5 and G6 all stay **not assessed**. No gate has failed, so no fallback applies. Their tables in §8.1 and §8.4 to §8.7 are unchanged.

**Assumption.** The Phase 7 report asked whether to run the device checks and pilots first or to start Phase 8 now, and the reply was "Continue". It was taken to mean: start Phase 8 now. Every square bracket of the instruction counts as "none yet" or "not decided", so D2 to D8 stay open and nothing was decided for the owner.

**What was built** (details in ARCHITECTURE §13 and §16, TEST_PLAN §3.8, and ADR-004, ADR-008, ADR-020, ADR-044 and ADR-048 to ADR-054):

- **The release build:** an Android App Bundle, shrunk by R8, with English and Greek in every download; unsigned, because only the owner signs; version 0.8.2-phase8 (versionCode 9). **Do not use an earlier one:** before 0.8.1 no calibration could finish (item 24 below), and before 0.8.2 whoever paused with the eyes could not go on without help (item 27). targetSdk stays 36 after the review of Android 17's changes (ADR-004).
- **Tests of the release build itself** (ADR-049): the module `:releasecheck` and `scripts/release_check.py` install what Google Play would deliver, operate it from outside on emulators with API 28, API 30, API 33, API 36, API 36 with 16 KB pages and API 37, and measure what it stores, logs and sends. On API 36 and API 37 a still portrait stands before the camera; there the tests also set up head control with it, and the pointer must open a button without a touch. On API 28 the emulator itself fails when an app starts the camera (its log ends with "Unknown format: 0x18"), so the camera has never run on Android 9.
- **Privacy:** Android's Content Capture is off (ADR-048); a new audit reads the native libraries (TP-PRIV-02); a new test shows what a website receives (TP-PRIV-08); an error about a damaged file no longer quotes the file; the privacy policy in English and Greek, in the app and as web pages made from the same texts (ADR-051); draft answers for Google Play's forms, each with the code or audit behind it ([docs/PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md)).
- **Third-party notices:** *About*, *Licences and notices*: every library with its licence, MediaPipe's whole notice, the face models' terms and the word lists' attribution, compared with the App Bundle on every push (ADR-050, [docs/THIRD_PARTY.md](docs/THIRD_PARTY.md)).
- **Accessibility:** Google's Accessibility Test Framework on the release build in both languages; every label is whole on a small phone, in both languages (ADR-008); the pause button covers no other control (ADR-023); procedure D-15 for the checks by hand with TalkBack, Switch Access, Voice Access and Accessibility Scanner.
- **Use without a touch:** tests that follow the app's ways to their end with the pointer alone: typing, calibrating, pausing and going on, the selection test, scanning with a gesture, Quick answers, head control, the settings and browsing (TP-INST-09, TP-INST-15 to TP-INST-17; the list of ways is in TEST_PLAN §3.8). They found items 27, 28 and 32 below. No window of the phone itself opens for the pointer any more, because the pointer could not use it (ADR-054). The report of a calibration now says when the pointer hardly follows the eyes (ADR-053).
- **Store listing** in English and Greek with icon and feature graphic, with four screenshots in each language and their descriptions, taken from the release build on the API 36 emulator (run 52593095284, after the app was named LookPilot) ([docs/store-listing/](docs/store-listing/README.md)), and the owner's step-by-step guide to a closed test ([docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md)).

**The Phase 8 instruction, item by item:**

| Item | Outcome |
|---|---|
| Assess what the results allow of Gates G2 to G6 | No results, so all stay not assessed (above) |
| (1) Read the Google Play pages of ADR-044 again and record changes | Done on 23 December 2026: all 14 pages unchanged, all 45 quotations still there; more pages read for the release (ADR-044) |
| (2) Target-37 review; raise targetSdk only if review and CI support it | Done (ADR-004). It stays at 36: at 37, Content Capture could no longer be turned off. The release build is tested on Android 17 all the same |
| (3) Release build: R8, App Bundle, 16 KB check, tests of the release build on the CI emulators; a baseline profile only if measurable | Done (ADR-049). No baseline profile: its effect cannot be measured without a phone |
| (4) Third-party notices in the app | Done (TP-REL-04; ADR-050) |
| (5) Privacy review on the release build; policy in both languages; answers for the two forms | Done on emulators; drafts written. Open: publication, and the developer's name and contact (D8) |
| (6) Accessibility checks on the release build; procedures for TalkBack, Switch Access and Accessibility Scanner | The automated checks pass; the procedures are D-11, D-12 and D-15. **None has been run on a phone** |
| (7) Store listing in both languages, without medical claims, with the statements and the disclaimer | Written; CI checks the sentences. Whether the disclaimer is right depends on D7 |
| (8) TEST_PLAN §10 with evidence, and instructions for what only the owner can do | TEST_PLAN §10; [docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) |
| No accounts, no real key, no upload, nothing published | Kept. CI signs what it tests, and the release APK for tests on a phone, with keys that it makes and throws away |
| Both spikes stay out of every release build | Kept; the manifest audit of the release build allows no accessibility service and no input method |
| Every ADR-015 rule stands; privacy audits passing; CI green | Kept (run 52566583198) |
| Repeat the 16 KB emulator's tests on the release build | Done; the debug build's tests there now run with 4 GB of memory instead of 2 GB |

**Found and fixed in Phase 8.** Items 1 to 13 and 17 to 39 are faults or gaps of the app, 14 to 16 of the tests. **Items 1, 24 and 27 are the gravest. With item 1 no release build, and with item 24 no build at all, could have been used with the eyes. With item 27, whoever paused the app with their eyes would have needed someone to touch the phone before they could go on.**

1. **No release build could track anyone's eyes.** R8 broke MediaPipe in two places, and the app said "Face detection could not start" (run 51413585631). The release build had been built in every phase since Phase 1 and never run. Two rules fix it; both faults were reproduced outside Android, and each rule alone leaves the other fault (ADR-049, `431d4bd`).
2. **Words were broken on a small phone:** on the keys ("Spac" above "e"), on Quick answers ("Rec" above "alibr", "Βο" above "ήθ"), and in Greek also on buttons and switches. In the largest type a switch left its label room for one letter in a line. The type size is now measured, a switch stands below its label where there is no room beside it, and new tests read the layout of every label on every screen in both languages (ADR-008, `706272f`, `b0aadfc`). Pictures of the screens drawn on a desktop then showed that a word could still break in a very narrow button, because its type got smaller and its letter spacing did not (`7f18b06`).
3. **Every website can see the app's identifier**, because Android's WebView sends it with each request. The privacy text had not said so. It does now, and the owner is advised to choose an ID that says nothing about eyes or disability (ADR-051).
4. **An error about a damaged settings, calibration or bookmark file could quote the file**, for example a bookmark's address (`033470a`).
5. **The tester panel could name the wrong processor:** it said that the main processor had taken over also when that had failed too (`431d4bd`).
6. **Typed text and pages were open to Android's own screen-reading features** (Content Capture) on phones that have them. EyeAccess now turns that off (ADR-048, `20e7830`).
7. **Android's saved state named the open screens by class names that R8 may change in every version**, so a later version could have crashed on a state that an earlier one had saved. Android 16 drops that state when an app is updated. The names are kept now, the build job checks them, and a new test installs the app over itself (ADR-049).
8. **The gaze pause button covered other controls.** With its long Greek label it lay over most of Back on a small phone, and in every language over two cells of the selection test. It now reads only *Pause*, and nothing that can be selected stands or scrolls under it (ADR-023, `b0aadfc`).
9. **On a phone held sideways, the keyboard had room for two keys at a time.** The texts now stand beside the keys (ADR-008, `b0aadfc`). The first picture of it showed the line of state cut there; it now takes up to three lines (`7f18b06`).
10. **A half-typed text was lost when the phone was turned.** It is kept now, in memory only (ADR-027, `b0aadfc`).
11. **A page lost its name after Back, Forward or Reload**, in the list of tabs and for a bookmark made then, which was named by the page's address instead. It had been so since Phase 5. The name now comes from WebView's own list of the tab's pages, in memory (ADR-031, `7f18b06`).
12. **The address button could hide whose website it is.** A small phone showed the first 21 or so characters of an address, so `accounts.example.com.other-site.org` could pass for a page of example.com. The button now shows the website's name, whole and never cut at its end (ADR-030, `7f18b06`).
13. **The list of tabs did not say which tab is open.** "(shown now)" was cut off behind any long title, and only the button's colour told it (run 51620798920). It now stands on a line of its own. *New tab* named both an empty tab and the button that opens one; the button now reads *Open a new tab* (`7f18b06`).
14. **Tests on the 16 KB emulator were cut short** by its 2 GB of memory (run 51403496738). They now get an emulator with 4 GB (`033470a`).
15. **The native-code audit** found address-like texts without a written reason (run 51422292080). Each now has one (`d6f0d5e`).
16. **The release check's own faults:** a key name that Java refused (run 51408478659); touches on keys and buttons that had just moved; the app's own face model, unpacked into the cache, taken for a stored picture; a text searched for as a whole that is part of a longer one (run 51424965865; `706272f`); a label test that looked for the key *Close* on a page of a letter group where it is not (run 51570818511; `b0aadfc`); and a list of links that was always empty, because the first screen of the test's page, example.com, has no link. The check now follows a link of GOV.UK's help page and reopens the page from its bookmark (`7f18b06`). Later the test website with the expired certificate reset the connection. The test chose *Reload* and waited for the notice to go away; when the next attempt fails at once too, the notice is back before the screen is read again, and the test took that for a fault (`bd82109`). On another emulator the same run even reported that a page with an expired certificate had been opened. Its picture shows WebView's own error page, which names the address and was still there while the attempt was repeated; no page of the website was shown, and the tests with bad certificates on a local server passed on every emulator. The check now tells that page from a website's (run 52280321983; `827fc40`).
17. **Head control could not be set up while eye control was off.** There was no pointer to select *Keep head control* with, so after 20 seconds the app went back to eye gaze without saying why. That is the way of someone who turns eye control off because gaze does not work for them, and then tries head control. Setting it up now turns eye control on, as a calibration does, and *Control methods* says when eye control is off (ADR-022, `9065636`).
18. **The privacy policy left things out.** Each of its sentences was checked against the code. It had not said that a calibration stores how wide the eyes are usually open and the estimated distance from the screen, that quick answers are spoken without *Speak*, that a touch on a field of a web page could open the phone's own keyboard (since item 28 it opens the gaze keyboard), and that a page can show again what was entered in it (ADR-051, `9065636`).
19. **Part of the browser could be reached only by touch.** On a phone the notice about a bad certificate is longer than its space: its *Close* was cut off, and *Up* and *Down* moved only the page behind it. A long question of a website hid its *OK* in the same way, and on a phone held sideways neither had room for a button. It had been so since Phase 5; the pictures of run 51633352450 showed it. *Up* and *Down* now move what covers the page first, and its buttons stay in view (ADR-032, `9065636`).
20. **Nothing kept the screen on while the eyes or the head controlled the app.** Android counts only touches and keys as use of the phone. After its usual time without one it would have turned the screen off, in the middle of reading or typing, and the phone would have locked. A person who cannot touch it could not have got it back. It had been so since the pointer of Phase 3, except on *Camera setup* and the first page of the calibration. No test could show it, because every test tool of this project tells Android to keep the screen on. The app now keeps it on while the camera follows the eyes or the head, also while paused, and the release check leaves the phone untouched under Android's own rule (ADR-022, TP-INST-14, `7fa2853`).
21. **In dark mode the pointer could hardly be seen on a white web page,** and neither could the scanning highlight: both were light, with a white border (1.3:1 on white). The *Pause* button had no ground, so its word stood in the middle of the page's text. The pointer had been so since Phase 3, the rest since Phases 5 and 6; the tests had drawn only the default colours. Each now has a light and a dark part that differ by at least 9:1, *Pause* has a ground, and the tests cover all four colour schemes (ADR-052, TP-A11Y-01, TP-A11Y-03, `7fa2853`).
22. **When a page crashed, the browser could hide it.** If the list of the page's links was open, it said that nothing to select had been found, and the notice with *Reload* stayed behind it. Once that notice was closed, *Reload* in the menu had nothing to reload. It had been so since Phase 5. Run 51679361894 showed it, when Android's own runtime ended a page's process on the 16 KB emulator. The list now closes, and *Reload* opens the page again (ARCHITECTURE §11, TP-INST-09, `7fa2853`).
23. **Some texts spoke only to people who point with their eyes.** The warning before eye control is turned off did not say that head control and scanning stop with it, so someone who uses only the head could have given up the only pointer without knowing it. With head control, *Try the keyboard* said that eye control was not calibrated and that one could still type by touch, and never why its keys are small; a picture of run 51679361894 showed this. Five more texts said "look" where the pointer or the scanning decides. All of them were so since head control and scanning came in Phase 6. They now fit every way of pointing, in both languages (ADR-022, ADR-037, TP-INST-11, `fa255f5`).
24. **No calibration could ever finish.** After the last target the screen said "Working…" and stayed there, without *Back*. The step that calculates belonged to the part of the screen with the targets. It took that part away before it had calculated, and Compose cancels what belongs to a part that is gone. It had been so in every build since Phase 3. **Nobody could have used eye control, and the phone checks and pilots that every report since Phase 3 has offered would have stopped at this point.** The tests had covered the calculation and the screen's first page. TEST_PLAN §3.3 did say that the way through the screen had no test on a device, and counted the tests of the calculation as enough. The fault was found by asking which ways through the app no test had followed to the end, and shown with the old code on a desktop. The calculation now ends before the screen changes; whole calibrations are tested with a synthetic eye, and in the release build with the emulator's camera (ARCHITECTURE §8, TP-INST-15, `df282a3`).
25. **On the calibration's pages there was no pointer.** The app hid it, the pause button and scanning on all of them, and not only while the targets are shown. Someone who points with the head, scans, or already had a calibration could not see where they were pointing at *Start*, *Save and use* or *Back*. It had been so since Phase 3, for scanning and head control since Phase 6. Everything is now hidden only while the targets are shown (ADR-022, TP-INST-16, `df282a3`).
26. **A phone flipped straight from one landscape side to the other kept the wrong calibration,** and the camera's picture would have stood upside down for the face model, because Android need not rebuild the screen for such a turn. Both now follow the display's rotation (ADR-006, TP-INST-17, `df282a3`). The picture itself can be checked only on a phone (D-15, step 9).
27. **After a pause with the eyes, *Resume* never answered to them.** A button answers again only after the pointer was seen elsewhere, so that nobody selects twice by resting on it. While paused, however, the app hid from the dwell engine where the pointer was, except on *Resume* itself. For the engine the pointer had therefore never left the button. Whoever had selected *Pause* with the eyes or the head needed someone to touch the phone, unless the camera happened to lose the face for a moment. It had been so in every build since Phase 3, also in 0.8.1; a pause by touch was not affected. The tests had paused by touch, or had tested the engine's own pause, which no screen used. The first test that paused and went on with the pointer alone showed it (run 51702108232). The engine now knows about the pause and gets every sample, and *Resume* needs one and a half times the dwell time, as ARCHITECTURE §9.1 had always said (ADR-023, TP-INST-16, `f0486c9`).
28. **In the browser the phone's own keyboard could open over half of the screen.** A page takes a tap by the app for a touch, and after the first one every field that gets the focus brings up the phone's keyboard. The pointer cannot use that keyboard, and EyeAccess had no way to close it. On the API 36 emulator it left the page about a fifth of the screen's height (run 51702108232). ADR-029 had noted in Phase 5 that a phone might do this and had left it to the pilot. The phone's keyboard now stays closed in the whole app, and a touch on a page's field opens the gaze keyboard (ADR-054, TP-INST-09, `f0486c9`).
29. **After the pointer had pressed a page's button, the page could open the phone's calendar, colour picker or list.** The pointer cannot use these windows either, and EyeAccess cannot close them. It was found in Chromium's source while item 28 was repaired; no emulator had shown it. They now stay closed for as long as a tap by the app counts as a touch, and still open for a finger (ADR-054, TP-INST-09, `f0486c9`).
30. **While the page's view changed its height, a tap could land on another link than the chosen one.** The app worked out the place from the view's width and height, but after a change, for example when the phone's keyboard opens, the page still reports its old height for a while. In a desktop Chromium, with a view of 412 pixels and a page that still had 1,155, the tap for the second link hit the first. It had been so since Phase 5. The place now follows from the width alone (ADR-029, `f0486c9`).
31. **Checkboxes, round buttons and lists that a website draws itself could not be chosen.** Such a website makes the real control transparent and shows its own drawing, as the GOV.UK design system does with checkboxes and round buttons (Government Digital Service, n.d.a; n.d.b). *Links* left out everything transparent. ADR-029 had said so in Phase 5, but no list of limitations did. *Links* now offers such a control when a tap in its middle reaches it (ADR-029, `PageActionsTest`, `f0486c9`).
32. **Nothing said that *Delete all data* also takes the pointer away.** The calibration is deleted with everything else, so whoever confirmed it with the eyes stood before the Welcome page without a pointer, and somebody had to touch the phone. The question before eye control is turned off had such a warning, this one did not. It has one now, in both languages. It was found while the last ways through the app were followed with the pointer alone (TP-INST-16, `235c71f`).
33. **Speech could fall silent for good, and EyeAccess did not notice.** The speech engine is another app. When Android ends its process, for one to update it, the app's connection does not always come back: on Android 12 and 16 never, on Android 9 and 11 not after an update, as Android's source shows. EyeAccess ignored the engine's answers, so *Speak* and the quick answers would have looked usable and said nothing until EyeAccess was started again. Two smaller gaps came with it: a voice that someone had installed, as the app itself advises, counted only after a restart; and Quick answers did not say when there was no voice, although Settings promised it. All of it had been so since Phase 6, and no test had followed speech to its end, because the emulators have no voice for it. EyeAccess now opens a new connection and has the text spoken again, looks for new voices whenever it comes back to the front, and says on Quick answers when nothing will be heard. The release check brings a speech engine of its own (ADR-041, TP-INST-18, `2faaa95`).
34. **With large type, the sentence that *Help* calls no one could be out of sight.** It stands above the quick answers, where there is little room, and only a finger can scroll there. With the phone's type at 200 % on a small phone, the title alone filled that room. On a desktop computer, 160 of 336 combinations of screen, type size, button size and language cut or hid the sentence. The title and the help now use smaller type where they must, until the sentence is whole, and none of the 336 cuts it. It was found while the pictures of item 33 were looked at (`2faaa95`). The rest of the help, such as how an answer is chosen, was still often cut: a second measurement on that computer found it so in 630 of 720 combinations. The help now also has the place of the chosen answer until there is one, takes smaller type for that too, and says in a few words that there is no voice. It can be read whole in 700 of the 720; in the other 20, on the smallest phone in Greek with extra large buttons and no voice, its last line is cut. After an answer only the sentences stay that are whole above it (ADR-040, TP-INST-13, `e1ed243`).
35. **On a small phone, or in large type, the keyboard could have no keys.** The name of the field, *Speak*, the typed text and the line of state took the room they needed, and the keys got what was left. When a voice was missing, the long advice about it below *Speak* could by itself take most of a small phone's height. Of 1,152 combinations of screen, type size, button size, language, speech and key size, measured on a desktop computer, 259 had no key at all, and in 152 *Speak* was cut. The keys now get their room first. The texts share the rest: their type gets smaller where it must, and then the name of the field or the line of state makes way. In all 1,152 combinations there are now at least two keys, each at least 60 dp high, and *Speak* is whole; in 768 more, with a question open, a long name or the typing test, no text is cut, and a whole line of the typed text can be read. The advice about a missing voice now stands on *Settings*, and on the keyboard a few words say that there is none. Two smaller faults came to light on the way. In larger type the typed text lost the top of its upper line, because the app kept less height for a line than Compose gives it: by AndroidX's source, two lines were 3.2 dp short at a type size of 115 % and 16.5 dp at 200 %. And where not even two keys of the wanted size have room, the two smaller ones stood one above the other in a low, wide area; now they stand side by side. On a small phone held sideways, with the type at 130 %, each is then 147 dp wide and 192 dp high, no longer 295 by 96. These faults were found after items 33 and 34, in a search for texts that only a finger can scroll, when the keyboard was drawn with speech on small screens (ADR-008, ADR-041, TP-UNIT-21, TP-INST-12, TP-INST-13, `d57fa46`).
36. **Checkboxes and round buttons that a website hides behind their label still could not be chosen.** Item 31 covers only controls that a tap in their middle reaches. Many websites hide the real control in another way: they shrink it to nothing, push it out of the page or do not display it, and its label does the work. Of seven such patterns, tried in a desktop Chromium, *Links* listed one. It now lists such a control while its label is in view, and chooses it with a script's click on the label. A tap there would be less certain. Chromium looks for links and controls in an area of 20 to 32 dp around a tap, and in the trials a tap on a label followed a link inside it. With the click, 20 such controls at three page sizes ticked themselves and nothing else. A checkbox whose label cannot be seen either, which is a trap for robots, stays out (ADR-029, `PageActionsTest`, `d57fa46`).
37. **On a small phone with very large type, and on most phones held sideways, a screen could have no room for its content.** The frame that about 24 screens share kept *Back*, the title and the scroll buttons in view, and the content got what was left. Measured on a desktop computer with 45 titles, English and Greek, that was less than the height of one button in 124 of 1,800 upright combinations of screen, type size, button size and title, all with type of 150 % or more, and in 851 of 1,080 sideways. In the worst of them nothing was left, and at 200 % even *Back* or a scroll button could vanish. The content now gets its room first. Where it is short, the title scrolls with the content; on a phone held sideways the scroll buttons, and in scanning mode the *Select* bar, stand beside the content. In the same combinations at least 200 dp are left upright (110 dp above the *Select* bar) and 184 dp sideways. On Home, *Pause* covered half of the app's name in the largest type; the name now keeps to its half of the width. It was found when the question of item 35 was asked of every screen (ADR-008, ADR-036, TP-INST-19, `b06b68d`, `5fe44ff`).
38. **The rest reminder hid the pointer, and its own *OK* could vanish.** It was drawn over the pointer and over the scanning highlight, so for up to 20 seconds nobody could see where they pointed in that part of the screen, not even at *OK*. With large type its text also left *OK* too little room: in 81 of 128 combinations of screen, type size, button size and language the button was not whole, at the normal type size only on a phone held sideways. Nobody was stuck, because the reminder goes by itself after 20 seconds. It had been so since Phase 6. The pointer and the highlight are now drawn over everything else, and *OK* is whole in all 128 (ADR-039, TP-INST-13, TP-INST-16, `5fe44ff`, `1fe8e57`).
39. **On a phone held sideways a web page had hardly any height, and *Area* nothing to choose.** The two rows of buttons below the page left it 19 to 145 dp there, measured with the real layout on a desktop computer. *Area* also leaves the strip free in which *Pause* stands, so its cells had 8 dp of height at most and usually none: whoever selected *Area* had only *Cancel* to choose. In very large type the instruction of *Area* even took room from every page while it was not shown. It had been so since Phase 5. In a low window the buttons now stand beside the page, which has the whole height, and the open page stays when the phone is turned. *Area* has as many cells as fit in the chosen button size: six on an ordinary phone held upright, and fewer where the page is low or narrow (ADR-008, ADR-029, TP-INST-09, TP-REL-03, `bd82109`).

**Two precautions, not faults.** The face model runs on the main processor unless a tester chooses the graphics processor, which no test has ever been able to use; until Phase 8 a phone would have tried it first (ADR-006). And the build tries a download again for about a minute when a server refuses it for the moment, because one job of run 51689853289 had failed at that (ARCHITECTURE §3.4).

**CI runs in Phase 8:**

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 51403496738 | `20e7830` | Cancelled by the next push | Build job and camera probe passed; the 16 KB tests were cut short (item 14) |
| 51408478659 | `47fc426` | Cancelled by the next push | Build job and camera probe passed; no release check could start (item 16) |
| 51413585631 | `033470a` | Cancelled by the next push | Build job, 16 KB tests and camera probe passed. **The first release checks that ran: the face model could not start** (item 1) |
| 51422292080 | `a01a355` | Failed | The stricter native-code audit stopped the build job (item 15). The first run of the build with the R8 rules (`431d4bd` was pushed together with it) |
| 51424965865 | `d6f0d5e` | Failed (release checks) | Everything else passed: build, instrumented tests on API 28, API 36 and 16 KB, camera probe. The app finds the face in the release build. The failures were the tests' own (item 16) |
| 51570818511 | `706272f` | Failed | All four release checks, the build job and the camera probe passed for the first time. The new label tests found a shortened quick answer on a small phone held sideways (item 2); another looked for a key on the wrong page (item 16) |
| 51620798920 | `b7e61c2` | Failed | Both jobs with the debug build's tests failed on one label, cut in the Greek list of tabs (item 13). Everything else passed, with the new tests for updates and a turned phone |
| 51633352450 | `7f18b06` | **Passed** | Every job passed for the first time. In two trial jobs the release build's camera also ran on Android 11 and 13. The pictures showed a notice whose button was cut off (item 19), and a check of the texts against the code found items 17 and 18 |
| 51679361894 | `9065636` | Passed; one test failed in the 16 KB emulator's job, which is allowed to fail | The first release checks of head control: with eye control off before, its set-up gave a pointer on API 36 and API 37. The failed test met a page whose process Android's own runtime had ended, which led to item 22. The pictures showed item 23 |
| 51689853289 | `fa255f5` | Cancelled by the next push | The build job had passed. The camera probe's job had failed before it started an emulator: GitHub's file server answered its download of a word list with "503" (busy), and the build gave up at once. It now tries a failed download again, up to six times within about a minute (`0ba0012`) |
| 51691828787 | `0ba0012` | **Passed** | Every job passed, with the retry of downloads and the new tests of items 20 to 23: a phone that nobody touches, the pointer over web pages in all four colour schemes, a page whose process has ended, and the texts for head control. Meanwhile the search for ways through the app that no test had followed to the end had found items 24 to 26 |
| 51702108232 | `df282a3` | Failed | Calibrations ran to their end for the first time, with a synthetic eye. The first tests of the whole app with the pointer alone found that *Resume* never answered (item 27) and that the phone's own keyboard opened over the page (item 28); repairing that led to items 29 to 31. One new test had assumed too much about a screen's height. On the 16 KB emulator WebView's own page process also crashed once, in a system call that its sandbox forbids; the app showed its notice with *Reload* as it should |
| 52148337143 | `f0486c9` | Cancelled by the next push | The build job had passed. Following the last ways through the app with the pointer alone, on a desktop, had meanwhile found item 32 |
| 52149983900 | `235c71f` | Cancelled by the next push | After one minute: the release check now also runs a calibration on Android 11 and 13 |
| 52150156855 | `36ddd70` | Failed in one test, because of its own page | All six release checks passed, for the first time with a whole calibration on Android 11 and 13, and so did every test of the app with the pointer alone, on API 28, API 36 and 16 KB. On the test's page for items 31 and 36, the field that should catch robots stuck out from under the text above it, and the app rightly listed it |
| 52280321983 | `cfc6243` | Failed in one test of the release check, on API 36 and 16 KB | The website with the expired certificate reset the connections there. The test could not see an attempt that fails at once, and took WebView's own error page for the website (item 16); the app had refused as it should. Everything else passed, with the first emulator tests of items 33 to 36: speech up to the speech engine, also after the engine had ended, a keyboard that always has keys, and checkboxes hidden behind their label. Meanwhile the pictures and measurements had led to items 37 to 39 |
| **52566583198** | `25b8fec` | **Passed** | Every job passed, with the tests of items 24 to 39: whole calibrations, a phone flipped over, the app with the pointer alone, with head control, the settings and *Delete all data*, pausing and going on with it, no window of the phone after a tap by the app, controls that a website draws itself or hides behind their label, speech up to the speech engine, also after the engine had ended, a keyboard that always has keys, and room for the content of every screen and for web pages, also on a phone held sideways |
| **52593095284** | `3273601` | **Passed** | Every job passed with the owner's application ID, `io.github.xman70.browser`, and the name LookPilot: 486 JVM tests, 319 and 130 emulator tests of the debug build and the release check on all six emulators, no failures. No packets while the browser was closed (11 to 49 minutes) |

**Limitations and risks carried forward:**

- **No phone and no living face.** Everything above comes from emulators. Gates G2 to G6 stay not assessed, and D-1 to D-15 have not been run.
- **The camera has not run on Android 9, 10, 12, 14 and 15.** On the Android 9 emulator the emulator itself fails when an app starts the camera. On Android 11 and 13 the release build's camera works on the emulator, but a face was put before it only on Android 16 and 17. Among the phones of D-15, take one with an older Android version first.
- **The graphics processor has never run the face model.** Every emulator falls back to the main processor, which is now the default (ADR-006). Whether it is fast enough on a phone, and whether the graphics processor is faster and stable, only D-5 can show.
- **Some fields of web pages cannot be filled.** Fields inside a frame, as many card payments use them, are not listed, and since ADR-054 a touch does not bring up the phone's keyboard for them either. Fields for a date, a time, a colour or a range are not offered to the pointer, and a page's button that opens the phone's calendar does nothing for it. A finger can still use the calendar and those fields, but not type into a frame (ADR-054).
- **The first calibration with a real eye is still to come.** Whole calibrations have run with a synthetic eye, and in the release build with the emulator's camera, which shows no face or a still portrait.
- **The checks by hand with TalkBack, Switch Access, Voice Access and Accessibility Scanner** have not been done. The automated checks find only part of what makes an app unusable.
- **The privacy policy and the declarations are drafts by an engineer, not legal advice.** The questions for an adviser are in the release guide (§2) and in docs/THIRD_PARTY.md (§4).
- **No packets were seen while the browser was closed, on emulators only.** The recording covers 13 to 49 minutes of use on each of the 6 emulators. D-8 repeats it on a phone or for longer.
- **Google can change its pages**; they must be read again before any upload.
- **Upright is still the better way to mount a phone,** as both protocols ask. Held sideways, every screen now has room for its content (items 35, 37 and 39), but on the smallest phones a web page is only 280 dp wide there, and 160 dp beside the *Select* bar of scanning. Turning the phone also needs a calibration for that direction (§8.4).
- **Newer library versions** are reported by lint (R13) and were not adopted.
- **From Phases 2 to 7:** everything in the lists of §8.8, §8.7, §8.6, §8.5, §8.4 and §8.1 still stands, because no device check, pilot or study has been run since.

### 8.8 End of Phase 7

**Status, 22 December 2026: Phase 7 is finished; CI run 51128375353 (commit `0b75af1`) passed every required check. Gate G7 is decided: no-go for both options in the Phase 8 release. After it, the system pointer may be developed further under stated conditions, and the keyboard only together with it. Neither spike is ready for users, neither is in the app's debug or release build, neither has been uploaded anywhere, and nobody has used either with a real face.**

**Gates G2 to G6, assessed first,** as the Phase 7 instruction (§9d) asks: no device results (D6), no pilot data (D4) and no study results (D5) have arrived since Phase 6, so G2, G3, G4, G5 and G6 all stay **not assessed**, and no gate has failed, so no fallback applies. Their tables in §8.1 and §8.4 to §8.7 are unchanged. Phase 7 supplies none of the evidence they lack (§9e).

**Assumption.** The Phase 6 report asked whether to run the device checks and pilots first or to start Phase 7 now, and the reply was "Continue". It was taken to mean: start Phase 7 now, without device, pilot or study data. The reply did not include the Google Play policy text, and did not say that the build session could reach `support.google.com`.

**Primary policy text.** The build session could not reach `support.google.com`, so, as the Phase 7 instruction requires, work stopped there until the owner allowed that host for the build environment (an approval in the app, 21 December 2026). The pages were then read directly, and every requirement is quoted in ADR-044. On 22 December the complete Developer Program Policy was read too, because none of the pages named keyboards; it does not name them either.

**What was built** (details in ARCHITECTURE §20, TEST_PLAN §3.7 and ADR-044 to ADR-047):

- `:spike:pointer` (Spike A, ADR-046): an Android accessibility service that draws a pointer over other apps, taps where the user dwells, and has a bar with Back, Home, Recent apps, Notifications, Scroll up, Scroll down, Pause and Turn off; an explanation screen that needs an explicit "I agree"; in English and Greek. It exists only in the app's new `spike` build (application ID suffix `.spike`), where it shares the app's camera session, calibration and settings.
- `:spike:keyboard` (Spike B, ADR-047): an app of its own whose manifest requests no permission; an Android keyboard that reuses the gaze keyboard; `FieldPolicy`, which turns each field's password and privacy flags into the keyboard's rules; a practice screen; in English and Greek.
- `:spike:cameraprobe` and `scripts/camera_probe.py` (ADR-045): a test fixture that asks Android itself, without test instrumentation, whether an app may use the camera while it shows no screen, with three controls; an informational `camera-probe` CI job runs it on API 36 and API 37 emulators with a software front camera.
- The app: the `spike` build type; an application class that the spike build can extend and one function that runs the camera session for a component without a screen; the gaze keyboard's keys no longer move while the typed text grows, the end of a long text stays in view, and the keyboard has a compact form for Spike B; version 0.7.0-phase7 (versionCode 6).
- Audits: TP-PRIV-01 for the spike build, the keyboard spike and the probe, each with its own list of what is allowed; TP-PRIV-02 for their dependencies; TP-PRIV-05 rules for what each may read, keep or send.
- Tests: TP-SPIKE-01 (37 JVM tests), TP-SPIKE-02 and TP-SPIKE-03 (10 tests each on API 36), TP-SPIKE-04 (the camera probe) and TP-INST-12 (the keyboard's layout, on API 28 and API 36).
- Documents: ADR-044 (the policy, quoted) to ADR-047; ARCHITECTURE §20; device procedure D-14; feasibility report §5.3, rewritten from the primary policy text.

**Gate G7** (§4): "A written go or no-go for each option, citing primary policy text and spike results."

**Decision, 22 December 2026:**

| Option | In the Phase 8 release | After the release |
|---|---|---|
| **Spike A:** a system pointer (accessibility service) | **No-go** | **Go for further development, under the conditions below** |
| **Spike B:** the gaze keyboard as an Android keyboard (input method) | **No-go** | **Go only together with Spike A** |

*Why not in the release.* No gate that measures gaze has been assessed (G2 to G5), and a pointer over other apps needs more accuracy than EyeAccess itself: other apps' controls are often small, and a missed tap can do something there. What a production version needs, listed below, is not built.

*Why it is worth continuing.* The main doubt was the camera, and Android 16 and Android 17 both allowed it on the emulators (TP-SPIKE-04). Google Play's policy has a place for such a tool. Both spikes work on an emulator without reading the screen or the text in a field.

**Spike A, the system pointer**

- **Policy text it rests on** (ADR-044; Google Play Console Help, n.d.a; n.d.c):
  - Eligibility: "Only services that are designed to help people with disabilities access their device or otherwise overcome challenges stemming from their disabilities are eligible to declare that they are accessibility tools." EyeAccess has that purpose, and "Switch-based input systems which support people with motor impairments" is one of the policy's examples.
  - No autonomy: "Any use of the Accessibility API that enables an app to autonomously initiate, plan, and execute actions or decisions is strictly prohibited." Each action here needs its own dwell.
  - No workarounds: the API must not be used to "Work around Android built-in platform security controls, privacy controls and notifications". Android itself gives an enabled accessibility service the camera; the spike uses no foreground service and no hidden screen to get it.
  - Consent: an accessibility tool is exempt from the policy's disclosure. The spike explains and asks all the same.
- **Spike results it rests on:** TP-SPIKE-01 (28 of its tests), TP-SPIKE-02 (all 10 tests passed on API 36) and TP-SPIKE-04 (camera frames with only the accessibility service on, on API 36 and API 37; all controls refused).
- **Privacy and security risks:**
  1. **A missed tap can act** in another app or in one of Android's own dialogs: call, send, buy, delete or grant a permission. EyeAccess cannot know what is under the pointer without reading the screen (R20).
  2. **The camera runs while other apps are in front**, also while the pointer is paused. Nothing is stored or sent, the user agrees first, and Android's camera indicator should show; whether it does is for D-14 to see.
  3. **The lock screen:** with the screen on and the phone locked, the pointer can tap what the lock screen shows.
  4. **The user can be left without control:** gaze can turn the pointer off, but only Android's settings can turn it on again. Each tap also cancels a touch in progress.
  5. **An accessibility service could do much more.** A later change could ask Android for the screen's content; the manifest audit and the source audit fail if it does.
- **What a production version would need**, as conditions for continuing:
  1. Gates G2 and G3 passed with real faces, and D-14 passed on at least one phone, with the camera indicator seen.
  2. A second step before every tap outside the bar, for example a magnified grid around the first fixation, and a measured rate of wrong taps before anyone relies on it.
  3. A pointer that starts paused, a rule for the lock screen, a smaller bar, no bar at all while the pointer cannot work, and (added in Phase 8) a screen that stays on while the pointer is in use (ADR-046).
  4. A way to set it up and turn it on again without touch, or a written procedure for a helper (R4).
  5. The Play declaration with its video, a listing that documents the use of the API, a privacy policy, the Data safety form and the Health apps declaration (ADR-044).
  6. A record of which version of the explanation the user agreed to, so that a changed explanation is shown again.
  7. The study protocol extended before any intended user tries it.

**Spike B, the gaze keyboard as an Android keyboard**

- **Policy text it rests on** (ADR-044; Google Play Console Help, n.d.b; n.d.e; n.d.h): the complete Developer Program Policy names no rule for keyboards, so its general rules apply:
  - "Spyware is a malicious application, code, or behavior that collects, exfiltrates, or shares user or device data that is not related to policy compliant functionality."
  - "User data accessed by your app that is only processed locally on the user’s device and not sent off device does not need to be disclosed."
  - Whether text typed into another app's field counts as sharing is not settled by the text (ADR-044 f).
- **Spike results it rests on:** TP-SPIKE-01 (9 of its tests) and TP-SPIKE-03 (all 10 tests passed on API 36). TP-SPIKE-04 also shows that a keyboard could use the camera itself while it is shown. The spike does not, because it would need the camera permission and a second copy of the face tracking.
- **Why only together with Spike A.** With gaze alone, nobody can open a text field in another app, or press this keyboard's keys, without the system pointer. On its own it helps only people who can touch the screen or use Switch Access, and they can use other keyboards already.
- **Privacy and security risks:**
  1. **A keyboard receives everything typed on it, passwords included.** This one holds no network permission and stores, logs and learns nothing (TP-PRIV-01, TP-PRIV-05, TP-SPIKE-03).
  2. **Android can hand a keyboard some of the text already in the field.** The spike never reads it, which the source audit checks, but it is in the keyboard's memory.
  3. **The secure window for passwords was checked only as a setting** (`FLAG_SECURE`); no screenshot was taken (D-14).
  4. **Unsent text lives only in the keyboard's memory:** it is lost if Android ends the keyboard, or if the user chooses another keyboard in Android's own list.
- **What a production version would need:** everything Spike A needs; a much smaller keyboard, because this one took 74 % of the height of the CI emulator's small phone; typed text kept when the keyboard closes, with predictive back on; real key presses for fields that accept nothing else; an app of its own, so that it never gains the browser's network permission; and the answer on sharing for the Data safety form.

**The rest of the Phase 7 instruction:**

| Item | Outcome |
|---|---|
| Read the primary policy text and record each requirement, quoted with its source and date, before building on it | ADR-044, committed before the first spike code (`59e7ac6`), and extended on 22 December. Every quote was checked word for word against the saved pages |
| Spike A in its own optional module, off by default, enabled only in Android's accessibility settings, after an explanation and explicit consent | `:spike:pointer`, only in the `spike` build. Turned on without consent, it opens the explanation and turns itself off (TP-SPIKE-02) |
| It acts through gestures and global actions, reads no more of the screen than pointing needs, and never collects screen content or typed text | It reads nothing of the screen (`canRetrieveWindowContent="false"`, no events). TP-SPIKE-02 checks what the installed service asks of Android; TP-PRIV-05 fails on any window-content, event, screenshot or key API |
| Whether the camera can be used while no EyeAccess screen is visible, on API 36 and API 37, from documentation and from a test | Documentation: no page read answers it (ADR-045). Test: TP-SPIKE-04: yes on both, with an enabled accessibility service and with a shown keyboard; the three controls were refused |
| Spike B in its own optional module, reusing the gaze keyboard, with no network access, no logging of keys and no learning | `:spike:keyboard`. TP-SPIKE-03 checks that it holds no permission and that Android refuses it a socket; TP-PRIV-05 that it logs, stores and learns nothing |
| It respects each field's password and privacy flags, verified in the API reference | ADR-047 quotes the reference; TP-SPIKE-01 and TP-SPIKE-03 test the rules with the platform's own values and with real fields |
| Every ADR-015 rule stands | TP-PRIV-05 passes on 148 production files. The only new stored item is the consent to the system pointer, one yes-or-no value |
| TP-PRIV-01 and TP-PRIV-05 extended to every new service, permission and module; audits passing; CI green | Done, and TP-PRIV-02 as well |
| The 16 KB browser tests stay open until a device or a larger emulator runs them | They ran sooner than expected: in run 51128375353 all 47 browser tests passed on the CI's 16 KB emulator, for the first time. The device check stays open (below) |
| Neither spike presented as ready for users | Their names in Android's settings end in "(experimental)"; the explanation screens, the README and the ADRs say that they are not ready |

**Found and fixed in Phase 7.** Items 1 to 4 came from the CI runs, and items 5 to 8 from reading the code and the documents against each other.

1. **Spike A's tests could not open their target screen** (run 50834785892): its name in the test manifest was relative to the test package. Three tests failed; fixed in `1354a5d`.
2. **A test read the camera's state too early** (the same run): the service cleared its test hook before it had stopped the camera. It now stops the camera first, and the tests wait for it (`1354a5d`).
3. **The camera probe could not start its emulators** (run 50847990581): the tool that creates an emulator and the emulator itself looked in different folders. The script now gives both the same folder (`0b75af1`).
4. **Spike B's window was too short** (the same run): at a fixed 60 % of the screen, the main keys did not fit on one page on the small emulator phone, so five tests could not find Done. The window is now as high as its keys need, up to 80 % of the screen (`0b75af1`). In that run Spike A's Turn off test also timed out once; the cause was not proven. The tests now look at a target until something happens, because an emulator that stutters needs longer than the dwell time, and they print how long it took.
5. **The app's own keyboard moved its keys while the user typed** (Phase 4 code): the typed text grew to a second line and the status line came and went, so keys slid from under the user's gaze; and the end of a long text could be cut off. Both have a fixed height now, and TP-INST-12 tests it (`0b75af1`). No typing pilot has been run, so no result is affected.
6. **The pointer bar's buttons moved by about 29 dp** when its message came and went, and their stored positions could go out of date. The message is now below the buttons, and the positions are read when they are needed (`0b75af1`).
7. **Spike B could lose typed text with one selection**: Hide and Next keyboard dropped it, and Back on Android 16 could close the keyboard without asking it. All three now ask first (ADR-047, `0b75af1`).
8. **The documents and the consent text were wrong about the camera during a pause.** ADR-046 and the architecture said that it stops while the system pointer is paused. It keeps running, because Resume is selected by looking at it, and the explanation did not say so. The explanation (English and Greek), the ADR and the architecture now do (`0b75af1`, `1046772`).

**CI runs in Phase 7:**

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 50834785892 | `24d2a8b` | Failed (emulator job) | Build job passed: 427 JVM tests, no failures, 1 skipped (TP-REPLAY-01). API 28 and API 36: 184 tests, 4 failures, all in Spike A (items 1 and 2). |
| 50847990581 | `1354a5d` | Failed (emulator job) | Build job passed: 436 JVM tests, no failures, 1 skipped. API 28 and API 36: 192 tests, 6 failures: five in Spike B and one in Spike A (item 4). Camera probe: could not start (item 3). |
| 51128375353 | `0b75af1` | **Passed** (all five jobs) | Final Phase 7 run. JVM: 437 tests, no failures, 1 skipped (TP-REPLAY-01). API 28 and API 36: 201 tests, no failures, 4 skipped (`CameraSetupTest` step 3 on both, for want of a front camera; on API 28 the Safe Browsing opt-in and renderer-crash tests, which that image's WebView 69 cannot run). 16 KB emulator: 80 tests, no failures, 1 skipped (`CameraSetupTest` step 3); the browser tests completed there for the first time. Camera probe: answered on API 36 and API 37.2 (TEST_PLAN §3.7). TP-PRIV-01, -02 and -05, the R8 release build and TP-REL-02 passed; lint's 20 warnings are all about newer versions or the target API level. |

**Limitations and risks carried forward:**

- **No real face, again.** Nobody has used either spike with their eyes. The tests press the keyboard's keys and place the pointer's gaze themselves; the camera probe shows only that pictures arrive. Gates G2 to G6 stay not assessed.
- **D-14 has not been run.** What a phone maker's Android allows, Android's camera indicator, the keyboard and the pointer working together, and the secure window on a real screen are all unknown. The probe ran on API 36 and API 37.2 emulators only; Android 9 to 15 were not probed.
- **Spike A's own camera session has not run in the service with a real camera.** The probe opens the camera directly; the CI emulators that run Spike A's tests have no front camera.
- **What is under the pointer is unknown** to EyeAccess, by design (R20). TalkBack, Switch Access and Voice Access were not tried together with it.
- **The 16 KB emulator:** in run 51128375353 all of `:app`'s and `:feature:browser`'s tests passed there (80 tests, 1 skipped), the browser's 47 for the first time. One run is not proof of stability: the emulator still has 2 GB of memory, Android ended 399 processes of other apps and finished tests during that job, and in runs 50834785892 and 50847990581 it had ended the app's own process (§8.6). A 16 KB device is still needed (R5; TP-REL-02).
- **Policy text can change.** ADR-044's pages were read on 21 and 22 December 2026 and must be re-read before any upload.
- **Newer library versions** are reported by lint (R13) and were not adopted in this phase.
- **From Phase 6:** everything in its list (§8.7) still stands, because no device check, pilot or study has been run since.


### 8.7 End of Phase 6

**Status, 20 December 2026: Phase 6 is built; every required CI check passes (run 50596638915, commit `890c395`). Gate G6 is not assessed: it needs a study with intended users under ethics approval, and owner decision D5 (ethics approval and clinical partners) is open. The study protocol is ready for ethics review ([docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md), draft 0.2); nobody has been recruited, and no study has been run or simulated. Nobody has used scanning, head control, the gesture switch or Quick answers with a real face.**

**Gates G2 to G5, assessed first,** as the Phase 6 instruction (§9c) asked: no device results (D6) and no pilot data (D4) have arrived since Phase 5, so G2, G3, G4 and G5 all stay **not assessed**. Their tables in §8.1, §8.4, §8.5 and §8.6 are unchanged.

**Assumption.** The Phase 5 report asked whether to start Phase 6 now or to run the pilots and device checks first, and the reply was "Continue". It was taken to mean: build Phase 6 now, without device or pilot data. This adds no risk to anyone: the study protocol makes the pilots, the device checks, ethics approval, clinical partners and a written regulatory opinion preconditions of the first session (STUDY_PROTOCOL §1).

**What was built** (details in ARCHITECTURE §12, TEST_PLAN §3.6 and ADR-036 to ADR-043). The decisions ADR-036 to ADR-042 were written at the start of the phase and committed with the first Phase 6 code (`56fc329`); ADR-043 and the corrections listed below came from the CI runs and the end-of-phase review.

- `:core:engine` (pure): `ScanningController` (ADR-036); `HeadPointer` and `HeadCentreCapture` (ADR-037); `DriftCorrector` (ADR-038); `RestReminder` (ADR-039); `FacialGestureSwitch` and `PursuitDetector` (ADR-040); `VoiceChoice` and `SpeechChunks` (ADR-041).
- `:core:model`: the Phase 6 settings, every one off by default, so dwell with eye gaze stays the default (ADR-007); `PointerConfig` on the gaze port; a few blendshape scores on each frame, in memory only; the `SpeechOutput` port.
- `:core:ui`: scanning in the interaction host, the highlight, the Select bar and the `SWITCH` target role; `SpeakButton`.
- `:feature:settings`: Control methods (pointer, selection method and scanning step, gesture switch, drift correction, rest reminders, Quick answers); the speech switch and, on Android 13 and later, the language choice (ADR-042).
- `:feature:calibration`: head-control setup with keep-or-revert; the gesture switch's Try it screen; Quick answers; the selection test with head control.
- `:feature:keyboard` and `:feature:browser`: Speak buttons (never for password fields).
- `:app`: wiring; Space, Enter and keypad Enter as switch keys while scanning runs; the rest-reminder banner; `AndroidSpeechOutput` (in Phase 8 replaced by `SpeechSession` and `AndroidSpeechEngine`); `AppLanguage`; one `<queries>` entry, for text-to-speech engines; the generated locale configuration and `localeFilters`; Delete all data also resets the language; with head control, sizes from the eye-gaze calibration are not used (ADR-037); version 0.6.0-phase6 (versionCode 5).
- Audits: TP-PRIV-01 also checks package-visibility queries (only `TTS_SERVICE` is allowed, and it is required); TP-PRIV-05 allows text-to-speech only in the speech output, with no speech file and no speech recognition.
- Tests: TP-UNIT-12 to TP-UNIT-18 (JVM), TP-INST-10 and TP-INST-11 (emulators), and the automated part of TP-A11Y-01 with the Accessibility Test Framework (ADR-043).
- Documents: the study protocol for intended users; device procedures D-11 (Accessibility Scanner, TalkBack, large fonts, contrast), D-12 (Switch Access, Voice Access) and D-13 (the Phase 6 modes with a real face).

**Gate G6** (§4):

| Criterion | Evidence | Status |
|---|---|---|
| A study with intended users completed under ethics approval | Protocol draft 0.2 ready for ethics review; not submitted; D5 open; the pilots (D4) and device checks (D6) it requires first have not been run | **Not assessed: needs D5, then D4 and D6** |
| SUS reported, design target ≥ 70 | SUS, and its Greek version, chosen and scored as set out in STUDY_PROTOCOL §10; no data | **Not assessed** |
| No safety incident | Definitions, reporting and the pause rule in STUDY_PROTOCOL §12, and a proposed reading of "no safety incident" for the committee (§12.4); no session has taken place | **Not assessed** |
| Users who fail G3-level accuracy can complete core tasks through scanning or head pointing | Scanning and head control built; tested on emulators with synthetic samples and clicks (TP-INST-10, TP-INST-11), never with a face; core tasks CT1 to CT4 defined (STUDY_PROTOCOL §9.7) | **Not assessed** |

**The rest of the Phase 6 instruction:**

| Item | Outcome |
|---|---|
| Dwell stays the default; blinking is never the default | Every Phase 6 setting starts off (TP-UNIT-18). Closing both eyes for 0.8 s is only an opt-in gesture of the scanning switch (ADR-040) |
| Head control never presented as eye tracking | Every label says "head control"; samples carry `HEAD_POINTER` (TP-UNIT-13, TP-INST-11); eye-gaze sizes are not used with head control (ADR-037) |
| Drift correction, with its effect measured on recorded traces (TP-REPLAY-01) | Built; off by default. **Not measured**: no recorded traces exist yet. `ReplayTest` replays each trace with drift correction once traces exist; until then only synthetic traces test it |
| The language override, decided with evidence | ADR-042: in the app on Android 13 and later; the phone's language on Android 9 to 12 |
| Every control a standard, touch-operable control with a label | TP-INST-02 and TP-INST-11 labels pass; the Accessibility Test Framework found one error, fixed (ADR-043) |
| TP-A11Y-01 and TP-A11Y-02 where a device allows | No device: the automated part of TP-A11Y-01 runs in CI; the manual parts are procedures D-11 and D-12 |
| The study protocol, ready for an ethics committee; no study run, simulated or reported | Written; nothing run, simulated or reported |
| No camera image, typed text or browsing activity stored, logged or sent | TP-PRIV-05 passes. The only new stored data are the head-control centre (two angles) and the new settings (ARCHITECTURE §13.1) |
| The 16 KB browser tests stay open | Still open (below) |

**Found and fixed in Phase 6:**

1. **A compile error** (run 50331168664): a dwell toggle passed its click callback where the gaze target's role was expected (`DwellControls.kt:129`), so `:core:ui` did not compile; fixed in `bbec1ab`.
2. **Lint errors** (run 50332779334): three `RestrictedApi` reports on the key-dispatch override in `MainActivity`. The method is the public `Activity.dispatchKeyEvent`, which androidx.core's `ComponentActivity` overrides and restricts to the AndroidX libraries; the report is suppressed there, with the reason in the code (`cb5269c`).
3. **An unlabelled element** (run 50335351434, API 36 and the 16 KB emulator): the Accessibility Test Framework's first run found the empty answer display of Quick answers, which gave a screen reader nothing to read. It now reads "Chosen answer: none yet" (`da81df5`). Its other findings were low contrast of disabled controls, accepted under WCAG 2.x (ADR-043).
4. **The selection test needed an eye-gaze calibration** (found in review): a person using head control could not take it, so the study could not measure head control. It now works with head control, without the calibration-sized grid (`da81df5`).
5. **Eye-gaze key sizes used with head control** (found in review): with an eye-gaze calibration saved, the keyboard and the typing test sized their keys from it even while head control moved the pointer. They now use the smallest pitch with head control, and the typing test says why (`bd75500`).
6. **Documents that did not match the code** (found in review): ADR-036 said the paused Select bar reads Resume (it reads Paused and does nothing); ADR-040 gave the pursuit circle as 40% of the screen (it is 30% of the panel, about 5 to 7 degrees per second); ADR-039's rest rule and ADR-041's Speak buttons were inexact; ARCHITECTURE §6 said head control maps the head as Project Gameface does, although Gameface's mapping was never examined. All corrected on 20 December.
7. **CI infrastructure** (run 50594789485): Maven Central answered HTTP 429 (Too Many Requests) while Gradle resolved the build-logic plugins, so nothing was compiled, as in Phases 3 and 4 (§8.4 item 6, §8.5 item 6). Gradle's retries (about 2 minutes) were not enough. The workflow now keeps Gradle's downloads between the runs of a branch, with the restore and save steps of `actions/cache` and its documented Gradle paths (`~/.gradle/caches`, `~/.gradle/wrapper`). The build job saves them after the release build has resolved every configuration, and the emulator jobs restore them, so a run downloads only what changed (`890c395`). The cache holds Gradle's files only, no app or user data.

**CI runs in Phase 6** (workflow `.github/workflows/eyeaccess-android.yml`):

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 50331168664 | `56fc329` | Failed (build job) | Item 1: `:core:ui` did not compile; the emulator jobs were skipped. |
| 50332779334 | `bbec1ab` | Failed (build job) | Item 2: three lint errors; the JVM tests had passed. |
| 50335351434 | `cb5269c` | Failed (emulator jobs) | API 28: every test passed. API 36: one failure, the Accessibility Test Framework's error of item 3. 16 KB: the same error, and the browser tests ended by the low-memory killer (§8.6). |
| 50593305339 | `da81df5` | Cancelled by the next push | Build job passed: 399 JVM tests, no failures, 1 skipped (TP-REPLAY-01); 9 lint warnings, all about newer versions; the privacy audits, the R8 release build and 16 KB alignment passed. |
| 50594789485 | `bd75500` | Failed before compiling | Item 7: HTTP 429 from Maven Central; the emulator jobs were skipped. |
| 50596638915 | `890c395` | **Passed** (all required jobs) | Final Phase 6 run, with the cache of item 7 (saved by the build job, restored by both emulator jobs). JVM: 399 tests, no failures, 1 skipped (TP-REPLAY-01). Emulators: 175 tests, no failures, 4 skipped (the camera-frames step on both, and the two WebView 69 checks on API 28); `ControlMethodsTest` ran its 8 tests, the typing test with head control included. The Accessibility Test Framework found no error on the 14 screens it checked; its warnings were the accepted contrast of disabled controls. Lint: 9 warnings, all about newer versions. The privacy audits, R8 and 16 KB alignment passed. 16 KB emulator: `:app` 30 tests passed (1 skipped); the browser tests ended again with "Process crashed". |

**Limitations and risks carried forward:**

- **Nobody has used the Phase 6 modes with a real face.** Whether people who fail G3-level accuracy can complete the core tasks through scanning or head control is unknown until the study (R1, R3).
- **Pursuits may fail often.** At these sizes the iris moves only about 1 to 2 pixels in the camera image, close to landmark noise (ADR-040).
- **Unintended selections from the new inputs** (R18): a facial gesture made while speaking or smiling, or a natural blink counted as the eye-close gesture. All are off by default, with holds, refractory times and the Try it screen; D-13 step 3.2 counts natural blinks.
- **Drift correction is unmeasured** until recorded traces exist (TP-REPLAY-01); it stays off by default.
- **Head control:** it needs about 15 degrees of head turn each way; the centre must be set again when the posture changes; key sizes do not follow head-control accuracy, which nothing measures yet (ADR-037).
- **Scanning** still needs a pointer to be set up (a calibration or a head centre), and while it runs, Space and Enter from a hardware keyboard reach no text field or page (ADR-036).
- **Speech** depends on the phone's engine and voices; Greek offline voices may be missing; EyeAccess cannot check what the engine does with the text (ADR-041).
- **The language choice** exists only on Android 13 and later (ADR-042).
- **Automated accessibility checks** run only on the API 36 emulators and only on screens reached without a calibration; the manual checks (D-11, D-12) have not been run (R15).
- **The 16 KB page-size emulator** still ends the browser tests through its low-memory killer (§8.6; R5). In run 50596638915 `:app`'s tests passed there, the accessibility checks included, and the browser tests ended after one test.
- **The regulatory status of the study** (D7) is now a precondition of the first session, not a Phase 8 item (STUDY_PROTOCOL §1, item 3; R19).
- **Newer library versions:** lint now also reports MediaPipe Tasks Vision 1.5.0 and activity-compose 1.13.1. Version 1.3.0 of MediaPipe stays until the newer one's API, the 16 KB alignment of its native libraries and the replacement of its usage logger (ADR-020) are checked (R13).

### 8.6 End of Phase 5

**Status, 16 December 2026: Phase 5 is built; CI run 49802061438 on commit `ca16ab5` passed every check on the API 28 and API 36 emulators. Gate G5 is not assessed: the browsing pilot (TP-UX-03) and the network audit (TP-PRIV-04) have not been run. Nobody has browsed with their eyes yet.**

**Assumption.** The reply to the Phase 4 report was "Continue", without the device results and pilot data that §9b's instruction asked for first. As in Phases 2 to 4, Phase 5 was built and checked as far as CI allows, and every gate criterion that needs people, devices or a network capture is reported as not assessed.

**Correction, Phase 8:** faults of this build would have got in the way of the browsing pilot (§8.9). The phone's own keyboard could open over the page after a tap by the app (item 28), a tap could then miss its place (item 30), and checkboxes that a website draws itself were not listed (item 31). The tests had looked at whether Android's input method was active, not at what the screen showed.

**What was built** (details in TEST_PLAN §3.5, ARCHITECTURE §11 and ADR-029 to ADR-035):

- **The R7 spike** (ADR-029), run on WebView 69 and 133 before building on it: links and controls are pressed by a measured finger tap at their centre, which pages receive as trusted events; fields are focused by script and filled through `TextEntryRequester`; covered elements are left out of the lists.
- `:core:engine`: `NavigationPolicy` (https only, http addresses upgraded, nothing opens another app, no search engine; ADR-030), address parsing, the page-element parser and the script-value helpers.
- `:core:data`: bookmarks, saved only on request, https only, at most `Bookmark.MAX_BOOKMARKS`, erased by Delete all data (ADR-034); the Safe Browsing setting, off by default (ADR-032).
- `:feature:browser`: the hardened WebView (ARCHITECTURE §11: no JavaScript bridge, file or content access, mixed content, pop-ups, downloads, geolocation or web permissions; no `proceed()` on certificate errors; third-party cookies off; metrics opt-out; Media Integrity API disabled; one network security configuration); up to 4 tabs that live as long as the app process (ADR-031); the links list for the visible part of the page; selection of one of six page areas; half-page up and down; renderer-crash recovery; Clear browsing data. Page links are never gaze targets themselves.
- `:app`: the browser route; `INTERNET` added and TP-PRIV-01 updated to exactly `CAMERA`, `INTERNET` and the justified signature permission; no screenshot in the recent-apps overview from Android 13 (ADR-033); About shows the WebView version; version 0.5.0-phase5.
- Procedures: TP-PRIV-04 (D-8), TP-PRIV-07 (D-9) and the recents check (D-10) in docs/DEVICE_TESTS.md; the TP-UX-03 browsing pilot in docs/PILOT_PROTOCOL.md §7.

**Gate G5** (§4):

| Criterion | Evidence | Status |
|---|---|---|
| ≥ 8 of 10 scripted tasks completed without touch (TP-UX-03) | Pilot procedure, task sheet and analysis rule ready (docs/PILOT_PROTOCOL.md §7); the browser screen's buttons tested on two emulators (TP-INST-09); no participant data | **Not assessed: needs pilot data** |
| Zero failures in TP-SEC-01 to TP-SEC-09 | `BrowserSecurityTest`, no failures on API 28 and API 36 in run 49802061438. On API 28, two parts are skipped with a stated reason (Safe Browsing follows the device's opt-in, and the renderer runs in the app's process) and shown on API 36 | **Passed on emulators**; to be repeated on the reference device (D6) |
| TP-PRIV-01 to TP-PRIV-06 pass | 01, 02, 05: CI audits pass. 06: the keyboard canary (Phase 4) and the page canary (`BrowsingDataTest`) pass. 03: the CI part passes (Phase 2); the 10-minute device session is open (D6). 04: the network capture (D-8) has not been run | **Not assessed: TP-PRIV-04 and the device part of TP-PRIV-03 open** |

**Found and fixed in Phase 5:**

1. **Deeply nested script results** (run 48609452010): the element parser overflowed the stack on deeply nested input (`PageElementParserTest`). Nesting is now limited and such results are refused (`44ca1f4`).
2. **R7 spike on API 36** (run 48612020473): the spike's element script found nothing in two cases; fixed in the next commit (`079925c`), after which the spike passed on both emulators.
3. **Tests acting on the replaced page** (run 48714409984): reopening the same address let the test host see the old page as loaded, so taps and checks hit a page that was being replaced. The host now marks the old page, waits for the new one to finish loading and for its first frame to be drawn.
4. **A bridge object visible to pages on API 36** (run 48714409984): `window.android` existed, from WebView's Media Integrity API, which can give pages tokens that name the app. It is now disabled for every site, and the bridge test accepts only WebView's own object, empty of it.
5. **Safe Browsing on WebView 69** (run 48714409984): that WebView reports Safe Browsing off unless the device's user has opted in (Chromium `AwSettings`, tag 69.0.3497.100), whatever the app sets. The test checks what the WebView reports and asserts the on-half only where it is honoured. A source cited in DECISIONS for the test address was corrected: it is AndroidX's `WebViewClientCompatTest`, not a Chromium test.
6. **The toolbar did not respond** (run 49777990811, every emulator): an earlier fix kept the page from resizing by drawing the Area bar invisibly over the toolbar, where it caught every tap. A real user would have found Back, the address bar and Menu dead. Found by the new browser-screen test (TP-INST-09); both bars now share one size and only the visible one is placed (`e9bc801`).
7. **A redirect check timed out once on API 28** (run 49784909953): it had passed there in the run before. The wait is now 10 s, and the tab's state is logged if it fails again (`f640a24`).
8. **Two lint warnings in Phase 5 code** (run 49790821763 and the cancelled run 49797628261): the Media Integrity setting was built before its feature check (RequiresFeature), and the tab-limit message counted tabs in a plain string (PluralsCandidate). The setting is now built inside the check (`bc22084`), and the message is a plural in English and Greek.
9. **The address keyboard** (a design change, not a fault): addresses are typed on the English keyboard whatever the app language, as web addresses are; page fields follow the app language.
10. **Missed in Phase 4**: the version was not raised; it is now 0.5.0-phase5 (versionCode 4).
11. **Build plugins from one repository only** (run 49800069978): the `build-logic` build looked for the `kotlin-dsl` plugin's Kotlin library only on the Gradle Plugin Portal, which did not find it, and the build stopped before compiling. Its settings now list the Portal and Maven Central (`ca16ab5`).

**CI runs in Phase 5** (workflow `.github/workflows/eyeaccess-android.yml`):

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 48609452010 | `fdbe8e1` | Failed (build job) | Item 1: a stack overflow in `PageElementParserTest`; the emulator jobs were skipped. |
| 48612020473 | `44ca1f4` | Failed (API 28 and API 36 job) | Item 2: two R7 spike cases on API 36. The 16 KB job passed. |
| 48619815259 | `079925c` | Passed except the informational 16 KB job | The R7 spike and the browser screen; the 16 KB app tests ended when the test process crashed. |
| 48714409984 | `72212b1` | Failed (emulator jobs) | The first full security tests: 10 failures (6 on API 28, 4 on API 36), items 3 to 5. |
| 49777990811 | `c708c2f` | Failed (emulator jobs) | The 39 earlier browser tests passed on all three emulators; the 8 new screen tests failed everywhere (item 6). |
| 49784909953 | `e9bc801` | Failed (API 28 and API 36 job) | API 36: every test passed. API 28: one redirect check timed out (item 7). 16 KB: the device log showed the low-memory killer ending the test process. |
| 49790821763 | `f640a24` | Passed (all four jobs) | 350 JVM tests; 146 instrumented tests on API 28 and API 36, no failures, 4 skipped; 16 KB: app tests passed, browser tests cut short by the low-memory killer (323 kills of all processes); lint's 14 warnings included item 8. |
| 49797628261 | `bc22084` | Cancelled by the next push | Build job passed; lint showed the PluralsCandidate warning of item 8. |
| 49800069978 | `edcb65a` | Failed (build job, before compiling) | Item 11: a plugin library not found on the Gradle Plugin Portal. |
| 49802061438 | `ca16ab5` | Passed (all required jobs) | Final Phase 5 run. 350 JVM tests, no failures, 1 skipped (TP-REPLAY-01); no Kotlin compiler warnings; lint's 8 warnings are all about newer versions. Instrumented tests: 146 on API 28 and API 36, no failures, 4 skipped (`CameraSetupTest` step 3 on both; on API 28 the Safe Browsing opt-in and renderer-crash tests). Privacy audits (TP-PRIV-01 with `INTERNET`), the R8 release build and 16 KB alignment (TP-REL-02) passed. The informational 16 KB job failed: the emulator, with 2 GB of memory, ended the test process in both modules (129 low-memory kills). |

**Limitations and risks carried forward:**

- **Nobody has browsed with their eyes yet.** Whether 10 everyday tasks can be done without touch is unknown until the pilot.
- **The instrumented tests have not completed on a 16 KB page-size system.** The CI emulator has 2 GB of memory and the low-memory killer ends the test process; the app's own tests passed there once (run 49790821763), and its native libraries pass the alignment check. A 16 KB device or an emulator with more memory is needed (risk R5).
- **The network audit (TP-PRIV-04) and the transfer check (TP-PRIV-07)** need a device or an emulator with packet capture; procedures D-8 and D-9 are ready.
- Safe Browsing on Android 9 with WebView 69 depends on the device user's opt-in, not only on the app's switch.
- Forms are sent with the page's own button from the links list; the keyboard has no Enter key. Sites that submit only on Enter cannot be used yet.
- The recent-apps screenshot is stopped only from Android 13 (ADR-033); on older versions the overview can show a page.
- Manual accessibility checks (TP-A11Y-01, -02) of the browser screens, and all device checks, remain open (R15).

### 8.5 End of Phase 4

**Status, 10 December 2026: Phase 4 is built; CI run 48539056532 on commit `1db49d2` passed every check. Gate G4 is not assessed: its speed and error criterion needs the typing pilot (TP-UX-02), which has not been run. Nobody has typed with their eyes yet.**

**Assumption.** The reply to the Phase 3 report was "Continue", without the device results and pilot data that §9a's instruction asked for first. As in Phases 2 and 3, Phase 4 was built and checked as far as CI allows, and every gate criterion that needs people or devices is reported as not assessed. The keyboard sizes its keys from the calibration's recommended pitch, so a G3 fallback would change the keys' size but not this design.

**What was built** (details in TEST_PLAN §3.4, ARCHITECTURE §10.1, ADR-016 and ADR-026 to ADR-028):

- **Licence review** (ADR-016, [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md)): the FrequencyWords 2018 English and Greek lists, pinned and checked against SHA-256 at build time, shipped unmodified with attribution and filtered in memory on the device.
- `:core:engine`: the keyboard's layouts and controller (Level A, or Level B with phone-keypad groups, pages and *More*), `TextBuffer`, `GreekRules`, `Predictor`, the lexicon filter and the typing measures.
- `:core:model`: `TextEntryRequester`, `TextEntryRequest` and `TextEntryResult`, whose `toString` reveals lengths only.
- `:feature:keyboard`: the full-screen gaze keyboard (passwords masked, without suggestions, in a secure window), the practice screen and the typing test with frozen phrase sets.
- `:app`: `TextEntryCoordinator` (one request at a time, the keyboard route on top) and the Home entries; the eye-control switch's effect on the gaze root.
- `:feature:settings`: *Use eye control*, with a warning first; turning it off stops the background camera, hides the cursor and the pause button and keeps the calibration (ADR-022). The privacy text names the switch, in English and Greek.
- `docs/PILOT_PROTOCOL.md` §6: the TP-UX-02 procedure, templates and the proposed G4 rule.

**Gate G4** (§4):

| Criterion | Evidence | Status |
|---|---|---|
| ≥ 3 WPM with ≤ 5 % uncorrected errors after practice, in the pilot (TP-UX-02) | Typing test built; protocol ready (docs/PILOT_PROTOCOL.md §6), with the MSD error rate as an upper bound of the not corrected error rate (ADR-028); no participant data | **Not assessed: needs pilot data** |
| All `GreekRules` unit tests pass | `GreekRulesTest` (17 tests, TP-UNIT-06) passes in run 48539056532 | **Passed** |
| The licence review is complete | Engineering review from the projects' own files (ADR-016); the CC BY-SA 4.0 legal code and the OPUS terms could not be read here; legal confirmation D3 open | **Passed (engineering review); legal confirmation open (D3)** |
| Supporting: TP-UNIT-07, TP-PRIV-06 | `KeyboardControllerTest` (every letter in at most two selections at Level B) and the canary test pass in run 48539056532 | **Passed** |

**Found and fixed in Phase 4:**

1. **ADR numbers** (found while writing the decisions): ADR-022 to ADR-025 already existed from Phase 3. The switch is recorded as an amendment of ADR-022, the new decisions are ADR-026 to ADR-028, and a code comment that cited ADR-023 for the layouts now cites ADR-026.
2. **Citations of the text-entry measures** (found while checking sources): KSPC as a performance measure was cited to MacKenzie (2002), which defines KSPC as a characteristic of a technique, and the MSD error rate only to the 2003 paper. Corrected in `TypingMetrics`, the feasibility report and TEST_PLAN §4.1 (Soukoreff and MacKenzie, 2001; 2003). The phrase-set paper cited in `TypingPhrases` (MacKenzie and Soukoreff, 2003) was added to the reference list.
3. **Kotlin warning and lint** (run 48422214156): a needless `!!` and lint's plural warnings on counted texts. The counted texts are now plurals or put the label before the number, in English and Greek (`78c0158`).
4. **Two test faults** (run 48424847825, on every emulator; `c4ed4b8`): `ScreenDriver.awaitCondition` slept without letting Compose run, so the background camera could not start while `CameraSetupTest` step 5 waited for it; and the practice test matched *Empty*, which all four cleared fields show. The screens printed with the failures show the app behaving correctly.
5. **Data inventory** (found in review): ARCHITECTURE §13.1 named pausing as the user's control over camera frames, but pausing stops selections, not the camera. It now names the switch.
6. **Download retries, a Phase 3 fix that did not work** (run 48535903849): Maven Central again answered HTTP 429 (Too Many Requests), this time to the API 28 and API 36 emulator job, and Gradle gave up within seconds, before compiling anything. Phase 3's fix (§8.4 item 6) had set the retry settings of `NetworkOperationBackOffAndRetry`, which Gradle uses only for publishing (in its Maven and Ivy publishers). Dependency resolution reads `org.gradle.internal.repository.max.tentatives` and `org.gradle.internal.repository.initial.backoff` (`ErrorHandlingModuleComponentRepository` in Gradle 9.6.0), whose defaults allow 3 attempts with waits of 1 and 2 s before the repository is disabled for the rest of the build. `gradle.properties` now allows 7 attempts with waits from 2 to 64 s.
7. **Two Kotlin warnings missed in Phase 3** (found in the build log of run 48535903849): two needless `!!` in `FeaturesAndPointerTest`, a Phase 3 test. The final Phase 3 run (48404084466) already reported them, and §8.4 did not record them. Removed.

**CI runs in Phase 4** (workflow `.github/workflows/eyeaccess-android.yml`):

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 48416648734 | `32d9fa6` | Passed (all four jobs) | The licence review and the pure keyboard engine: 278 JVM tests, no failures, 1 skipped (TP-REPLAY-01: no traces); instrumented tests 38 on API 28 and API 36 and 14 on the 16 KB image, 3 skipped (`CameraSetupTest` step 3). |
| 48422214156 | `c879c72` | Build job passed; emulator jobs cancelled by the next push | The keyboard module: 295 JVM tests, no failures, 1 skipped; one Kotlin warning and lint plural warnings (item 3). |
| 48424060755 | `78c0158` (with `f6cb380`) | Cancelled by the next push | Nothing: cancelled during the build. |
| 48424847825 | `393d57b` | Failed (emulator jobs) | Build job passed: 296 JVM tests, no failures, 1 skipped. Instrumented: 73 tests, 2 failures on each emulator (item 4), 3 skipped. |
| 48535903849 | `c4ed4b8` | Failed (API 28 and API 36 job, before compiling) | Build job passed: 296 JVM tests, no failures, 1 skipped; lint, privacy audits and release build passed. The API 28 and API 36 job failed on HTTP 429 from Maven Central (item 6). The 16 KB job passed with the fixes of item 4: 21 tests, no failures, 1 skipped (`CameraSetupTest` step 3). |
| 48539056532 | `1db49d2` | Passed (all four jobs) | Final Phase 4 run (22 minutes; the download-retry settings of item 6 in place). 296 JVM tests, no failures, 1 skipped (TP-REPLAY-01); no Kotlin compiler warnings, and lint's 7 warnings are all about newer versions. Instrumented tests: 52 on API 28 and API 36 and 21 on the 16 KB image, no failures, 3 skipped (`CameraSetupTest` step 3 on each emulator: no front camera). Lint, the privacy audits (TP-PRIV-01 unchanged), the R8 release build and 16 KB alignment (TP-REL-02) passed. |

**Limitations and risks carried forward:**

- **Nobody has typed with their eyes yet.** Typing speed and errors by gaze are unknown until the pilot. At 3 words per minute a block of 10 phrases takes 16 to 19 minutes, so the pilot needs two sessions per language (protocol §6.3).
- The key size comes from the calibration's recommended pitch, whose sizing rule (feasibility report §2.3) the Phase 3 pilot has yet to test.
- The not corrected error rate is bounded, not measured, because the input stream is not recorded (ADR-028); corrected errors appear only as a count of corrections. The phrase sets are EyeAccess's own, so comparisons with published results are loose.
- The Greek groups take the alphabet in threes; they were not checked against a published Greek keypad standard. ETSI ES 202 130, on letter assignments to the 12-key telephone keypad, could not be read from this session (ADR-026).
- The system's recents-screen snapshot can show typed text other than passwords; it is outside the app's storage and not covered by TP-PRIV-06. Phase 5 decides whether to stop it (`Activity.setRecentsScreenshotEnabled`, API level 33 and later).
- The word lists' licence conditions are met as far as the projects' own files state them; the CC BY-SA 4.0 legal code and the OPUS terms could not be read here, and the legal confirmation (D3) is open.
- Once eye control is off, a gaze-only user needs someone to turn it on again; the warning says so.
- Manual accessibility checks (TP-A11Y-01, -02) of the keyboard screens, and all device checks, remain open (R15). The first real callers of `TextEntryRequester` arrive in Phase 5.

### 8.4 End of Phase 3

**Status, 9 December 2026: Phase 3 is built; CI run 48404084466 on commit `65adde6` passed every check. Gate G3 is not assessed: both of its criteria need pilot data, and the pilot (D4) has not been run. Gate G2's device criteria are also still open (D6), so the camera pipeline's speed on real phones is unmeasured.**

**Correction, Phase 8:** in this build, and in every other before version 0.8.1-phase8, no calibration could finish (§8.9, item 24). The pilot could not have begun. The calculation had been tested, and the screen's first page, but not the way from one to the other. And before version 0.8.2-phase8, whoever paused with the eyes could not resume with them (item 27).

**What was built** (details in TEST_PLAN §3.3 and ADR-021 to ADR-025):

- `:core:engine`: iris features and head pose from Face Landmarker output; the ridge gaze model chosen by leave-one-target-out cross-validation; output correction for quick recalibration; I-DT; validation metrics in cm and degrees; the sizing rule; blink gate; the filtered, clamped pointer; target sequencing; `AdaptiveGrid`; MAD trimming; `FaceGazeTracker` (the gaze port, placed here rather than in `:core:tracking` so that it is tested on the JVM; ARCHITECTURE §7).
- `:core:data`: versioned calibration profiles, parameters only, one per display rotation, cleared by delete-all.
- `:core:tracking`: the analysis-only background session (`GazeCameraSession`).
- `:feature:calibration`: the positioning check (with the camera permission request when needed), 9-point calibration, 12-point validation, the accuracy report, 5-point quick recalibration, an accuracy check that re-validates the saved profile without changing it (for TP-ACC-04 and -05); the TP-UX-01 selection test.
- `:app` and `:core:ui`: the gaze root (window geometry, profile activation, gaze cursor, pause and resume) and screens with a fixed Back header and gaze scroll buttons.
- `docs/PILOT_PROTOCOL.md`: the D4 pilot protocol with procedures and result templates.

**Gate G3** (§4):

| Criterion | Evidence | Status |
|---|---|---|
| Pilot: n ≥ 10, mounted phone, 30–40 cm, good light | Protocol ready (docs/PILOT_PROTOCOL.md); participants not recruited | **Not assessed** |
| (i) ≥ 90 % correct on 3 × 6 with the cursor visible, for ≥ 70 % of participants (TP-UX-01) | Selection test built; no participant data | **Not assessed: needs pilot data** |
| (ii) Median validation error ≤ 1.5 cm and RMS precision ≤ 0.5 cm, for ≥ 70 % of participants (TP-ACC-01 to -03) | Calibration, validation and report built; metric code tested on hand-computed fixtures (TP-UNIT-11); no participant data | **Not assessed: needs pilot data** |
| Supporting: TP-UNIT-02, -03, -11 | `GazeModelFitterTest` (TP-UNIT-02), `FixationDetectorTest` (TP-UNIT-03) and `ValidationMetricsTest` (TP-UNIT-11) pass in run 48404084466, with the rest of the 109 `:core:engine` tests (1 skipped: TP-REPLAY-01, no traces) | **Passed** |
| Supporting: TP-REPLAY-01 | Harness and trace format built; no traces from team members yet | **Skipped (no traces)** |

**Found and fixed in Phase 3:**

1. **Compile error** (run 48380569293): a duplicate `BuildConfig` import in `AppNavigation.kt` ("conflicting import"). Removed (`7019b75`).
2. **Navigation tests and the fixed header** (found in review against the AndroidX `ui-test` source): `performScrollTo()` fails on a node with no scrolling parent, and Back and the heading now sit in a fixed header outside the scrolling content. The tests scroll only nodes inside scrolling content (`7019b75`).
3. **Found in self-review after the build passed** (`8b92439`):
   - The pause button was drawn outside the interaction host, so it could be touched but not selected by gaze, contrary to ADR-023. It now sits inside the host, like every other target.
   - A calibration target threw an exception if frame time went backwards (for example with a new clock after a camera restart). It now starts that target again.
   - The gaze tracker now accepts the first frame of a new camera session whatever its time.
4. **Pilot protocol gap** (`00a41e2`): TP-ACC-04 and TP-ACC-05 measure a saved calibration at other distances and later times, but the only way to validate was to calibrate again, which replaces the model being measured. The accuracy check now re-validates the saved profile and changes nothing. A stale note in the protocol, which said the selection test was not built, was removed.
5. **Calibration flow gaps** (found in review against ARCHITECTURE §8; `65b90cd`): the calibration screen had no positioning check before the targets, and no camera-permission check, so without the permission its first target waited for ever. The intro now shows the permission request or the positioning panel of Camera setup. Because the preview's camera session hands over to the background session when the targets appear, targets now use only frames analysed after they appear; otherwise the restart would have cost the first target (in the accuracy check, one of the twelve). A run also stops with a message after 10 s without a frame.
6. **CI infrastructure** (run 48384114860): Maven Central answered HTTP 429 (Too Many Requests) to the runner while Gradle resolved the build-logic plugins, so nothing was compiled. Gradle 9.6.0 treats 429 as transient but by default makes only 3 attempts from 1 s (`NetworkingIssueVerifier` and `NetworkOperationBackOffAndRetry` in its source). `gradle.properties` now allows 6 attempts from 2 s, doubling (`00a41e2`). *Corrected in Phase 4 (§8.5 item 6): those settings apply only to publishing; dependency resolution reads other settings.*
7. **Outdated privacy and status texts** (found in self-review; `ed0f24a`): the privacy screen still said that the camera runs only on Camera setup, and the onboarding, About, camera-permission and Camera setup texts still described Phase 2 ("eye control does not work yet"). They now say when the camera runs (Camera setup, calibration, and every screen while a profile fits and the app is visible, including while eye control is paused), what is stored, and that no in-app switch yet turns the camera off while keeping the calibration. They claim neither measured accuracy nor completed TalkBack, Switch Access or Voice Access testing. The delete-all confirmation now says that calibrations are deleted too, as `LocalDataEraser` does. English and Greek were changed together, and the Greek texts now use one name for eye control.
8. **Two source citations in engine comments** (found while checking this report's sources; `65adde6`): `Features.kt` cited `face_mesh.md` as part of MediaPipe v1.3.0, but that legacy page was last published at v0.10.14; and `GazePointer.kt` named only the graph that switches MediaPipe's 1€ smoothing on, not `face_landmarks_detector_graph.cc`, which configures it. Comments only; the claims themselves were confirmed in those files.

**CI runs in Phase 3** (workflow `.github/workflows/eyeaccess-android.yml`):

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 48378704895 | `6f5e83f` | Build job passed; emulator jobs cancelled by the next push | The calibration engine: build, unit tests, lint, privacy audits and release build passed. |
| 48380569293 | `a7e6e95` | Failed | Compile error (item 1). |
| 48381832499 | `7019b75` | Build job passed; emulator jobs cancelled by the next push | 186 unit tests, no failures, 1 skipped (TP-REPLAY-01: no traces); lint, privacy audits (TP-PRIV-01 unchanged) and release build passed. |
| 48383273547 | `f8a0f84` | Cancelled by the next push | Nothing. |
| 48384114860 | `8b92439` | Failed before compiling | HTTP 429 from Maven Central (item 6). |
| 48385319955 | `00a41e2` | Cancelled by the next push | The build job had passed the build, unit tests, lint and privacy audits; the retry settings were in place. |
| 48386492761 | `65b90cd` | Cancelled by the next push | Nothing: cancelled during the build. |
| 48386808257 | `29e85ad` | Passed (all four jobs) | 187 JVM tests, no failures, 1 skipped (TP-REPLAY-01: no traces). Instrumented tests: 38 on API 28 and API 36 and 14 on the 16 KB image, no failures, 3 skipped (`CameraSetupTest` step 3 on each emulator: no front camera). Lint, privacy audits (TP-PRIV-01 unchanged) and release build passed. |
| 48403257257 | `ed0f24a` | Cancelled by the next push | Nothing: cancelled during the build. |
| 48404084466 | `65adde6` | Passed (all four jobs) | Final Phase 3 run (19 minutes). 187 JVM tests, no failures, 1 skipped (TP-REPLAY-01: no traces). Instrumented tests: 38 on API 28 and API 36 and 14 on the 16 KB image, no failures, 3 skipped (`CameraSetupTest` step 3 on each emulator: no front camera). Lint, privacy audits (TP-PRIV-01 unchanged), the R8 release build and 16 KB alignment (TP-REL-02) passed. |

**Limitations and risks carried forward:**

- **No gaze has been measured on a real face.** Every gaze test uses synthetic inputs; the emulator camera shows no face, and the app never simulates gaze. Whether front-camera gaze reaches G3 is unknown until the pilot.
- The pixel-to-centimetre conversion trusts the density the device reports (with a sanity check); the protocol asks for a ruler check per device.
- Head-pose terms are only weakly determined by a still calibration (ADR-021); TP-ACC-04 measures the effect of head movement.
- Gaze scrolling uses fixed buttons in every orientation; a landscape side rail is not built.
- If the device turns to an orientation that has no profile, gaze control switches off until someone calibrates in that orientation; nothing prompts for it yet (ARCHITECTURE §15 failure table). Mounted use should lock the screen rotation.
- The calibration and selection screens have no instrumented tests with gaze. On the emulators, `CameraSetupTest` step 4 covers only the calibration intro (positioning check, Start, the camera stopping after Back); the targets, the report and the selection test are not exercised there.
- **No in-app switch turns the camera off while keeping the calibration.** While a profile fits the screen, the camera runs whenever EyeAccess is visible, including while eye control is paused (ADR-022, ADR-023). The privacy screen says so; until the switch exists, camera access can be turned off in Android's settings. The Phase 4 instruction (§9a) added the switch, which Phase 4 built (§8.5).
- Manual accessibility checks (TP-A11Y-01, -02) and all device checks remain open (R15).

### 8.1 End of Phase 2

**Status, 9 December 2026: Phase 2 is built and every CI check passes (run 48288739609, commit `278ba9b`). Gate G2 has not passed: four of its six criteria need measurements on physical devices, and no device has been used (D6).** Each criterion and its evidence is in the Gate G2 table below. The device procedures are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md).

**Assumption.** The Phase 2 instruction asked for benchmarks on physical devices, but none was supplied. Phase 2 was therefore built and checked as far as CI allows: the build, the JVM tests, the privacy audits, the release build, the 16 KB checks, and instrumented tests on three emulators. CameraX found no front camera on any of the emulators, so no camera frame reached the face model in CI.

**Completed:**

- **`:core:tracking` (new):**
  - `CameraFaceTracker` (the `FaceTracker` port): CameraX 1.7.0 preview and RGBA analysis at about 640×480 with keep-only-latest; MediaPipe Face Landmarker 1.3.0 in live-stream mode; the GPU with a CPU fallback; thermal frame pacing; frame statistics. Results become `TrackedFrame`s that hold numbers only.
  - `TrackingCameraView`, which runs the tracker only while the Camera setup screen is shown and the app is visible. The session's lifecycle is bounded by both the screen's and the activity's (`BoundedLifecycleOwner`), and the session runs on `Dispatchers.Main` (item 2 below).
  - The face model is downloaded at build time and checked against a pinned SHA-256; it is not kept in the repository. MediaPipe's usage logger is replaced by its own no-op logger, and the data-transport and LiteRT-LM libraries are excluded (ADR-020).
- **`:core:engine`:** `OneEuroFilter2D` (TP-UNIT-01), `TrackingQualityMonitor`, frame pacing, the delegate fallback and the `PositioningAssessor`, with 40 new unit tests (71 in the module).
- **`:feature:calibration` (new, one phase early):** `CameraSetupScreen` with the permission flow (not asked, refused, blocked) and the helper card, camera errors with explanations, the positioning guide (distance, centring, roll, light) and the tester panel, in English and Greek.
- **Tests:** 144 JVM tests (73 new). On emulators: `CameraSetupTest` (3) and `FaceModelTest` (5), with the Phase 1 instrumented tests, on API 28, API 36 and an API 36 image with 16 KB pages.
- **CI:** the `facts` job; a required R8 release build; TP-REL-02 on both APKs; the 16 KB emulator job; TP-PRIV-01 now requires `CAMERA` and allows no other permission except the signature-level one that AndroidX Core declares (justified in Phase 1); TP-PRIV-05 confines camera, MediaPipe and image code to `:core:tracking`.
- **Device procedures:** [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md), D-1 to D-7, with a results template.

**Found and fixed in Phase 2.** Items 1 to 3 were shown by failing CI runs, and the fix was confirmed by a later run.

1. **Release build (R8).** Run 48276495565 failed: two MediaPipe framework methods name protocol-buffer classes that no MediaPipe 1.3.0 artifact contains. `:core:tracking` now ships the two `-dontwarn` rules that R8 generated (`fb322a3`; ADR-006). MediaPipe's task runner calls neither method.
2. **The camera session did not stop in the instrumented tests.** In runs 48278004338 and 48283941115, on all three emulators, the tracker had not stopped 10 s after the app went to the background (TP-INST-05), nor after 60 s. Its status stayed "starting", no diagnostics were published, and the main thread and CameraX's threads were idle.
   - **Cause.** The session ran on the composition's own dispatcher. Under the Compose v2 test APIs that dispatcher is a `StandardTestDispatcher`, whose queued work runs only when the test advances its virtual clock (Compose guide "Migrate to v2 testing APIs"), and this test waits in real time. The session therefore stopped at its first suspension point, waiting for CameraX to start, and its cancellation never ran. In step 3 the session did reach "no front camera", because CameraX had already started in the same process and the session could run to that point without suspending.
   - **First attempt** (`08b30ee`). This bounded the camera's lifecycle by the activity's as well as the screen's, before the cause was known. It did not fix the failure (run 48283941115). It is kept as an explicit statement of the rule, with 4 unit tests (ARCHITECTURE §3.4).
   - **Fix** (`278ba9b`). The session runs on `Dispatchers.Main` inside the screen's effect. It is real-time work driven by CameraX, and in the app both dispatchers use the main thread.
   - **Result** (run 48288739609): step 2 passes on all three emulators. The tracker stopped 383 ms (API 28), 103 ms (API 36) and 177 ms (16 KB pages) after the app went to the background, and it had stopped by the first check after the user left the screen.
   - **Limit.** On the emulators the session stops from the "no front camera" state, because no frames arrive. A stop while frames are being analysed has not been tested; D-2 covers it on a device.
3. **Lint.** A tester string started with a number before a plural noun (`PluralsCandidate`, run 48278004338). It is reworded in English and Greek (`06df20f`).
4. **Found in review before the first Phase 2 build:**
   - a smart cast across modules, which Kotlin does not allow;
   - a wrong test-plan ID;
   - the wording of the "blocked" permission state;
   - Greek grammar in several strings;
   - the model download is now one task per build variant;
   - the root `.gitignore` ignored the build-logic package directory, so the package was renamed `eyeaccess.buildlogic`.
5. **Documentation.** Three privacy comments cited ARCHITECTURE §12 instead of §13.1, and two comments cited the face model card in a form that did not match the reference list. The claim that the model's address is the one the Face Landmarker guide links could not be re-checked (`ai.google.dev` is not reachable from the session); ARCHITECTURE §17 now states only what Google's model storage shows.

**Gate G2** (§4). CI evidence is from run 48288739609 (commit `278ba9b`) unless a row says otherwise.

| Criterion | Evidence | Status |
|---|---|---|
| Landmarks in ≥ 95 % of frames, in lab conditions (TP-PERF-01) | Needs a device and a person: D-5 | **Not assessed** |
| ≥ 20 fps median on the reference mid-range device | Needs the reference device: D-5 | **Not assessed** |
| Latency ≤ 70 ms median and ≤ 120 ms p95 | Needs a device: D-5. Phase 2 measures from analyzer entry to the face result | **Not assessed** |
| 30-minute soak: no crash; thermal outcome recorded (TP-PERF-03) | Needs a device: D-6 | **Not assessed** |
| 16 KB check passes (TP-REL-02) | **APK:** `zipalign -c -P 16 -v 4` and `check_16kb_alignment.py` pass for the debug and release APKs: all 20 native libraries are stored uncompressed at 16 KB-aligned offsets, with 2^14 LOAD alignment and RELRO ending on a 16 KB boundary or with its segment. **Runtime:** every instrumented app test passes on the API 36 emulator with 16 KB pages (13 tests; step 3 skipped, no front camera). The native libraries load there, and the face model runs on the CPU (`FaceModelTest`). No camera frame was analysed on it. | **Met for the APK.** Runtime shown without camera frames |
| Zero image files written (TP-PRIV-03) | **CI:** after a 20 s session, `CameraSetupTest` step 2 scanned the app's storage on all three emulators and found no image file and no frame-sized file (2 to 7 files scanned). No frame reached the app on the emulators, so this does not replace the 10-minute device session (D-7) | **Partly shown** (no frames in CI; D-7 outstanding) |

**CI runs in Phase 2** (workflow `.github/workflows/eyeaccess-android.yml`; runs cancelled because a newer push replaced them are left out: 48242140553, 48242741073, 48283522207 and 48283551738).

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 48243383591 | `977fe17` | Passed | Before the camera code: the `facts` job read the MediaPipe 1.3.0 and CameraX 1.7.0 artifacts (ABIs, 16 KB alignment, R8 rules, manifests, the data-transport dependency, class signatures). The Phase 1 build and tests still passed. |
| 48276495565 | `339ec48` | Failed | The Phase 2 code. The Gate command and the JVM tests passed; the R8 release build failed on two absent proto classes (item 1). The emulator jobs did not run. |
| 48278004338 | `fb322a3` | Build passed; emulator jobs failed | Release build and TP-REL-02 passed. On each emulator 11 of 13 app tests passed, `CameraSetupTest` step 3 was skipped (no front camera) and step 2 failed: the tracker did not stop in the background (item 2). The GPU delegate failed on every emulator and the CPU fallback worked. |
| 48283941115 | `a02c4f0` | Build passed; emulator jobs failed | The lifecycle bound (`08b30ee`) did not fix step 2. The new diagnostics showed an idle main thread, the activity in CREATED, and the status still "starting" after 60 s. CameraX logged the missing front camera and retried its start-up check. These results led to the cause (item 2). |
| 48288739609 | `278ba9b` | Passed (all four jobs) | The dispatcher fix (item 2). Every instrumented test passed on API 28, API 36 and the 16 KB emulator: 13 app tests on each, with step 3 skipped for want of a front camera, and the 5 `:core:ui` tests on API 28 and API 36. The background stop took 103 to 383 ms. The build, 144 JVM tests, lint, the privacy audits, the release build and TP-REL-02 also passed. |

**Limitations and outstanding items:**

- **No physical device has been used** (D6). Gate G2's performance, soak and landmark criteria, the manual permission and camera-indicator checks (D-1, D-2), the 10-minute TP-PRIV-03 session and a release APK on a device (TP-REL-03) are all outstanding.
- **CI emulators have no front camera that CameraX accepts.** On all three emulators the tracker reports "no front camera".
  - The camera log shows why on the two API 36 emulators. Their camera service lists one back camera, although the package manager reports a front camera.
  - CameraX's start-up check therefore fails and retries. In the AndroidX source, the default retry policy gives up after 6 s and starts with the cameras it found. In run 48288739609 the API 36 logs show it retrying about every 0.55 s for at least 5.9 s, where the 150-line excerpt ends. By the end of the 20 s session the tracker reported "no front camera" on all three emulators.
  - The camera path (frames, face results, preview) has therefore never run in CI, and `CameraSetupTest` step 3 is skipped with that reason.
- **GPU delegate:** it failed with a `MediaPipeException` on all three emulators, and the CPU fallback worked. Emulators say nothing about a phone's GPU, so the default delegate for devices is decided by D-5 (ADR-006).
- **APK size:** about 123 MB debug and 82 MB release, mostly MediaPipe's native libraries for four ABIs (R17). An App Bundle or ABI splits are planned for Phase 8.
- **The Face Landmarker guide was not re-read** in Phase 2 (`ai.google.dev` is not reachable from the session). The model file and its hash are verified; its three model cards give the Apache License 2.0.
- **No gaze yet.** Phase 2 produces face observations only; there is no pointer and no dwell selection by gaze until Phase 3.
- **CI reports expire** 14 days after each run, as in Phase 1.

**Next step:** run [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) on at least the reference device and record the results; then assess Gate G2 and start Phase 3 with the instruction in §9.

### 8.2 End of Phase 1

**Status, 9 December 2026: Phase 1 is complete and Gate G1 has passed.** CI run [48230691601](https://github.com/xman70/how-find-your-repository/actions/runs/48230691601), on commit `bba4c28`, succeeded in both of its jobs:

- the build job: the Gate G1 command, the JVM tests, lint, the privacy audits and the release build;
- the emulator job: the instrumented tests on API 28 and API 36.

**Completed:**

- **Project:** a Gradle multi-module project under `eyeaccess/` with the six Phase 1 modules.
  - AGP 9.5.3, Gradle 9.6.0, Kotlin 2.4.21 (built-in Kotlin) and JDK 17.
  - compileSdk 37.1, targetSdk 36, minSdk 28 (ADR-004, ADR-005).
- **`:core:engine`:** the dwell engine, with 31 unit tests. They include the 10,000-sequence invariant test (TP-UNIT-04).
- **`:core:data`:** DataStore settings with a versioned JSON codec, recovery from a corrupted file, and delete-all (the settings part of TP-UNIT-10).
- **`:core:ui`, `:feature:settings`, `:app`:**
  - the design system and the gaze-aware controls;
  - the onboarding, home, settings, privacy and about screens, in English and Greek.
  - There is no gaze source. The UI says that eye tracking is not available yet.
- **Instrumented tests:** `AppNavigationTest` (5 tests) and `GazeTargetOnDeviceTest` (5 tests) on Gradle-managed Pixel 2 emulators, API 28 (x86) and API 36 (x86_64).
- **CI:** the GitHub Actions workflow (ADR-017; option A, by assumption) and the privacy audits TP-PRIV-01, TP-PRIV-02 and TP-PRIV-05.

**Found and fixed in Phase 1.** Each problem was shown by a failing CI run, and the fix was confirmed by a later run.

1. **Compile SDK.** Compose UI 1.13.1 requires compileSdk 37.1 (the AAR metadata check, run 48194877390). The project compiles against API 37.1 from `6be7c7e`; targetSdk stays 36 (ADR-004).
2. **Library manifest entries.** TP-PRIV-01 flagged two entries added by libraries: a signature-level permission from AndroidX Core and ProfileInstaller's exported receiver, which is protected by the `DUMP` permission. Both were reviewed and are justified in `config/manifest-audit.json` (`bcac84e`).
3. **Emulator licence.** The runner had not accepted the licence for the API 28 system image. The workflow now installs that image and accepts its licence (`47bb3a7`; ADR-017).
4. **Off-screen checks.** Two tests checked nodes that existed but were scrolled out of view, because a screen keeps its scroll position. The checks now scroll the node into view (`47bb3a7`). This exposed a design issue for gaze users (ARCHITECTURE §12), which is now in the Phase 3 scope.
5. **A real app bug: stale settings on an open screen.** After "Longer" was pressed, the open Settings screen still showed "1.0 seconds" ten seconds later (run 48228211826, on both devices).
   - **Probable cause:** the Navigation 3 entry content used the settings value captured when the entry was built.
   - **Fix** (`bba4c28`): the content now reads the current value through `rememberUpdatedState` (ADR-019).
   - **Test:** it now checks storage and display separately. It first waits for 1.1 s to be stored, then for the screen to show it, and both checks pass on both devices.
   - **Limit:** the cause is inferred from this behaviour; the Navigation 3 documentation does not state it.

**Gate G1** (§4). All evidence is from run 48230691601 (commit `bba4c28`).

| Criterion | Evidence | Status |
|---|---|---|
| `./gradlew assembleDebug testDebugUnitTest lintDebug` succeeds, with the log | Build job 148053458759 ran `./gradlew --stacktrace --continue assembleDebug testDebugUnitTest lintDebug :core:model:test :core:engine:test`: `BUILD SUCCESSFUL in 3m 11s`, 216 tasks. 71 JVM tests, 0 failures. Lint: 0 errors, 7 warnings about newer versions. `assembleRelease` also succeeded (`BUILD SUCCESSFUL in 1m 46s`). The log is the job log; key lines are quoted here | **Met** |
| The app launches on API 28 and API 36 emulators | Emulator job 148055747211: Gradle-managed Pixel 2 devices with Google APIs system images, API 28 (x86) and API 36 (x86_64). Every `AppNavigationTest` test launches `MainActivity`. 5 of 5 pass on each device (`BUILD SUCCESSFUL in 5m 52s` and `in 5m 8s`) | **Met** |
| Navigation and both back routes (gesture and on-screen) work | `onboardingLeadsToHomeAndBothBackRoutesWork` and `backStackSurvivesActivityRecreation` pass on both devices. The on-screen Back target is clicked. The system Back is sent with `Espresso.pressBack()`, the event a back gesture ends in. The predictive-back animation is not driven by the test (see the limitations) | **Met** |
| Engine invariant tests pass (TP-UNIT-04) | All 31 engine tests pass, including the 10,000-sequence invariant test | **Met** |
| The merged manifest requests no runtime, network or special permissions (TP-PRIV-01) | The audit passes. The only permission is a signature-level one that AndroidX Core 1.19.0 declares and requests, justified in `config/manifest-audit.json` | **Met** |

**CI runs** (workflow `.github/workflows/eyeaccess-android.yml`). Commits whose message contains `[skip ci]` change only documents and did not start a run.

| Run | Commit | Result | What it showed |
|---|---|---|---|
| 48194877390 | `2b656ba` | Failed | Compose 1.13.1 requires compileSdk 37.1 (AAR metadata check). TP-PRIV-01 flagged two library manifest entries. |
| 48195824680 | `6be7c7e` | Failed | The Gate G1 command passed with compileSdk 37.1. TP-PRIV-01 still flagged the two entries. |
| 48197126047 | `bcac84e` | Build job passed; emulator job failed | API 28: system-image licence not accepted. API 36: two navigation checks on off-screen nodes. The `:core:ui` device tests did not run, because the build stopped at the first failure. |
| 48228211826 | `47bb3a7` | Build job passed; emulator job failed | API 28 started. 18 tests ran and 16 passed. On both devices the open Settings screen kept showing the old dwell time (item 5 above). |
| 48230691601 | `bba4c28` | **Passed** | 71 JVM tests and 20 instrumented tests (5 in `:app` and 5 in `:core:ui` on each device), 0 failures. Lint and the three privacy audits pass. |

**Limitations and outstanding items:**

- **Not run:**
  - TP-A11Y-01 and TP-A11Y-02 (Accessibility Scanner, TalkBack, Switch Access, Voice Access, 200 % font scale) need a device and a person;
  - the manual process-death check of TP-INST-03;
  - a real back swipe on a device. The tests send the system Back event but do not perform the gesture or its predictive-back animation.
- **No physical device yet** (D6). Phase 2 cannot pass Gate G2 without one.
- **Scrolling for gaze users.** App screens scroll as a whole, and the Back target can scroll out of view (ARCHITECTURE §12). This is now in the Phase 3 scope.
- **Licence accepted for the owner.** The workflow accepts the Android Software Development Kit License Agreement for one system image (ADR-017). The licence text is printed in the job log. The owner can remove the step, but then the API 28 emulator tests cannot run.
- **Toolchain items:**
  - kotlinx-serialization stays at 1.9.0 until the move to Kotlin 2.5 (ARCHITECTURE §17);
  - the `actions/*@v4` steps warn that Node.js 20 is deprecated (R14);
  - regenerating the Gradle wrapper JAR is optional (ARCHITECTURE §16);
  - the API 28 test emulator is 32-bit x86. Phase 2 must check which ABIs MediaPipe ships (ARCHITECTURE §18).
- **TP-PRIV-07** (cross-platform transfer) is due before bookmarks are stored (Phase 5).
- **CI reports expire.** GitHub deletes run 48230691601's uploaded reports (`eyeaccess-build-reports` and `eyeaccess-instrumented-reports`) on 23 December 2026, because the workflow keeps them for 14 days. Download them before then to keep them. The job logs are kept separately, under the repository's log retention setting.

**Next step (at the time):** start Phase 2, which needs at least one physical device (D6). Phase 2 is now built; its checkpoint is §8.1.

### 8.3 End of Phase 0

**Completed:**

- **Feasibility verdict:** feasible with significant constraints.
  - Planning accuracy is about 1–2.5 cm.
  - Dwell is the default selection method, with accuracy-adaptive large targets.
  - The MVP works inside the app only.
  - Gate G3 is the go/no-go point.
- **Architecture:** 10 MVP modules, rules R-1 to R-6, interfaces, pipeline, browser hardening and privacy architecture.
- **Decisions:** ADR-001 to ADR-019.
- **Plan:** gates G1–G8, register R1–R12, owner decisions D1–D7.
- **Test plan:** IDs TP-*, device matrix and release checklist.

**Key findings to carry forward:**

- **MediaPipe** `tasks-vision` 1.3.0 requires minSdk 28.
  - Live-stream mode uses flow limiting.
  - Timestamps must be monotonically increasing.
  - Regions of interest are not supported.
  - 16 KB alignment is unverified.
- **Android 16 (target 36):** edge-to-edge and predictive back are mandatory, and orientation locks are ignored on large screens.
- **Android Camera Switches** cannot run at the same time as EyeAccess, which needs its own scanning mode.
- **The latest Android-specific evidence** (Drăgoi et al., 2026) is much worse than the best-case Google study. Plan conservatively.

**Outstanding:**

- D1–D7.
- The Phase 2 "to verify" APIs.
- Primary reading of the Play policies before Phases 7–8.

**Next step (at the time):** Phase 1 (Foundation). Phase 1 is now complete (§8.2).

## 9. Exact instruction to finish Gate G8

All phases of the brief (0 to 8) have now been worked through. **What is missing now is above all evidence and decisions that only the owner can supply.** The first phone may still find faults of the code: the two that had stopped eye control altogether were found only in Phase 8 (§8.9, items 1 and 24), and only with emulators. So the most useful next step is one phone: D-15 shows whether eye control works at all on real hardware, supplies part of what Gates G2 and G8 need, and comes before any tester is invited. Before sending the message below, if you can:

1. Run D-15 in docs/DEVICE_TESTS.md on at least one phone. It includes D-1, D-2, D-5, D-11 and D-12.
2. Make the decisions in docs/RELEASE_GUIDE.md §2: licence, application ID and name (D2), word lists (D3), regulatory and legal advice (D7), developer account, name, contact and policy address (D8).
3. For Gates G2 to G6: the other device procedures (D6), the pilots in docs/PILOT_PROTOCOL.md (D4), and the ethics application with docs/STUDY_PROTOCOL.md (D5).

Then replace the square brackets, writing "none yet" or "not decided" where that is the case, and send:

> Here are my phone results [paste one results block per phone from docs/DEVICE_TESTS.md §6, or "none yet"], my pilot results for gaze, typing and browsing [paste the TP-ACC, TP-UX-01, TP-UX-02 and TP-UX-03 tables, or "none yet"], with pseudonymous IDs only, and the status of ethics approval and clinical partners [approved / applied / not started]. My decisions: code licence [Apache-2.0 / another / not decided], application ID [ID / not decided], the app's name [name / not decided], word lists [confirmed / requested / not started], regulatory and legal advice [summary / requested / not started], developer name [name / not decided], contact address for privacy questions [address / not decided], web address of the privacy policy [address / not decided], Google Play developer account [none yet / personal, created on DATE / organisation], pre-launch report [paste / none yet]. First assess whatever these results allow of Gates G2 to G6 in `eyeaccess/PROJECT_PLAN.md` §4, and record the outcome in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md; if a gate fails, apply its fallback exactly as written there and stop with a report. Otherwise **finish Gate G8** for EyeAccess (PROJECT_PLAN §4 and §8.9; TEST_PLAN §10) on the working branch, in this order: (1) read the Google Play pages of ADR-044 and docs/RELEASE_GUIDE.md again and record any change, quoted with its source and date; (2) put my decisions into `config/publisher.json`, the app, the store texts, the policy pages and a licence file, in English and Greek, and leave what I have not decided marked as open; (3) fix what the phone checks and the pre-launch report found, with a test for each fault where one is possible, and tell me which checks to repeat on the phone; (4) update the store listing with the phones on which the app was tested and what works there; (5) set the version for the first upload, and let `release_readiness.py --strict` and the whole of CI pass on exactly the build that I will sign; (6) update TEST_PLAN §10 item by item with the evidence, and tell me what is still missing before a closed test. Do not create accounts, sign with a real key, upload or publish anything, and never ask me to paste a key or a password into the chat or the repository. Both system-wide spikes stay out of every release build (Gate G7). Every ADR-015 rule stands: no camera image, typed text or browsing activity is stored, logged or sent, and nothing is collected for analytics. Do not describe the app as ready for people with disabilities, and do not call Gate G8 passed unless every item of the checklist is met and I have signed off. At the end, report the objective, files, implementation, build commands and output, test results, limitations and the status of each gate; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push.

## 9e. Instruction proposed for Phase 8 (kept for the record)

Phase 8 prepares a release candidate and a closed test (§3, Phase 8; Gate G8). Several of its items need decisions and accounts that only the owner has. **A release candidate is not evidence that EyeAccess works for anyone.** Gates G2 to G6 still wait for devices, pilots and the study, so the most useful next step is still the device checks and the pilots, and the app must not be described as ready for people with disabilities before they pass. Before sending the message below, if you can:

1. Run the device procedures in docs/DEVICE_TESTS.md, D-1 to D-14, on at least the reference device (D6). Gate G8 needs the whole device matrix.
2. Run the pilots in docs/PILOT_PROTOCOL.md with consenting adults (D4), and submit the ethics application with docs/STUDY_PROTOCOL.md (D5).
3. Decide the code licence and the app's permanent application ID and name, after a trademark and store-name check (D2; ADR-018).
4. Ask for the legal confirmation of the word-list licences (D3) and for regulatory advice on the release (D7).
5. Open a Google Play developer account, and decide who keeps the signing key, who the testers are and where the privacy policy will be published (D8).

Then replace the square brackets, writing "none yet" or "not decided" where that is the case, and send:

> Here are my device results [paste one results block per device from D-1 to D-14, or "none yet"], my pilot results for gaze, typing and browsing [paste the TP-ACC, TP-UX-01, TP-UX-02 and TP-UX-03 tables, or "none yet"], with pseudonymous IDs only, the status of ethics approval and clinical partners [approved / applied / not started], my decision on the code licence [Apache-2.0 / another / not decided], on the application ID and the app's name [your choice / not decided], the legal confirmation of the word lists [received / requested / not started], the regulatory advice for the release [received / requested / not started], my Google Play developer account [none yet / personal, created on DATE / organisation] and the address where the privacy policy will be published [address / not decided]. First assess whatever these results allow of Gates G2 to G6 in `eyeaccess/PROJECT_PLAN.md` §4, and record the outcome in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md; if a gate fails, apply its fallback exactly as written there and stop with a report. Otherwise proceed with **PHASE 8 — Testing and release** for EyeAccess, exactly as defined in PROJECT_PLAN §3 (Phase 8) and Gate G8 in §4, on the working branch. Both system-wide spikes stay out of every release build (Gate G7, §8.8). Work in this order: (1) re-read the primary Google Play pages that ADR-044 quotes and record any change, quoted with its source and date; (2) do the target-37 review of ADR-004 from Android's own behaviour-change pages, and raise targetSdk only if the review and CI support it; (3) prepare the **release build**: R8, an Android App Bundle (R17), the 16 KB check (TP-REL-02), and tests of the release build itself on the CI emulators; add a baseline profile only if its effect can be measured; (4) show the **third-party notices** in the app: MediaPipe's NOTICE, the model cards' terms and the word lists' attribution (TP-REL-04); (5) do the **privacy review** on the release build (TP-PRIV-01 to TP-PRIV-06), and write the privacy policy in English and Greek and the answers for the Data safety form and the Health apps declaration, each answer tied to the code or the audit that supports it; (6) run the accessibility checks on the release build, and give me step-by-step procedures for the TalkBack, Switch Access and Accessibility Scanner checks that need a device; (7) write the **store listing** in English and Greek: no medical claims, what is experimental, the "not an emergency or sole communication channel" statement, and the policy's health-app disclaimer unless the app is declared as a medical device; (8) fill in the TEST_PLAN §10 checklist with the evidence for each item, and give me step-by-step instructions for what only I can do: the signing key, Play Console, the closed testing track and the testers. Do not create accounts, sign with a real key, upload or publish anything, and never ask me to paste a key or a password into the chat or the repository. Where a decision of mine is missing, mark it as open instead of deciding it for me. Every ADR-015 rule stands: no camera image, typed text or browsing activity is stored, logged or sent, and nothing is collected for analytics. Keep the privacy audits passing and keep CI green; the 16 KB emulator's tests passed in Phase 7 but have often been cut short by its 2 GB of memory, so repeat them on the release build and confirm them on a device (§8.8). Do not describe the app as ready for people with disabilities, and do not call Gate G8 passed unless every item of the checklist is met and I have signed off. At the end, report the objective, architecture, files, implementation, build commands and output, test results, limitations and the status of Gate G8; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push; and list exactly what remains for me to do before a closed test.

## 9d. Instruction proposed for Phase 7 (kept for the record)

The reply to the Phase 6 report was "Continue", without the device results or pilot data asked for below, and the owner allowed `support.google.com` in the network settings during the phase; Phase 7 was built on that basis (§8.8).

Phase 7 is optional and experimental: it decides, on evidence, whether EyeAccess should ever control other apps (§3, Phase 7; Gate G7). **It supplies none of the evidence that the earlier gates lack.** Gates G2 to G6 wait for devices, pilots and the study, not for more code, so the most useful next step is still the device checks and the pilots. Before sending the message below, if you can:

1. Run the device procedures in docs/DEVICE_TESTS.md, D-1 to D-13, on at least the reference device (D6).
2. Run the pilots in docs/PILOT_PROTOCOL.md with consenting adults (D4): gaze (§1 to §5), typing (§6) and browsing (§7).
3. Submit the ethics application with docs/STUDY_PROTOCOL.md, recruit clinical partners (D5) and ask a regulatory adviser for the opinion that the protocol requires (D7; STUDY_PROTOCOL §1, item 3).
4. For Phase 7's policy reading, let the build session read Google Play's policy pages: allow `support.google.com` in the cloud environment's network settings, or have the text of the three pages (the AccessibilityService policy, the `isAccessibilityTool` declaration and the Data safety section) ready to paste. Phase 7 must not rely on secondary sources for them.

Then replace the square brackets, writing "none yet" where you have no results, and send:

> Here are my device results [paste one results block per device from D-1 to D-13, or "none yet"], my pilot results for gaze, typing and browsing [paste the TP-ACC, TP-UX-01, TP-UX-02 and TP-UX-03 tables, or "none yet"], with pseudonymous IDs only, the status of ethics approval and clinical partners [approved / applied / not started], the regulatory opinion for the study [received / requested / not started], and the Google Play policy text [the build session can now reach support.google.com / pasted below / neither]. First assess whatever these results allow of Gates G2 to G6 in `eyeaccess/PROJECT_PLAN.md` §4, and record the outcome in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md; if a gate fails, apply its fallback exactly as written there and stop with a report. Otherwise proceed with **PHASE 7 — Optional system-wide control** for EyeAccess, exactly as defined in PROJECT_PLAN §3 (Phase 7) and Gate G7 in §4, on the working branch. This is a decision phase: nothing it builds is part of the app's default experience or of a release. (1) Read the primary Google Play policy text on AccessibilityService use, the `isAccessibilityTool` declaration and the Data safety section, and record each requirement, quoted with its source and date, in DECISIONS.md before building on it; if the primary text cannot be read, stop and tell me. (2) **Spike A:** an AccessibilityService pointer in its own optional module, off by default and enabled only in Android's own accessibility settings, after an in-app explanation and the user's explicit consent. It serves only the user's assistive purpose: it moves a pointer and acts through gestures and global actions, reads no more of the screen than pointing needs, and never collects unrelated screen content or typed information. Find out, from official documentation and from a test, whether the camera can be used while no EyeAccess activity is visible, on API 36 and on API 37; use a device for the test if the emulators still have no front camera. (3) **Spike B:** an input method in its own optional module that reuses the gaze keyboard, with no network access, no logging of keys and no learning of typed words, and that respects each field's password and privacy flags, verified in the API reference. For each spike, write the Gate G7 go or no-go with the policy text and the spike results it rests on, the privacy and security risks, and what a production version would need. Every ADR-015 rule stands: no camera image, typed text, screen content or browsing activity is stored, logged or sent, and nothing is collected for analytics. Extend TP-PRIV-01 and TP-PRIV-05 to every new service, permission and module, keep the privacy audits passing and keep CI green; the 16 KB browser tests stay open until a device or a larger emulator runs them (§8.6). Do not present either spike as ready for users. At the end, report the objective, architecture, files, implementation, build commands and output, test results, limitations and the Gate G7 decision; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push; and give me the exact instruction for Phase 8.

## 9c. Instruction proposed for Phase 6 (kept for the record)

Phase 6 is the first phase with intended users, so part of it cannot start without approvals. Its engineering (the alternative input modes and robustness features) can be built now; **its studies must not start until ethics approval and clinical partners are in place (D5)**, and they should follow the pilots (D4), because Gate G6 includes users who fail G3-level accuracy, which only the pilot defines in practice. Before sending the message below, if you can:

1. Run the device procedures in docs/DEVICE_TESTS.md on at least the reference device (D6), including D-8 (network audit, TP-PRIV-04), D-9 (transfer check, TP-PRIV-07) and D-10 (recents).
2. Run the pilots in docs/PILOT_PROTOCOL.md with consenting adults (D4): gaze (§1 to §5), typing (§6) and browsing (§7).
3. Start the ethics application and recruit clinical partners (D5); Phase 6 can supply the study protocol for it.

Then replace the square brackets, writing "none yet" where you have no results, and send:

> Here are my device results [paste one results block per device, or "none yet"], my pilot results for gaze, typing and browsing [paste the TP-ACC, TP-UX-01, TP-UX-02 and TP-UX-03 tables, or "none yet"], with pseudonymous IDs only, and the status of ethics approval and clinical partners [approved / applied / not started]. First assess whatever these results allow of Gates G2 to G5 in `eyeaccess/PROJECT_PLAN.md` §4, and record the outcome in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md; if a gate fails, apply its fallback exactly as written there and stop with a report. Otherwise proceed with **PHASE 6 — Accessibility improvements** for EyeAccess, exactly as defined in PROJECT_PLAN §3 (Phase 6) and Gate G6 in §4, on the working branch. Record each design choice in DECISIONS.md before building on it. Build, in this order: (1) **camera-based scanning mode**, which steps through the same targets as dwell and selects with one reliable input, so that people who cannot reach G3-level accuracy can still use every screen; (2) **head-pointer mode**, labelled "head control" and never presented as eye tracking; (3) **drift correction** from the user's selections, without recalibrating, with its effect measured on recorded traces (TP-REPLAY-01); (4) **rest reminders**, with a setting for their interval; (5) optional **text-to-speech** of typed text and of the browser's lists, through Android's own `TextToSpeech`, off by default; (6) the **experimental pursuit panel** (Yes, No, Help, Recalibrate) and the **optional facial-gesture switch**, both labelled experimental and off by default. Blinking is never the default selection method (ADR-007), and dwell stays the default. Decide, with evidence, whether to add the **in-app language override**. Keep every control a standard, touch-operable control with a label, and run and record the manual accessibility checks TP-A11Y-01 and TP-A11Y-02 (TalkBack, Switch Access, Voice Access) where a device allows, giving me step-by-step procedures for the rest. Write the **study protocol for intended users** from TEST_PLAN §8.2 as a document ready for an ethics committee: accessible consent, the participant's own communication aid kept available, fatigue monitoring, stop rules, SUS and safety-incident reporting. Do not run, simulate or report any study with intended users. No camera image, typed text or browsing activity is stored, logged or sent anywhere (ADR-015); nothing new is collected for analytics. Implement unit and instrumented tests for every new mode, keep the privacy audits passing and keep CI green; the 16 KB browser tests stay open until a device or a larger emulator runs them (§8.6). At the end, report the objective, architecture, files, implementation, build commands and output, test results, limitations and Gate G6 status; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push; and give me the exact instruction for Phase 7.

## 9b. Instruction proposed for Phase 5 (kept for the record)

The reply to the Phase 4 report was "Continue", without the device results or pilot data asked for below; Phase 5 was built on that basis (§8.6).


Phase 5 completes the MVP, which needs Gates G1 to G5 (§4). It can be built before Gates G2 to G4 are assessed, but the MVP is complete only once they pass. Before sending the message below, if you can:

1. Run the Phase 2 device procedures (docs/DEVICE_TESTS.md) on at least the reference device (D6).
2. Run the Phase 3 gaze pilot (docs/PILOT_PROTOCOL.md §1 to §5) and the Phase 4 typing pilot (§6) with consenting adults (D4). The same participants may take part in both, on different days.
3. Arrange the legal confirmation of the word-list licences (D3, docs/LEXICON_LICENCES.md); it is needed before public release.

Then replace the square brackets, writing "none yet" where you have no results, and send:

> Here are my device results [paste one results block per device, or "none yet"], my Phase 3 pilot results [paste the TP-ACC and TP-UX-01 tables, or "none yet"] and my Phase 4 typing-pilot results [paste the TP-UX-02 tables, or "none yet"], with pseudonymous IDs only. First assess whatever these results allow of Gates G2, G3 and G4 in `eyeaccess/PROJECT_PLAN.md` §4, and record the outcome in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md; if a gate fails, apply its fallback exactly as written there and stop with a report. Otherwise proceed with **PHASE 5 — Browser** for EyeAccess, exactly as defined in PROJECT_PLAN §3 (Phase 5) and Gate G5 in §4, on the working branch. Start with the risk-R7 spike: compare script `click()` and `focus()` with synthetic touch for following links and focusing page fields, and test inserting typed text, Greek included, into page fields; record the outcome in DECISIONS.md before building on it. Build `:feature:browser` with the hardened `WebViewFactory` and `NavigationPolicy` of ARCHITECTURE §11, up to 4 tabs, bookmarks stored in `:core:data` and erased by delete-all, the links list, zoom-to-select, gaze scroll zones with page up and down, renderer-crash recovery and "Clear browsing data". Never bypass a certificate error: no `proceed()` call anywhere. Typed text reaches the address bar and page fields only through `TextEntryRequester`, launched from `AppContainer.uiScope` and handling `Cancelled` (ADR-027); detect password fields so that the keyboard masks them. Decide, with evidence, whether to stop the recents-screen snapshot (`Activity.setRecentsScreenshotEnabled(false)`, API level 33 and later) while pages or the keyboard show text (the TP-PRIV-06 limitation). Add the `INTERNET` permission and update TP-PRIV-01 to exactly `CAMERA` and `INTERNET` plus the justified signature-level permission; extend TP-PRIV-06 to the WebView's storage. Implement TP-UNIT-08, TP-UNIT-09, TP-INST-06, the WebView part of TP-INST-07 and TP-SEC-01 to TP-SEC-09 as automated tests wherever an emulator allows, and give me step-by-step procedures for what needs a device or a network capture (TP-PRIV-04, TP-PRIV-07) and for the TP-UX-03 browsing pilot. Dwell stays the default and blinking is never the default (ADR-007). Nothing typed, visited or shown is logged, stored beyond what the user chooses to save, or sent anywhere except to the websites the user visits (ADR-015). Keep CI green. At the end, report the objective, architecture, files, implementation, build commands and output, test results, limitations and Gate G5 status; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push; and give me the exact instruction for Phase 6.

## 9a. Instruction proposed for Phase 4 (kept for the record)

The reply to the Phase 3 report was "Continue", without the device results or pilot data asked for below; Phase 4 was built on that basis (§8.5).

Phase 4 builds on a passed Gate G3, which needs the pilot. Before sending the message below:

1. Run the Phase 2 device procedures (docs/DEVICE_TESTS.md) on at least the reference device (D6).
2. Run the Phase 3 pilot (docs/PILOT_PROTOCOL.md) with at least 10 consenting adults (D4) and fill in its result templates.

Then replace the square brackets and send:

> Here are my Phase 2 device results [paste one results block per device] and my Phase 3 pilot results from `eyeaccess/docs/PILOT_PROTOCOL.md` [paste the filled-in TP-ACC and TP-UX-01 tables, pseudonymous IDs only]. First assess Gate G2's remaining criteria and then Gate G3 in `eyeaccess/PROJECT_PLAN.md` §4, and record both in PROJECT_PLAN §8, TEST_PLAN §3 and DECISIONS.md (including whether the sizing rule of feasibility report §2.3 holds). If G3 fails, apply fallback (a) or (b) exactly as written under G3 and stop there with a report. If G3 passes, proceed with **PHASE 4 — Keyboard** for EyeAccess, exactly as defined in PROJECT_PLAN §3 (Phase 4) and Gate G4 in §4, on the working branch. Start with the lexicon licence review (ADR-016) and record its outcome before using any word list. Build `:feature:keyboard` with Level A and Level B layouts sized by `AdaptiveGrid` from the user's validated pitch, `TextBuffer`, `GreekRules` (tonos and dialytika dead keys, final sigma), `Predictor`, and password masking with `FLAG_SECURE`; add the `TextEntryRequester` port and wire it in `:app`. Also add a Settings switch that turns eye control and its background camera off while keeping the calibration (§8.4 limitations); it must warn that eye control cannot then turn it back on, and an instrumented test must show that the camera stops. Typed text is never logged, stored beyond the current field or sent anywhere (ADR-015); dwell stays the default and blinking is never the default (ADR-007). Keep CI green and TP-PRIV-01 unchanged. Give me the TP-UX-02 typing-pilot procedure and templates (WPM, KSPC, MSD error rate). At the end, report the objective, architecture, files, implementation, build commands and output, test results, limitations and Gate G4 status; update PROJECT_PLAN.md, ARCHITECTURE.md, DECISIONS.md and TEST_PLAN.md; commit and push; and give me the exact instruction for Phase 5.
