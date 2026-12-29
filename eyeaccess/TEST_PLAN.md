# EyeAccess: Test Plan

**Status:** Phase 1 to Phase 8 tests implemented and run in CI. Every automated test passes on the API 28 and API 36 emulators (Phase 1: run 48230691601; Phase 2: run 48288739609; Phase 3: run 48404084466; Phase 4: run 48539056532; Phase 5: run 49802061438; Phase 6: run 50596638915; Phase 7: run 51128375353; Phase 8: run 52566583198). From Phase 8 the release build itself is tested too, on six emulators (§3.8). On the 16 KB page-size emulator they pass too since Phase 8 gave it 4 GB of memory. With 2 GB, Android's low-memory killer had often ended the test process there (§3.5). The manual checks, the device procedures, the pilots and the study with intended users have not been run. Results are in §3.1 to §3.8, one section per phase; the release checklist is in §10. Each phase adds its tests and reports the real results.
**Date:** 8 December 2026; Phase 1, 2 and 3 updates 9 December 2026; Phase 4 update 10 December 2026; Phase 5 update 16 December 2026; Phase 6 update 20 December 2026; Phase 7 update 22 December 2026; Phase 8 update 29 December 2026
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
| Instrumented | Compose UI, navigation, DataStore, permissions, camera lifecycle, WebView configuration | AndroidX Test, Compose UI test | Emulators (API 28, API 36, 16 KB image) and devices |
| **Release build** (Phase 8) | The app exactly as Google Play would deliver it: App Bundle, R8, both languages | `:releasecheck` with UI Automator 2.4.1 and the Accessibility Test Framework 4.1.1; bundletool; `scripts/release_check.py` (ADR-049) | Emulators (API 28, 30, 33, 36, 16 KB image, 37) in every CI run; devices |
| Replay | Engine pipeline from landmark traces to cursor and selections | JVM tests with JSON trace fixtures | CI |
| Performance | fps, latency, landmark presence, thermals, battery, startup | In-app counters (in memory, shown on screen) | Physical devices (§9) |
| Static | Lint, dependency deny-list, manifest audit, code-search rules; from Phase 8 the native libraries, the licences and notices, the App Bundle, the privacy policy pages and the store texts | Android Lint; the scripts in `scripts/` | CI |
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
| TP-UNIT-08 | 5 | `NavigationPolicy` and URL input: allowlist; blocked schemes with case, whitespace and encoding variants (`JaVaScRiPt:`, ` intent://`, `file:///`, `content://`, `data:`); https-first for typed addresses; the website shown for an address; fuzzing with generated strings | Only `https` (and nothing else in the MVP) is allowed; the shown website never loses its end; no crash under fuzzing |
| TP-UNIT-09 | 5 | Parser for link-extraction results: malformed JSON, oversized payloads, missing fields, hostile URLs, HTML or script in names | Invalid entries are dropped; names are shown as plain text; size limits are enforced |
| TP-UNIT-10 | 1 | Settings, calibration and bookmark serializers: round trip; schema migration; corrupted input | Round trip is lossless; migrations are correct; corrupt input gives defaults |
| TP-UNIT-11 | 3 | Validation metrics: accuracy (cm, degrees), RMS sample-to-sample precision, data loss, recommended pitch (feasibility report §2.3 heuristic). From Phase 8 also the rule that tells when the pointer hardly follows the eyes (ADR-053) | Equal to hand-computed fixtures. The rule says yes for a pointer that rests in the middle, goes 40 % of the way to each target or goes the wrong way, and no from 60 % on |
| TP-UNIT-12 | 6 | `ScanningController` timing and order; pursuit matcher (correlation threshold, false-positive rate on stationary gaze) | Matches the specification; no selection on stationary or random input in the fixtures |
| TP-UNIT-13 | 6 | Head control: `HeadPointer` maps the neutral pose to the middle and the chosen range to the edges, filters tremor and marks its samples `HEAD_POINTER`; `HeadCentreCapture` takes the median of 2 still seconds and starts again on movement or face loss; `FaceGazeTracker` gives no head pointer without a neutral pose | As specified in ADR-037; head samples are never marked as eye gaze |
| TP-UNIT-14 | 6 | Drift correction: `DriftCorrector` learns 20% of each error within its limits, ignores large targets on their long axis and implausible errors; on synthetic traces it halves a constant offset within 10 selections; `FaceGazeTracker` applies it to the eye pointer only while it is on | As specified in ADR-038. Recorded traces (TP-REPLAY-01) are needed before it may be turned on by default |
| TP-UNIT-15 | 6 | Facial-gesture switch: only the chosen gesture's blendshape categories are read; it fires once after the hold and re-arms after release; a short gesture or a natural blink does not fire; sensitivity sets the threshold; a lost face cancels the hold | As specified in ADR-040 |
| TP-UNIT-16 | 6 | Rest reminder: due after the interval of active control; pauses shorter than a minute do not count as a rest, a minute does; off at 0; a new interval starts the count again | As specified in ADR-039 |
| TP-UNIT-17 | 6 | Speech: a voice that needs the network, or is not installed, is never chosen; the best offline voice of the language is chosen, ties by name; Greek letters make a text Greek; long text is split at spaces within the engine's limit; a text that the engine does not take is spoken once more over a new connection, and only once; voices and engines installed later are found; an engine that does not answer is reported, and still counts when it answers late | As specified in ADR-041 |
| TP-UNIT-18 | 6 | Phase 6 settings: every new mode starts off; values outside their limits are brought within them, also when read from the file; a Phase 5 settings file reads as dwell with eye gaze and every new option off; unknown names fall back to the defaults; a head centre needs both angles | Defaults as in ADR-036 to ADR-041 |
| TP-UNIT-19 | 8 | `LabelFit`, the type size of a label in a control of fixed size: one line or two, whichever allows larger type; never larger than the width or the height allows; a margin for Android's rounding; no words, one long word, many words. For a control that grows with its text: the share of the normal type size at which its longest word fits | No word broken or cut at the size it returns; never above the largest size asked for |
| TP-UNIT-20 | 8 | `PursuitPanelLayout`, the circle and the size of the moving Quick answers, for panels of many shapes: square answers in an upright panel, wider than high in a low and wide one | At no angle does an answer leave the panel or touch another; on the smallest phone held sideways the longest word fits in type of 10 dp; a panel without an area has no layout |
| TP-UNIT-21 | 8 | `KeyboardRoom`, what the keys keep of the keyboard's height and what the texts get of the rest; `AdaptiveGrid.inTwo`, the two keys of last resort | The keys keep two rows of the person's size where the texts can spare them, otherwise at most half of the height, and never less than two fifths; the texts give way in the order of ADR-008; two keys share an area so that their shorter side is as long as it can be |
| TP-INST-01 | 1 | Navigation on API 28 and API 36: on-screen Back and the system back gesture (predictive back) | Correct destination; no crash; state restored after rotation |
| TP-INST-02 | 1 | Semantics: every interactive element has a label; every screen can be operated by touch and by TalkBack | No unlabeled controls; all actions reachable |
| TP-INST-03 | 1 | Settings persist across process death | Values restored |
| TP-INST-04 | 2 | Camera permission: grant, deny, permanently deny, revoke while running | Correct explanation screens; no crash; tracking stops when revoked |
| TP-INST-05 | 2 | Camera lifecycle: the camera unbinds when the app is backgrounded; no analysis while not visible | Analyzer call count stays at 0 while in the background |
| TP-INST-06 | 5 | WebView configuration: assert every hardening value in ARCHITECTURE §11 on the created instance | All values as specified |
| TP-INST-07 | 1 (DataStore); 5 (WebView data) | Delete all data | DataStore files reset; cookies, cache and web storage empty; onboarding shown |
| TP-INST-08 | 2 | Face model on the device: the bundled model loads; a model is created on the GPU or through the CPU fallback; the landmark indices match MediaPipe's own sets; MediaPipe's usage logger is its no-op logger, and the excluded libraries are absent (ADR-020) | All pass on every emulator; the delegate used and any GPU error are recorded |
| TP-INST-09 | 5 | Browser screen, driven through its own controls as a gaze user drives it: a new tab offers only what works without a page; typed addresses open, are upgraded to https or are explained; the links list follows links, presses buttons and types into fields; Area lists only what is in the chosen area; Up and Down move the page by half a view; tabs keep their pages and stop at 4; bookmarks are saved, opened and removed; Clear browsing data asks first, then closes every tab and deletes cookies. From Phase 8 also: a page keeps its name after Back, Forward and Reload; the list of tabs says which one is shown; the address button names the website whole, on a small phone, in Greek and in the largest type (`SiteLabelTest`); a notice, a website's question and a new tab's page that are longer than their space are read to the end with Up and Down, with their buttons in view, and a question is answered yes, no (Back) and with typed text; when a page's process ends, an open list of its links makes room for the notice, and the menu's Reload opens the page again; **with the pointer alone** (`browsingNeedsNoTouch`) an address is opened, a button pressed, a field filled, a link followed, *Back*, *Area* and *Down* used, and the browser left, and the phone's own keyboard is never open; after a tap by the app a page can open neither the phone's keyboard nor its calendar nor its list, and after a finger's touch the calendar opens; a finger's touch on a page's field opens the gaze keyboard (ADR-054); **in a low window** (400 × 296 dp) the buttons stand beside the page, which keeps the whole height and its size, and *Area* has areas of at least the chosen button size that list what is in them (ADR-008) | All pass on every emulator |
| TP-INST-10 | 6 | Scanning on the device, with synthetic samples written by the test (`:core:ui`): the highlight moves through the buttons in order; a switch press selects only the highlighted button and scanning starts again at the top; dwell on the Select bar holds the highlight and selects it; ordinary buttons do not respond to dwell while scanning; turning scanning off restores dwell; the paused bar says Paused and ignores dwell | All pass on API 28 and API 36 |
| TP-INST-11 | 6 | Control methods in the app (`:app`): the choices are stored and shown; head control is labelled as head control, and choosing eye gaze without a calibration keeps head control; the selection test works with head control, without the calibration-sized grid; with head control the typing test and *Try the keyboard* say that their keys use the smallest size, and not that eye control is uncalibrated; Quick answers stand still with reduced motion and show the chosen answer; speech can be turned on and off; the interface language can be chosen on Android 13 and later, and on API 28 Settings says that EyeAccess follows the phone's language; every actionable element of the Phase 6 screens has a label. From Phase 8: *Control methods* says when eye control is off, and turns it on; setting up head control turns it on too (ADR-022) | All pass on API 28 and API 36 |
| TP-INST-12 | 7 | The gaze keyboard's layout on the device (`KeyboardLayoutTest`, `:app`): the keys stay in place while the typed text grows from 0 to 110 characters and the status line changes; the end of a text longer than its preview stays in view; the compact form, for the keyboard spike, shows all the main keys on one page in only the height they need, and with less room it goes to more pages with keys of the smallest gaze size. From Phase 8 also a phone held sideways (592 × 336 dp and 520 × 296 dp of usable screen): at least 12 and 8 keys on a page, never smaller than the smallest gaze size, all below the pause button; Cancel, the typed text and the whole line of state at their left; the keys stay in place. **Always keys:** on two small phones, upright and sideways (320 × 500, 360 × 592, 520 × 296 and 592 × 336 dp), with the normal type size, 130 % and 200 %, with keys of the smallest size and of 2.5 cm, and with speech off, with voices and without: at least 4 keys, or 2 of the large ones, each at least 60 dp high; *Speak* whole; a whole line of the typed text; the keys in the same places with a voice and without | All pass on API 28 and API 36 |
| TP-INST-13 | 8 | Labels on the device (`LabelsTest`, `:app`): every key of every page, group and question of the gaze keyboard, and every Quick answer, in both interface languages and both keyboard languages, on a small phone (320 × 500 dp of usable screen), the emulator's own screen, a tablet and a small phone on its side, with the smallest and a larger key size, and with the type size of Android's settings at 200 %. The layout that Android made of each label is read, not its picture. Above the quick answers, the help is looked at as well, also with speech on and no voice, first before any answer and then after *Yes*. On the keyboard it is what stands in the place of *Speak* when there is no voice or no engine. The rest reminder is shown on three of these screens. **The height of a line** (`LineHeightTest`, `:core:ui`): in six type sizes of Android's settings, a line is as high as layouts expect. **The whole app** (`WholeWordsTest`, `:app`), shown 360 dp wide with a saved calibration, so that the calibrated screens and the pause button are there: every text of every screen in English and in Greek, and every button in Greek at twice the type size. **A button narrower than a word** (`ButtonLabelTest`, `:core:ui`): the type gets smaller until the word fits. A label of several lines has each line in the middle of the button, where the eyes should rest | No label is cut, and no line ends inside a word. Only a suggested word may be shortened. The smallest type is written to the test log. All of the help above the quick answers can be read without scrolling before an answer; after it, the sentence that Help calls no one still can, and the answer covers no text. The rest reminder shows its title and its whole *OK*. The pause button covers no other control on any screen, and at the normal type size no heading |
| TP-INST-14 | 8 | The screen while the eyes or the head control the app (ADR-022). In the app (`CameraSetupTest`, `:app`): nothing asks Android to keep the screen on before there is a pointer; with a saved calibration something does, also after *Camera setup* was opened and left and while the pointer is paused; with eye control off nothing does. In the release build (`HeadControlTest`), with Android's own time set to 15 seconds and nobody touching the phone: without a pointer the screen goes dark; with a paused head pointer it is still lit after 45 seconds | As written. If the screen stays lit without a pointer, the other half shows nothing |
| TP-INST-15 | 8 | **Whole calibrations.** In the app (`EyeCalibrationTest`, `:app`), with a synthetic eye in place of the camera, which looks at each target as it appears: a calibration runs to its end and is saved; a quick recalibration corrects a pointer that is off; the accuracy check changes nothing; an eye that does not follow the targets gets the notice of ADR-053; without a face, or without frames, the app says why and offers another try; when the phone is flipped over, the screen starts again at its first page. In the release build (`CalibrationTest`), with the emulator's camera: without a face the app must say that this is why it has no result; with the still portrait it must say that no eye movements could be measured or that the pointer hardly follows the eyes, and a saved result must still be there after a restart | As written. A synthetic eye shows that the way through the app works. **It says nothing about how well anyone's eyes can be followed** |
| TP-INST-16 | 8 | **The app with the pointer alone** (`PointerAloneTest`, `:app`). After the start nobody touches the screen. The test moves the pointer as a synthetic eye would, and every control must be selected by dwell, also the scroll buttons that bring it into view: a word is typed and the way back to Home found; a calibration is made and saved; the pointer pauses the app and goes on resting on the button, which does not change back; then nothing but *Resume* answers to it (ADR-023); the selection test counts right, wrong and late selections; the rest reminder comes after the chosen time, the pointer is seen over it, and it goes; a gesture is chosen and tried out; an open mouth selects what scanning highlights; an answer is chosen by following it; head control is set up and kept in time; settings are changed, and all data is deleted after a first *Cancel*; eye control is kept after the question, and then turned off | As written |
| TP-INST-17 | 8 | **A phone flipped over** (`ScreenRotationTest`, `:app`; ADR-006): turned straight from one landscape side to the other, it must not use the calibration of the first side, and it must use it again when it is turned back | As written. The log says whether Android rebuilt the screen |
| TP-INST-18 | 8 | **Speech to its end** (`SpeechTest`, `:releasecheck`, ADR-041), with a speech engine that belongs to the test and writes down what it is asked to speak. A typed word reaches it, with the voice that needs no internet although the other one is better; it does so again after the engine's process has ended; without a Greek voice *Settings* says what can be done and the keyboard says in a few words that there is none, and once one is installed and the app is back in front, *Speak* works; Quick answers says that it has no voice, and speaks the chosen answer once there is one | As written. How a real engine sounds and behaves is for a phone to show (D-13, step 6) |
| TP-INST-19 | 8 | **Room for a screen's content** (`ScreenRoomTest`, `:core:ui`; ADR-008): the shared frame of the screens with the app's longest title, in windows of a small and of an ordinary phone, upright and held sideways, with the type size of Android's settings at 100 %, 130 % and 200 %, with *Back*, with the pause button alone and with neither, and on the small phone also with the *Select* bar of scanning; then a phone that is turned, and scanning that comes and goes | *Back* and the scroll buttons are whole and at least 80 dp high. The content has at least one and a half times the height of a button (one, upright with the *Select* bar), and in the largest type the scroll buttons bring its last button into view, which can then be chosen. Nothing lies under the pause button. Accessibility services see the title as a heading. The content keeps what it remembers when the phone is turned |
| TP-SPIKE-01 | 7 | The spikes' logic on the JVM: `PointDwell` (one tap per fixation and a new dwell for each, bar targets, pause), `PointerAvailability` (when the system pointer may run), `PointerGestures` (taps and scrolls kept inside the screen) and `FieldPolicy` (a field's input type and IME options to the keyboard's rules, with the platform's constant values) | All pass |
| TP-SPIKE-02 | 7 | The system pointer on the API 36 emulator (`SystemPointerServiceTest`, `:spike:pointer`), with a scripted gaze tracker and a camera stand-in that only records whether it runs: the service asks Android for gestures only and is off until turned on; without consent it explains and turns itself off; one dwell taps once where the user looks; a dwell on Back goes back; the bar's buttons stay in place while its status line comes and goes; while paused nothing is tapped; Resume and Turn off need more than an ordinary dwell; while an EyeAccess screen is visible or eye control is off, the pointer hides and the camera stops; Turn off and withdrawn consent turn the service off and stop the camera | All pass |
| TP-SPIKE-03 | 7 | The keyboard spike on the API 36 emulator (`GazeInputMethodTest`, `:spike:keyboard`): the app holds no permission and cannot open a socket; the input method is declared as ADR-047 says; the field rules read real fields; all the main keys are on one page, in a window of at most 80 % of the screen's height; typed text reaches the field only with Done; the keyboard never shows the field's text; passwords are masked, without suggestions, in a window marked secure; the bar deletes in the field and hides the keyboard; Back, Hide and Next keyboard ask before dropping typed text, with Back sent as an app that targets Android 16 sends it | All pass |
| TP-SPIKE-04 | 7 | Camera use while no activity of the app is visible (ADR-045): the camera probe (`:spike:cameraprobe`) on plain API 36 and API 37 emulators with an emulated front camera, driven through adb by `scripts/camera_probe.py`; control A, the accessibility service, control B, the input method while its keyboard is shown, control C | A result counts only if the device has a front camera, the probe holds the permission and the controls are refused. The job reports what the platform allows and never fails CI |
| TP-REPLAY-01 | 3 | Landmark traces → features → fitting → pointer → validation metrics (`ReplayTest`) | The replay completes and prints the validation summary; once traces exist, each also gets a stored expected summary to compare with. Traces contain **landmarks and timestamps only**, come from consenting team members, and are kept **outside the repository**, passed with `-Deyeaccess.replayDir` (ADR-025), so that a person's data can be deleted on request. Without traces the test is skipped. |

### 3.1 Phase 1 implementation and results

**Where the results come from.** The GitHub Actions workflow (ADR-017) runs every check below on each push. Unless a row says otherwise, the results are from CI run 48230691601 (commit `bba4c28`, 9 December 2026), in which every check passed. The earlier runs, their failures and the fixes are listed in PROJECT_PLAN §8.2.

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
| TP-INST-07 (DataStore part) | `AppNavigationTest.settingsAreStoredAndDeleteAllDataRestartsOnboarding` and `DataStoreSettingsRepositoryTest`. Each change made in Settings is checked twice: first that the repository stored it, then that the open screen shows it. Delete all data restores the defaults and returns to onboarding. | **Pass** on API 28 and API 36. This test found the stale-settings bug fixed in `bba4c28` (PROJECT_PLAN §8.2) |
| Reset notice on device | `AppNavigationTest.resetNoticeAppearsAndCanBeDismissed`: when the repository reports that a damaged settings file was replaced with defaults, Home shows the notice as a heading. OK stores the acknowledgement and removes the notice (ARCHITECTURE §14). The replacement of a damaged file is covered by `DataStoreSettingsRepositoryTest`. | **Pass** on API 28 and API 36 |
| `:core:ui` on device | `GazeTargetOnDeviceTest` (5 tests, synthetic samples written by the test): registered bounds match the semantics bounds within 1 px; a 1,400 ms dwell clicks exactly once; 900 ms does not click and shows progress 0.9; face loss never clicks; a removed button is unregistered. These samples exist only inside the test. The app has no gaze source in Phase 1. | **Pass**: 5 of 5 on API 28 and on API 36 |
| **All instrumented tests** | `./gradlew api28DebugAndroidTest` and `./gradlew api36DebugAndroidTest`, each with `--continue` | **20 tests, 0 failures, 0 errors, 0 skipped**: 5 in `:app` and 5 in `:core:ui` on each device (`BUILD SUCCESSFUL in 5m 52s` on API 28, `in 5m 8s` on API 36) |
| TP-PRIV-01 | `scripts/audit_manifest.py` on the merged debug manifest, with `config/manifest-audit.json` | **Pass**, after two library entries were reviewed and justified (see the criterion in §7) |
| TP-PRIV-02 | `scripts/audit_dependencies.py` on the resolved debug and release runtime classpaths, against `config/dependency-denylist.txt` (analytics, crash reporting, advertising, remote configuration) | Pass: 115 modules from 34 groups, none denied |
| TP-PRIV-05 (Phase 1 subset) | `scripts/audit_sources.py`: no logging, printing, network, WebView, JavaScript-bridge or image-encoding calls in production Kotlin code | Pass (35 files) |
| Lint | `lintDebug`, with `abortOnError`. Since `47bb3a7` lint also analyses the two pure-Kotlin modules, `:core:model` and `:core:engine` (`com.android.lint` plugin). | 0 errors. 7 warnings, all about versions: `OldTargetApi` (targetSdk 36 by decision, ADR-004) and newer versions of Gradle, the Kotlin plugins and kotlinx-serialization (ARCHITECTURE §17) |
| TP-A11Y-01, TP-A11Y-02 | Manual: Accessibility Scanner, TalkBack, Switch Access, Voice Access and 200 % font scale on a device | **Not run.** They need a device and a person. The contrast ratios are computed in ARCHITECTURE §12, but they do not replace the scan. |

### 3.2 Phase 2 implementation and results

**Where the results come from.** Unless a row says otherwise, the results are from CI run 48288739609 (commit `278ba9b`, 9 December 2026). The earlier Phase 2 runs, their failures and the fixes are listed in PROJECT_PLAN §8.1. **No physical device has been used.** CameraX finds no front camera on the CI emulators, so no camera frame was analysed in CI. Every criterion that needs camera frames or a face is marked "needs a device"; the procedures are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) (D-1 to D-7).

| ID | Implementation | Result |
|---|---|---|
| TP-UNIT-01 | `:core:engine` `OneEuroFilterTest` (12 tests): the first sample passes unchanged; the smoothing factor follows the first-order low-pass definition; with β = 0 the step response is exactly exponential smoothing; the step response converges; jitter falls on stationary noise; lag falls as speed rises; a repeated timestamp (Δt = 0) returns the previous output and keeps the state; an out-of-order timestamp is ignored; non-finite input and invalid parameters are rejected; reset forgets the history; the 2-D filter treats each axis independently (Casiez et al., 2012). | Pass |
| Tracking engine (Phase 2) | `TrackingQualityMonitorTest` (10): a count for every frame outcome; latency percentiles by nearest rank, rounded up to whole milliseconds; latencies beyond the histogram range; results for unknown frames not counted; pending frames bounded, with the overflow counted as dropped; frame IDs must increase; frame rates as medians over whole seconds, stalls included; a new session. `FramePacingTest` (10): the frame-rate limiter (no limit, the average rate, no burst after a gap, invalid intervals), the thermal policy, and the delegate fallback (CPU last, the next delegate on failure, linkage errors caught, failure when every delegate fails, the first success kept). `PositioningAssessorTest` (8): the ready state; no face; distance; placement as seen in the mirrored preview; roll measured in pixel space and folded into ±90°; the roll limit; light; the face box clamped to the image. | Pass (28 tests) |
| `:core:tracking` (JVM) | `FaceObservationsTest` (4): landmarks copied in order; blendshape scores kept by name; a 16-value matrix copied and any other size dropped; a mesh without iris landmarks rejected. `TrackingMathTest` (11): Rec. 601 luma weights, alpha ignored; grid means and box means; a box smaller than a cell; the grid built from ARGB pixels; wrong value counts rejected; millisecond timestamps always increase; camera errors map to their explanations; thermal statuses in order, unknown values treated as severe; battery capacity outside 1–100 treated as unknown; only quarter turns accepted. `ForegroundLifecycleTest` (4): the camera's lifecycle state is the lowest of its sources' states; with no source it is DESTROYED; the allowed moves; the moves that are refused (out of DESTROYED, back to INITIALIZED, and from INITIALIZED straight to DESTROYED). | Pass (19 tests) |
| `:feature:calibration` (JVM) | `PositioningTextTest` (10): the advice lines for a good position, in order; no face; one line per problem; the dark-picture hint only when it applies; the status text for every state; distinct problem texts; the left/right check; the iris offset in pixels; English and Greek number formats; durations. `CameraPermissionStateTest` (4, the unit part of TP-INST-04): granted; refused with a rationale; refused after a request during this visit; not yet asked. | Pass (14 tests) |
| **All JVM tests** | The Gate command, `./gradlew assembleDebug testDebugUnitTest lintDebug :core:model:test :core:engine:test` | **144 tests, 0 failures, 0 errors, 0 skipped** (71 in Phase 1) |
| TP-INST-04 (automated part) | `CameraSetupTest` step 1: without the permission, the screen shows "Allow camera" and the helper card, and the tracker stays stopped. It runs only if `CAMERA` is not granted when the test starts, because a granted permission cannot be revoked inside the test process. | **Pass** on all three emulators (`CAMERA` was not granted when the test started) |
| TP-INST-05 | `CameraSetupTest` step 2. The tracker starts on the Camera setup screen. After a 20 s session it must stop within 10 s when the app goes to the background, stay stopped with no diagnostics for 2 s, and restart in the foreground. It must then stop within 10 s after the user leaves the screen. | **Pass** on all three emulators. Stopped in the background after 383 ms (API 28), 103 ms (API 36) and 177 ms (16 KB pages); stopped by the first check after leaving the screen. With no front camera, the session was in the "no front camera" state rather than analysing frames. Runs 48278004338 and 48283941115 had failed here; the cause and the fix are in PROJECT_PLAN §8.1, item 2 |
| TP-PRIV-03 (CI part) | Step 2 then scans the app's storage (`dataDir` and the external app directories). A file fails the check if it starts like an image or video (JPEG, PNG, GIF, WebP, ISO media, TIFF, BMP) or has the size of a raw camera frame. No frame reaches the app on these emulators, so this shows only that the check runs and finds nothing; the 10-minute device session is D-7. | **Pass, without frames.** 0 findings; 7 files (API 28), 2 (API 36) and 2 (16 KB pages) scanned in 3 directories |
| Camera frames | `CameraSetupTest` step 3: frames reach the face model, and the frame counts are consistent | **Skipped on all three emulators: no front camera** (PROJECT_PLAN §8.1) |
| TP-INST-08 (with the fallback part of TP-PERF-05; ARCHITECTURE §18; ADR-020) | `FaceModelTest` (5): the bundled model loads on the CPU and finds no face in a blank image; a model is created on the GPU or through the CPU fallback; the landmark indices EyeAccess uses match MediaPipe's own lists; MediaPipe uses its no-op usage logger; the removed libraries are not in the app | **Pass**: 5 of 5 on all three emulators. On each, the GPU delegate failed with a `MediaPipeException` and the model was created on the CPU |
| TP-REL-02 (runtime part) | All of the app's instrumented tests on the API 36 emulator with 16 KB pages (`api36ps16k`) | **Pass**: 13 tests, 0 failures, 1 skipped (step 3: no front camera); `BUILD SUCCESSFUL in 7m 19s`. The native libraries load and the face model runs on the CPU; no camera frame was analysed |
| Phase 1 instrumented tests | `AppNavigationTest` and the `:core:ui` tests (§3.1) on API 28 and API 36 | **Pass**: `AppNavigationTest` (5 tests) and the 5 `:core:ui` tests on both. The job's total is 36 tests, 0 failures, 0 errors and 2 skipped (step 3 on each emulator), with `BUILD SUCCESSFUL in 8m 55s` on API 28 and `in 6m 50s` on API 36 |
| TP-PRIV-01 | `config/manifest-audit.json` for phase 2: the requested permissions must be exactly `CAMERA` and the justified library permission, and `CAMERA` must be present (`requiredPermissions`) | Pass |
| TP-PRIV-02 | As in Phase 1, with `com.google.android.datatransport` and `com.google.ai.edge.litertlm` added to the deny-list (ADR-020) | Pass: 148 runtime modules from 48 groups, none denied |
| TP-PRIV-05 | `scripts/audit_sources.py`, Phase 2 rules: no logging, printing, network, WebView, JavaScript-bridge, image-encoding or media-store calls in any production code; camera, MediaPipe and image APIs only in `:core:tracking`; no file access in `:core:tracking`. A local self-test planted a violation of each rule, and each was caught. | Pass: 50 files, 7 of them in `:core:tracking` |
| Release build | `assembleRelease` with R8 and the consumer rules of `:core:tracking` | Pass (`BUILD SUCCESSFUL in 2m 2s`). Run 48276495565 had failed on two proto classes absent from MediaPipe; the rules R8 generated for them fixed it. Running the release APK on a device: not done (TP-REL-03) |
| TP-REL-02 (APK part) | `zipalign -c -P 16 -v 4` (build tools 37.0.0) on both APKs, then `scripts/check_16kb_alignment.py` on every native library: stored uncompressed at a 16 KB-aligned offset; LOAD segments aligned to 2^14; RELRO ending on a 16 KB boundary or with its segment | **Pass.** Debug APK 122,943,815 bytes and unsigned release APK 81,723,907 bytes; each holds 20 native libraries (5 libraries × 4 ABIs), all aligned |
| Lint | `lintDebug`, with `abortOnError` | 0 errors; only the 7 version warnings of Phase 1. A `PluralsCandidate` warning on a tester string (run 48278004338) was fixed in `06df20f` |
| TP-PERF-01, TP-PERF-03, TP-PERF-05 | The tester panel; [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) D-5 and D-6 | **Not run: needs a device** (D6) |
| Landmark checks (ARCHITECTURE §18) | The tester panel; D-4 | **Not run: needs a device** |
| TP-INST-04, TP-INST-05 (manual cases) | D-1 and D-2 | **Not run: needs a device** |

---

### 3.3 Phase 3 implementation and results

**Where the results come from.** CI run 48404084466 (commit `65adde6`, 9 December 2026): the build, 187 JVM tests (no failures; 1 skipped: TP-REPLAY-01, for want of traces), lint, the privacy audits (TP-PRIV-01, -02 and -05; the permissions are unchanged), the R8 release build, 16 KB alignment (TP-REL-02) and 52 instrumented tests on three emulators (no failures; 3 skipped: `CameraSetupTest` step 3 on each emulator, which has no front camera) all passed. **No gaze has been measured on a real face**: the CI emulators have no front camera, and the app never simulates gaze (ADR-015).

**Local JVM tests** (pure Kotlin, no Android) in `:core:engine`, with synthetic inputs only:

| Test class | Covers |
|---|---|
| `GazeModelFitterTest` | **TP-UNIT-02:** recovers known linear and quadratic mappings (with feature noise); refuses with too few targets and without feature variation; stays finite with collinear features; equal weight per target; the one-standard-error rule; Cholesky refusal of a non-positive-definite matrix; MAD trimming |
| `FixationDetectorTest` | **TP-UNIT-03:** I-DT onsets and offsets exact, or within one sample when a saccade starts slowly; data loss ends a fixation; minimum duration; dispersion limit; time order |
| `ValidationMetricsTest` | **TP-UNIT-11:** hand-computed accuracy (cm, degrees at 50 cm), precision (RMS sample-to-sample), data loss, region means and the sizing rule on a 100 px/cm screen |
| `FeaturesAndPointerTest` | Head pose from synthetic rotation matrices (conventions of ARCHITECTURE §18); iris features in eye widths; blink gate hysteresis; pointer mapping, gating, reset and clamping |
| `CorrectionAndTargetRunTest` | Quick-recalibration shift and affine corrections; correction composition; target sequencing (settling, repeats, give-up, validation keeps gaps, a target restarts when frame time goes backwards); layouts; adaptive grid |
| `FaceGazeTrackerTest` | The gaze port over a scripted face tracker: no pointer without a profile; samples with one; face lost; camera stopped; a new camera session may start its clock again |
| `ReplayTest` | TP-REPLAY-01 harness and trace format (skipped: no traces yet) |

**Android unit tests** in `:core:data` (`CalibrationStoreTest`): exact round trip; one profile per rotation; damaged, unknown-version and invalid files replaced and flagged; the stored keys are exactly the parameter fields; delete-all removes profiles and settings.

**Instrumented tests:** the navigation tests now scroll only nodes inside scrolling content, because Back and the heading are in a fixed header. The calibration flow has **no instrumented test with gaze**: the emulator camera shows no face, and the app never simulates gaze (ADR-015). It is covered by the engine tests above and, on devices, by the pilot. **Correction, Phase 8: this gap hid two faults.** In the app no calibration could finish (PROJECT_PLAN §8.9, item 24), and whoever paused with the eyes could not resume with them (item 27), both until Phase 8. What passed here was the calculation, the first page and the engine's own pause, which no screen used. `CameraSetupTest` step 4 opens the calibration intro from Home with the camera permission granted: the positioning hint and an enabled Start button are shown, the tester tools are not, the intro's preview starts the tracker (on the CI emulators, which have no front camera, the tracker then reports that), and Back returns Home and stops the camera. The targets, the report and the selection test are not exercised on an emulator.

**Pilot (Decision D4):** procedure, consent, templates and the G3 analysis are in `docs/PILOT_PROTOCOL.md`. Not yet run.

### 3.4 Phase 4 implementation and results

**Where the results come from.** CI run 48539056532 (commit `1db49d2`, 10 December 2026): the build, 296 JVM tests (no failures; 1 skipped: TP-REPLAY-01, for want of traces), lint, the privacy audits (TP-PRIV-01, -02 and -05; the permissions are unchanged), the R8 release build, 16 KB alignment (TP-REL-02) and 73 instrumented tests on three emulators (52 on API 28 and API 36 and 21 on the 16 KB image; no failures; 3 skipped: `CameraSetupTest` step 3 on each emulator, which has no front camera) all passed. **Nobody has typed with their eyes yet.** The CI emulators show no face, so the instrumented tests select keys with a click. A click calls the same action as a completed dwell (`gazeTarget` and `clickable` share the key's `onSelect`); dwell itself is covered by TP-UNIT-04 and `GazeTargetOnDeviceTest`.

**Local JVM tests** (pure Kotlin, no Android) in `:core:engine`:

| Test class | Tests | Covers |
|---|---|---|
| `GreekRulesTest` | 17 | **TP-UNIT-06:** tonos on every vowel that takes it and dialytika on ι and υ, as the NFC forms; a mark a letter cannot carry; final sigma before a space, punctuation and Done, never inside a word or for capital Σ, and turned back when the word goes on; Delete removes a composed letter whole; upper case drops the tonos and keeps the dialytika |
| `KeyboardControllerTest` | 40 | **TP-UNIT-07:** every letter of both alphabets on the keys; Level A only when every main key fits on one page; at Level B every letter in at most two selections from twelve cells; pages and *More*; Shift, Accent, Language, Clear (asks first) and Cancel (asks only when the text changed); word suggestions; passwords masked and without suggestions; web-address symbols; automatic capitals; the maximum length; no typed text in any key's description |
| `TextBufferTest` | 9 | Editing at the end; the maximum length; a surrogate pair removed whole; the current word; `toString` reveals only the length |
| `PredictorTest` | 9 | Most frequent words with the prefix first; typed capitals followed; Greek matching that ignores accents and the form of sigma |
| `LexiconFilterTest` | 8 | Parsing of the pinned word lists; English and Greek acceptance rules; blocked words never accepted |
| `TypingMetricsTest` | 10 | Minimum string distance in code points; the MSD error rate; words per minute; selections per character; timing from the first change to the last; only corrections that removed text are counted; a trial reveals no text |
| `AdaptiveGridFitTest` | 5 | The key grid fitted to the screen at the recommended pitch |

**Android unit tests:** `TypingPhrasesTest` (4, `:feature:keyboard`): a practice block of 5 and three blocks of 10 per language; short, lower-case, unique phrases; every word passes the lexicon filter; every phrase can be typed exactly at both levels. `TextEntryCoordinatorTest` (6, `:app`): one request at a time; a new request cancels the open one; a cancelled caller closes the keyboard; a pending request reveals no text. `SettingsCodecTest` gains a test that a settings file from Phase 3 keeps eye control on.

**Instrumented tests** on the three emulators:

- `KeyboardTest` (6): typed text returns to its field; a password is masked and the window is secure (`FLAG_SECURE`) only while the password keyboard is open; Cancel asks before discarding changed text; the practice texts are cleared when their screen closes; the typing test measures an exact phrase as error-free; **TP-PRIV-06**, the canary test (§7).
- `CameraSetupTest` step 5 (ADR-022): with a calibration saved, the background session starts the camera; turning eye control off asks first, stops the camera, hides the pause button and keeps the calibration; turning it on starts the camera again.

**Two test faults fixed during the phase.** Run 48424847825 failed two tests on every emulator, and the screens they printed show the app behaving correctly. (1) `ScreenDriver.awaitCondition` slept in a loop. Under the v2 Compose test APIs, recomposition and effects run only when the test advances the clock, so after step 5 saved a calibration, the camera session could not start while the test waited for it. It now uses `ComposeTestRule.waitUntil`, which runs pending work and advances the clock frame by frame. (2) The practice test matched the text *Empty*, which all four cleared fields show; it now finds the message field by its label. With both fixes, every instrumented test passed on the 16 KB emulator in run 48535903849, whose other emulator job failed on a download error before compiling (PROJECT_PLAN §8.5 item 6).

**Typing pilot (TP-UX-02):** procedure, templates and the G4 analysis in `docs/PILOT_PROTOCOL.md` §6. Not yet run.

### 3.5 Phase 5 implementation and results

**Where the results come from.** CI run 49802061438 (commit `ca16ab5`, 16 December 2026): the build, 350 JVM tests (no failures; 1 skipped: TP-REPLAY-01, for want of traces), lint (8 warnings, all about newer versions of tools and libraries), the privacy audits (TP-PRIV-01 with `INTERNET` added, TP-PRIV-02 and TP-PRIV-05), the R8 release build and 16 KB alignment (TP-REL-02) passed, and 146 instrumented tests on the API 28 and API 36 emulators passed with no failures (73 per emulator; 4 skipped, listed below). **Nobody has browsed with their eyes yet.** As in Phase 4, the CI emulators show no face, so the screen tests press the browser's own buttons with a click, which calls the same action as a completed dwell. **Correction, Phase 8:** these tests missed that the phone's own keyboard could open over the page after a tap by the app (PROJECT_PLAN §8.9, item 28). The spike had asked whether the input method was active, on pages that nobody had tapped yet. Phase 8's test with the pointer alone looks at the keyboard itself.

**Local JVM tests** in `:core:engine` and `:core:data`:

| Test class | Tests | Covers |
|---|---|---|
| `NavigationPolicyTest` | 14 | **TP-UNIT-08:** https only; `http:` typed addresses upgraded, cleartext links refused with a reason; `intent:`, `file:`, `content:`, `javascript:`, `data:`, `mailto:`, `tel:` and unknown schemes refused in any letter case, with leading spaces and percent-encoding; addresses typed without a scheme; text that is not an address is refused, as there is no search engine (ADR-030) |
| `PageElementParserTest` | 13 | **TP-UNIT-09:** malformed and oversized results, missing fields, hostile addresses and names holding HTML or script; invalid entries dropped; names shown as plain text and shortened |
| `JsLiteralTest`, `ScriptResultTest`, `ScriptValuesTest` | 5, 4, 7 | Typed text passed to page scripts only as an escaped JSON literal (quotes, line ends, `</script>`, surrogate pairs, Greek); script results read without trusting their shape |
| `BookmarkTest`, `BookmarkStoreTest` | 3, 8 | Only https bookmarks; at most `Bookmark.MAX_BOOKMARKS`; titles shortened; saved only on request; delete-all removes them (with `CalibrationStoreTest`) |

`SettingsTest`, `SettingsCodecTest` and `DataStoreSettingsRepositoryTest` gain the Safe Browsing setting, off by default (ADR-032).

**Instrumented tests** in `:feature:browser`, 47 per emulator, on a local HTTPS test server whose certificate authority only the test APK trusts (ADR-035):

| Test class | Tests | Covers |
|---|---|---|
| `BrowserSecurityTest` | 16 | **TP-INST-06** (every hardening value of ARCHITECTURE §11 on the tab's WebView, Media Integrity API disabled included) and **TP-SEC-01 to TP-SEC-09**: expired, wrong-site and self-signed certificates refused and a refused sub-resource leaving the page usable (01); links, redirects and a form post to other apps, local content and cleartext refused (02); no bridge object visible to pages (03); files, assets and `content:` never open (04); mixed content not loaded (05); camera, microphone and location requests refused (06); Safe Browsing off by default and on only by the user's choice (07); renderer crash and kill survived (08); downloads, file fields, cleartext and new windows refused (09) |
| `PageActionsTest` | 5 | A tap presses a button with trusted events; typed text replaces field text in English and Greek; a password field is never read but can be typed into; lists; page up and down |
| `BrowsingDataTest` | 2 | **TP-INST-07 (WebView part):** Clear browsing data removes cookies, site storage and cache; **TP-PRIV-06 (WebView part):** a canary typed into a page is found in no file and no log |
| `BrowserScreenTest` | 8 | **TP-INST-09:** the browser screen driven through its own buttons |
| `R7SpikeTest`, `TestServerProbeTest` | 14, 2 | The R7 spike (ADR-029) and the test server's certificates |

**Skipped, by design:** `CameraSetupTest` step 3 on both emulators (no front camera); on API 28, `safeBrowsingFollowsTheUsersChoice`, because WebView 69 reports Safe Browsing off while the device's user has not opted in (Chromium `AwSettings`, tag 69.0.3497.100), and `aRendererCrashOrKillIsSurvived`, because WebView renders pages in the app's own process on that image, so a renderer crash cannot be survived there (the test's own check; TP-SEC-08 is shown on API 36). Both pass on API 36.

**16 KB page-size emulator** (informational job): its runs are cut short when Android's low-memory killer ends the test process (`lowmemorykiller: Kill 'com.example.eyeaccess.test' … min watermark is breached`), while it also ends many system apps. The emulator has 2 GB of memory (`hw.ramSize = 2G` from the "Pixel 2" profile, printed in run 49802061438). In run 49790821763 the app's 21 tests passed (1 skipped: no front camera) and the browser tests stopped after 2 (323 kills of all processes); in run 49802061438 both modules stopped after 2 tests (129 kills). This is the emulator running out of memory, not a 16 KB page-size fault; the app's native libraries pass the alignment check (TP-REL-02). It stays open until a device or an emulator with more memory runs the browser tests at 16 KB (risk R5).

**Found by these tests and fixed** (PROJECT_PLAN §8.6): reopening a page let tests act on the old one; a hidden bar over the toolbar caught every tap; WebView's Media Integrity API exposed `window.android` to pages on API 36.

**Device procedures and pilot:** TP-PRIV-04 (network capture, `docs/DEVICE_TESTS.md` D-8), TP-PRIV-07 (transfer check, D-9), the recents check (D-10, ADR-033) and the browsing pilot TP-UX-03 (`docs/PILOT_PROTOCOL.md` §7). None has been run.

### 3.6 Phase 6 implementation and results

**Where the results come from.** CI run 50596638915 on commit `890c395`, which holds the final Phase 6 code (its own change was to the CI workflow only). JVM: 399 tests, no failures, 1 skipped (TP-REPLAY-01, no traces). Emulators: 175 tests, no failures, 4 skipped. On API 28: `:app` 29 (1 skipped), `:core:ui` 11 and `:feature:browser` 47 (2 skipped). On API 36: `:app` 30 (1 skipped), `:core:ui` 11 and `:feature:browser` 47. The skipped tests are the camera-frames step on both emulators, which have no front camera, and, on API 28's WebView 69, the Safe Browsing check (the device's user has not opted in) and the renderer-crash check (pages render in the app's process), as in Phase 5. Lint: 9 warnings, all about newer versions (Gradle, Kotlin, activity-compose, MediaPipe Tasks Vision and the target API level). TP-PRIV-01, -02 and -05, the R8 release build and TP-REL-02 passed. **Nobody has used scanning, head control, the gesture switch or Quick answers with a real face.** The CI emulators show no face, so the `:core:ui` tests write synthetic pointer samples, which exist only inside the test, and the `:app` tests press the controls with a click. TP-REPLAY-01 is still skipped, for want of recorded traces.

**Local JVM tests** in `:core:engine`, `:core:data` and `:feature:settings`:

| Test class | Tests | Covers |
|---|---|---|
| `ScanningControllerTest` | 12 | **TP-UNIT-12 (scanning):** reading-order rows, also for targets of different heights whose centres align; the first step after a restart 1.5 times longer; the Select bar never highlighted, and a row's highlight covering the whole row; a row, then its items, then a restart at the top; an ignored row returns to the rows after two passes; holding keeps the highlight and gives a full step afterwards; 6 targets or fewer one at a time; a row with one target selected directly; the highlight follows its target when the layout moves and restarts when the target goes; disabled targets skipped; a clock that starts again skips no step |
| `PursuitDetectorTest` | 7 | **TP-UNIT-12 (pursuits):** Pearson correlation; orbits travel clockwise on screen; following one target selects that target only; a still gaze or noise selects nothing; a mirrored or rotated camera image selects nothing rather than the wrong target; nothing during the refractory time; a lost face empties the window |
| `HeadControlAndDriftTest` | 8 | **TP-UNIT-13** (5 tests) and **TP-UNIT-14** (3 tests, the last on synthetic traces) |
| `FaceGazeTrackerTest` | 3 new (6 in all) | TP-UNIT-13 and -14 inside the tracker: head control needs a neutral pose and is never eye gaze; frames keep only the gesture blendshapes; drift correction moves the eye pointer only while it is on |
| `GestureAndRestTest` | 9 | **TP-UNIT-15** (4 tests), **TP-UNIT-16** (3 tests), the splitting of long speech (TP-UNIT-17) and the Phase 6 settings limits (TP-UNIT-18) |
| `VoiceChoiceTest` | 5 | **TP-UNIT-17** |
| `SettingsCodecTest` | 4 new (14 in all) | **TP-UNIT-18** in the settings file |
| `DwellTimeFormatTest` | 1 new (3 in all) | Scanning step times keep their quarter seconds in English and Greek number formats |
| `ReplayTest` | changed | TP-REPLAY-01 also replays each trace with drift correction, causally: each validation target is corrected with what was learned from the targets before it. Skipped without traces |

**Instrumented tests:**

| Test class | Tests per emulator | Covers |
|---|---|---|
| `ScanningOnDeviceTest` (`:core:ui`) | 6 | **TP-INST-10** |
| `ControlMethodsTest` (`:app`) | 8 | **TP-INST-11** |
| `AccessibilityChecksTest` (`:app`) | 1, run on API 36 only | **TP-A11Y-01, automated part** (ADR-043): from a fresh install, every screen that can be reached by touch without a calibration is checked with the Accessibility Test Framework, the checks behind Accessibility Scanner: first at WARNING level, which writes every finding to the log, then at ERROR level, which fails the test |

**Accessibility Test Framework results.** In run 50596638915, `AccessibilityChecksTest` passed on API 36: no errors on the 14 screens it reached (onboarding, Home, Camera setup, Calibration, Try the keyboard, the typing test, Privacy, About, Settings, Control methods, Head control, Facial gesture switch, Quick answers, and the browser with no page open). Quick answers, which failed in run 50335351434, had no finding. The warnings were the low text contrast of controls that were disabled at that moment: 2.49:1 for the Scroll up button, disabled while a screen is at its top, on 12 screens; 2.41:1 for a calibration button; and 2.41:1 for four browser toolbar buttons with no page open. They are accepted under WCAG 2.x (ADR-043). The 16 KB emulator gave the same findings.

**Found by these tests and fixed** (PROJECT_PLAN §8.7): a dwell toggle registered its gaze target with the wrong call, which stopped the build (`bbec1ab`); lint reported the key-dispatch override as a restricted API (`cb5269c`); the empty answer display of Quick answers gave a screen reader nothing to read (`da81df5`).

**16 KB page-size emulator** (informational job): in run 50596638915, `:app`'s 30 tests passed (1 skipped, no front camera), the accessibility checks included; they had failed there too in run 50335351434. The browser tests ended again with "Process crashed" after one test, and the device log recorded 163 low-memory kills during the job, the cause found in Phase 5 (§3.5). `:core:ui` defines no 16 KB device, so its tests run only on API 28 and API 36.

**Device procedures and studies:** D-11 (Accessibility Scanner on the screens CI cannot reach, TalkBack, large fonts, contrast in use), D-12 (Switch Access and Voice Access) and D-13 (the Phase 6 modes with a real face) in `docs/DEVICE_TESTS.md`, and the study with intended users in `docs/STUDY_PROTOCOL.md` (§8.2). None has been run.

### 3.7 Phase 7 implementation and results

**Gates before Phase 7.** No device, pilot or study results arrived after Phase 6, so no result in §3.1 to §3.6 changed, and Gates G2 to G6 stay not assessed (PROJECT_PLAN §8.8).

**Where the results come from.** CI run 51128375353 on commit `0b75af1`, 22 December 2026. JVM: 437 tests, no failures, 1 skipped (TP-REPLAY-01, no recorded traces yet). Emulators: API 28 and API 36, 201 tests, no failures, 4 skipped (`CameraSetupTest` step 3 on both, for want of a front camera; on API 28 the Safe Browsing opt-in and renderer-crash tests, which that image's WebView 69 cannot run); 16 KB emulator, 80 tests, no failures, 1 skipped. Lint: 20 warnings, all about newer versions of libraries, build tools or the target API level (more than in Phase 6 because lint now also checks the spike build and the spikes' own modules). TP-PRIV-01 (the app, the spike build, the keyboard spike and the camera probe), TP-PRIV-02 and TP-PRIV-05 (148 production Kotlin files), the R8 release build and TP-REL-02 passed. **Nobody has used either spike with a real face.** In TP-SPIKE-02 the gaze samples are scripted inside the test, and the camera is a stand-in that only records whether it runs. In TP-SPIKE-03 the keys are pressed with a click.

**Local JVM tests:**

| Test class | Tests | Covers |
|---|---|---|
| `PointDwellTest` (`:spike:pointer`) | 16 | **TP-SPIKE-01:** one tap per fixation, at its mean point; a new dwell for every tap; noisy samples do not re-arm a second one; nothing before the dwell time, without a point or with unusable tracking; bar targets; while paused only Resume can be selected, and pausing by dwell does not resume by itself |
| `PointerAvailabilityTest` (`:spike:pointer`) | 8 | **TP-SPIKE-01:** the pointer runs only with the settings loaded, eye control on, the camera permission, a calibration that fits the screen (or a head centre), no scanning, the screen on and no EyeAccess screen open |
| `PointerGesturesTest` (`:spike:pointer`) | 4 | **TP-SPIKE-01:** scroll strokes through the middle of the screen, in the right direction; no tap off the screen |
| `FieldPolicyTest` (`:spike:keyboard`) | 9 | **TP-SPIKE-01:** every password type masked, secure and without suggestions; address, e-mail, number, phone, date and no-suggestions fields without suggestions; an unknown field type treated as plain text; nothing learned, whatever a field asks |
| `KeyboardControllerTest` (`:core:engine`) | 1 new | The number of rows that shows the grouped main keys on one page |

**Instrumented tests:**

| Test class | Tests | Emulators | Covers |
|---|---|---|---|
| `SystemPointerServiceTest` (`:spike:pointer`) | 10 | API 36 | **TP-SPIKE-02** |
| `GazeInputMethodTest` (`:spike:keyboard`) | 10 | API 36 | **TP-SPIKE-03** |
| `KeyboardLayoutTest` (`:app`) | 3 | API 28 and API 36 | **TP-INST-12** |

**Measured on the emulators** (Pixel 2 profile; printed by the tests):

| What | Result |
|---|---|
| Spike A: a tap | One tap at the point looked at, after 867 ms of looking with a dwell time of 600 ms |
| Spike A: Turn off | Off after 2,463 ms of looking; it needs 900 ms of dwell, and the emulator dropped frames during the test |
| Spike A: the bar | All 8 buttons stay in place with and without the status line |
| Spike A: what the installed service asks for | Capability 32 only (perform gestures), no event types |
| Spike B: the window | 19 keys, all on one page; 1,421 of 1,920 px high (74 %) |
| Spike B: network | The app requests one permission, AndroidX Core's signature permission; Android refuses it a socket (`EPERM`) |
| TP-INST-12: the app's keyboard | All 19 keys stay in place while the text grows from 0 to 110 characters (API 28 and API 36) |
| TP-INST-12: the compact keyboard | 19 keys on one page, 405 dp high, keys at least 75 dp apart (API 28 and API 36) |

**TP-SPIKE-04, the camera while no activity of the app is visible** (the informational `camera-probe` job, 157899825434, of the same run):

| Step | What ran | Expected | API 36 (Android 16, build BE2A.250530.026.F3) | API 37.2 (Android 17, build CE4A.260930.018) |
|---|---|---|---|---|
| A | Control: nothing of the probe | Refused | Refused at opening (`CAMERA_DISABLED`) | Refused at opening (`CAMERA_DISABLED`) |
| 1 | The probe's accessibility service on, the Home screen in front | Frames, if Android passes the camera on (ADR-045) | **81 frames in 3 s** | **87 frames in 3 s** |
| B | Control: the service off again | Refused | Opened, then ended with error 4 (`ERROR_CAMERA_DEVICE`); no frame | Refused at opening (`CAMERA_DISABLED`) |
| 2 | The probe's keyboard shown for a field of another app | Frames, if Android passes the camera on (ADR-045) | **89 frames in 3 s** | **88 frames in 3 s** |
| C | Control: the keyboard hidden, the Home screen in front | Refused | Opened, then ended with error 4 (`ERROR_CAMERA_DEVICE`); no frame | Refused at opening (`CAMERA_DISABLED`) |

**Answer: on both images Android let an app use the camera while it showed no screen, both when its accessibility service was on and when its keyboard was shown.** The answer counts under ADR-045's rules: both emulators had a front camera, the probe held the camera permission, and all three controls were refused. The process state agrees: in steps 1 and 2 Android listed the camera among the probe's capabilities (`C` in `curCapability=LCMNFUAT`), and in controls B and C it did not.

On API 36, controls B and C ended differently from the others: the camera opened, and then closed with error 4 before any frame. This was read as Android's refusal, not as a fault of the emulated camera. The camera worked again in step 2, between the two controls. Android's camera service also checks an app's access a second time, when the pictures start, and if the app no longer has it, ends the stream with this error ("Camera access permission lost mid-operation"; `CameraService.cpp`, `Camera2ClientBase.cpp` and `Camera3Device.cpp`, read in LineageOS's copy of Android 16, because the official source could not be reached). An app that lost its access a few seconds earlier can still open the camera, which fits controls B and C, and one that never had it cannot, which fits control A. The device's own log was not kept, so this reading is an inference.

What the probe does not show: what a phone maker's Android does, whether Android's camera indicator shows (both D-14), or Android 9 to 15. It opens the camera directly, so Spike A's own camera session (CameraX and the face model) has not yet run in an accessibility service with a real camera.

**Found by these tests and by the review, and fixed:** PROJECT_PLAN §8.8.

**16 KB page-size emulator** (informational job): for the first time every test of both modules passed: `:app`'s 33 (1 skipped, no front camera) and all 47 of `:feature:browser`. The emulator still has 2 GB of memory (`hw.ramSize = 2G`). Its low-memory killer ended 399 processes during the job, but none of the running tests; in the two earlier Phase 7 runs (168 and 239 kills) it had ended the app's process during its tests. So the browser's code runs on 16 KB pages, on an emulator, in one run. The job stays informational, and a 16 KB device is still to be tested (R5).

**Device procedure:** D-14 (both spikes and the camera probe on a test phone) in `docs/DEVICE_TESTS.md`. It has not been run.

### 3.8 Phase 8 implementation and results

**Gates before Phase 8.** The instruction for Phase 8 starts with the owner's device, pilot and study results and with their open decisions. The reply was "Continue", without any of these, so each of its fields was read as "none yet" or "not decided" (PROJECT_PLAN §8.9). No result in §3.1 to §3.7 changed, and Gates G2 to G6 stay not assessed.

**Where the results come from.** CI run 52566583198 on commit `25b8fec`, 29 December 2026. JVM: 486 tests, 0 failures, 1 skipped (`ReplayTest.replaysRecordedTraces`, which needs recorded traces). Emulators, debug build: API 28 and API 36, 147 and 172 tests, 0 failures, 3 and 1 skipped; 16 KB emulator, 130 tests, 0 failures, 1 skipped. Lint: 24 warnings, no errors. The audits TP-PRIV-01, -02 (libraries and native code) and -05 (163 production Kotlin files), the App Bundle check, the notices check and the checks of the policy pages and store texts passed. Release build: the table below.

**No phone, and no living face.** The release build has run only on emulators. The face that two of them see is a still portrait. It shows that the way from the camera to the face model works in the release build; it says nothing about eye control.

**Tests of the code** (debug build):

| Test class | Tests | Runs on | Covers |
|---|---|---|---|
| `LabelFitTest` (`:core:engine`) | 8 | JVM | **TP-UNIT-19** |
| `PursuitPanelLayoutTest` (`:core:engine`) | 4 | JVM | **TP-UNIT-20** |
| `KeyboardRoomTest`, `AdaptiveGridFitTest` (`:core:engine`) | 5, 1 new | JVM | **TP-UNIT-21** |
| `NavigationPolicyTest` (`:core:engine`) | 2 new | JVM | **TP-UNIT-08:** the website shown for an address: without the page, with a port that is not the usual one, and with whole parts left out at its front only |
| `NoticeTextTest` (`:app`) | 7 | JVM | **TP-REL-04:** how a long notice is divided into sections and pages, with every word kept |
| `BookmarkStoreTest`, `FramePacingTest` | 1 new each | JVM | The error for a damaged file quotes nothing from the file; the reason why a processor could not start the face model names classes only |
| `LabelsTest` (`:app`) | 3 | API 28, API 36, 16 KB | **TP-INST-13:** the labels of the keyboard, also of what stands in the place of *Speak*, of Quick answers and of the rest reminder |
| `LineHeightTest` (`:core:ui`) | 1 | API 28, API 36 | **TP-INST-13:** the height of a line in the phone's larger type |
| `WholeWordsTest` (`:app`) | 3 | API 28, API 36, 16 KB | **TP-INST-13:** every screen of the app on a small phone, and the place of the pause button (ADR-023) |
| `ButtonLabelTest` (`:core:ui`) | 2 | API 28, API 36 | **TP-INST-13:** a word stays whole in a button narrower than the word, in the app's four button styles and at twice the type size; the lines of a long label are centred |
| `ScreenRoomTest` (`:core:ui`) | 3 | API 28, API 36 | **TP-INST-19:** room for the content of every screen, upright and sideways, also with the *Select* bar; the title that keeps out of the pause button's way |
| `KeyboardLayoutTest` (`:app`) | 2 new (5 in all) | API 28, API 36, 16 KB | **TP-INST-12** on a phone held sideways, and always keys on small screens, in large type and with speech |
| `KeyboardTest` (`:app`) | 1 new | API 28, API 36, 16 KB | A half-typed text is still there when Android rebuilds the screen, and gone when the app is closed (ADR-027) |
| `NoticesTest` (`:app`) | 2 | API 28, API 36, 16 KB | **TP-REL-04:** every text of the register is in the app; a long text is read page by page |
| `AppNavigationTest` (`:app`) | 1 new | API 36, 16 KB | ADR-048: the app turns Content Capture off (only that the call is made) |
| `AppNavigationTest` (`:app`) | 1 new | API 28, API 36, 16 KB | ADR-054: the app's window can never have the phone's keyboard |
| `GazeInteractionControllerTest`, `GazeTargetOnDeviceTest` (`:core:ui`) | 2 new, 1 new | JVM; API 28, API 36 | ADR-023: the pointer pauses and resumes; the button answers again only after a look elsewhere, and a blink is none; after a pause by touch the pointer can only resume, with one and a half dwells; in scanning mode only the Select bar and the pause button answer |
| `SpeechSessionTest`, `VoiceChoiceTest` (`:core:engine`) | 11, 1 new | JVM | **TP-UNIT-17:** the connection to the speech engine, and languages named with two letters or with three (ADR-041) |
| `SettingsTest` (`:core:model`), `ControlMethodsTest` (`:app`) | 2 new, 1 new | JVM; API 28, API 36, 16 KB | **TP-INST-11:** setting up head control turns eye control on, and head control that is not kept goes back to what was before; *Control methods* says when eye control is off, and turns it on (ADR-022); an earlier test now also checks that *Try the keyboard* says why its keys are small with head control (ADR-037) |
| `CameraSetupTest` (`:app`) | 1 new | API 28, API 36, 16 KB | **TP-INST-14:** the app keeps the screen on while there is a pointer, also a paused one, and only then (ADR-022) |
| `EyeCalibrationTest` (`:app`), `ValidationMetricsTest` | 6, 1 new | API 28, API 36, 16 KB; JVM | **TP-INST-15, TP-UNIT-11:** whole calibrations with a synthetic eye, and the rule of ADR-053 |
| `PointerAloneTest` (`:app`) | 11 | API 28, API 36, 16 KB | **TP-INST-16:** the app with the pointer alone |
| `ScreenRotationTest` (`:app`) | 1 | API 28, API 36, 16 KB | **TP-INST-17:** a phone flipped straight from one landscape side to the other |
| `AccessibilityChecksTest` (`:app`) | 4 (3 new), each on 25 screens (14 in Phase 7) | API 36, 16 KB | **TP-A11Y-01**, from Phase 8 also on the notices, the keyboard, and the typing test with its question and its results, and in all four colour schemes; too little contrast now fails the test (ADR-043) |
| `OverPagesTest` (`:core:ui`) | 1 | API 28, API 36 | **TP-A11Y-03:** what lies over a web page can be seen on a white, a black and a grey one, in all four colour schemes (ADR-052) |
| `ScreenChangeOnDeviceTest` (`:core:ui`), `GazeTargetRegistryTest` | 3, 1 new | API 28, API 36; JVM | *Back* still answers to the pointer after one screen has made way for another in an animation, when for a moment both have a *Back*. No fault had been seen; the register of targets no longer depends on the order in which Compose lays the two out |
| `BrowserScreenTest`, `SiteLabelTest` (`:feature:browser`) | 9 new, 2 | API 28, API 36, 16 KB | **TP-INST-09:** page names after Back, Forward and Reload; notices, questions and a new tab's page read with Up and Down, and questions answered; a page whose process ended; browsing with the pointer alone; no window of the phone after a tap by the app, and the gaze keyboard for a touched field (ADR-054); the buttons beside the page in a low window (ADR-008); the website's name on the address button |
| `PageActionsTest` (`:feature:browser`), `PageElementParserTest` | 2 new each | API 28, API 36, 16 KB; JVM | ADR-029: a transparent checkbox, round button and list are listed and chosen, a hidden trap field and a transparent button are not; a checkbox or round button that only its label works is chosen through the label, without following a link in it; whether a place lies inside an element |
| `WhatWebsitesReceiveTest` (`:feature:browser`) | 1 | API 28, API 36, 16 KB | **TP-PRIV-08** |

**Tests of the release build** (`:releasecheck`; ADR-049). `scripts/release_check.py` takes the App Bundle, lets bundletool make and install the APKs that Google Play would deliver to that device, and then operates the app by touch through what accessibility services see:

| Test | What it does | Not on |
|---|---|---|
| `ScreensTest` (2) | Every screen that needs no calibration, first in English, then in Greek through the app's own language setting and after a restart; types a word on the keyboard in that language; runs the Accessibility Test Framework on every page of every screen (TP-A11Y-01) | API 28 and API 30: the Greek half needs Android 13 |
| `KeyboardTest` (3) | Types and takes suggestions in English and Greek; a half-typed text stays when the device is turned and turned back (ADR-027); types the canary of TP-PRIV-06 | |
| `SettingsTest` (2) | A setting survives a restart, *Delete all data* removes it; the screen stays open when the device is turned | |
| `SpeechTest` (3) | **TP-INST-18:** typed words and a quick answer reach a speech engine of the test's own, also after its process has ended and with a voice that was installed while the app was in the background | |
| `UpdateTest` (2) | The script installs the app over itself between the two tests, while it waits in the background; it opens again, with its setting (ADR-049) | |
| `CameraTest` (1) | Permission, camera session, frames counted. Then *Use the GPU* on the tester panel: the app must say that the CPU took over, and go on (ADR-006). The camera closes when the app leaves the screen | |
| `CalibrationTest` (1) | A whole calibration, from *Calibrate eye control* to what the app says at its end (TP-INST-15). Then the script reads the stored calibration: numbers and names only, and no image anywhere | API 28, where the emulator itself fails when the camera starts |
| `HeadControlTest` (1) | **From the camera to a selection without a touch.** Eye control is turned off and head control set up with the still portrait, by touch. Then there must be a pointer, and it must open the button in the middle of Home by dwell alone (TP-INST-11; ADR-022). On the way the phone is left untouched twice, under Android's own rule: the screen must go dark without a pointer and stay lit with one (TP-INST-14) | Only where the portrait stands before a working camera: API 36 and API 37 |
| `BrowserTest` (2, and two more on API 36) | A typed address opens its secure page, the list names its links, a touch follows one and Back returns; the page's bookmark opens it again after a restart; the page stays open when the device is turned, has most of the height there, and *Area* has areas; an expired certificate is refused, and *Down* shows the rest of its notice; on API 36 also the store listing's picture of a page and the browsing session of TP-PRIV-04 (b) | |

Meanwhile the script counts the app's packets, and afterwards it searches the app's files, Android's shared folders and the device log.

**Results of the release build on the emulators:**

| | API 28 | API 30 | API 33 | API 36 | API 36 with 16 KB pages | API 37 |
|---|---|---|---|---|---|---|
| Android, WebView | 9, 69 | 11, 83 | 13, 109 | 16, 133 | 16, 133 | 17, 149 |
| Tests | 13 passed, 1 not measured | 15 passed | 16 passed | 19 passed | 16 passed | 17 passed |
| First cold start | 1,464 ms | 943 ms | 1,483 ms | 1,335 ms | 1,140 ms | 1,459 ms |
| Camera session | not measured | 20 s, 261 frames | 20 s, 355 frames | 600 s, 10,104 frames | 20 s, 565 frames | 20 s, 331 frames |
| Face in the picture | not measured | not found | not found | found | not found | found |
| Opened by the head pointer, without a touch | – | – | – | "Try the keyboard" | – | "Try the keyboard" |
| Left untouched under Android's own rule (TP-INST-14) | – | – | – | dark within 13 s without a pointer; still lit after 45 s with a paused one | – | dark within 13 s without a pointer; still lit after 45 s with a paused one |
| Frames per second, camera / processed | not measured | 12 / 11 | 17 / 16 | 26 / 17 | 28 / 28 | 24 / 14 |
| Frames received / processed / dropped | not measured | 474 / 464 / 8 | 680 / 638 / 41 | 15,957 / 10,400 / 5,553 | 1,086 / 1,077 / 8 | 1,043 / 628 / 410 |
| Delay: median / 95th percentile / highest | not measured | 113 / 226 / 564 ms | 82 / 202 / 510 ms | 118 / 189 / 412 ms | 17 / 59 / 145 ms | 138 / 252 / 583 ms |
| Packets while the browser was closed | 0 in 13 min | 0 in 25 min | 0 in 37 min | 0 in 49 min | 0 in 38 min | 0 in 39 min |
| Packets once it was used (control) | 184 | 130 | 166 | 149 | 133 | 100 |
| A whole calibration (TP-INST-15) | – | no result: "Too few dots could be measured" | no result: "Too few dots could be measured" | called "The pointer hardly follows your eyes": 4.1 cm (8.9°) from the targets, 12 of 12 measured; saved, and found again after a restart | no result: "Too few dots could be measured" | called "The pointer hardly follows your eyes": 4.1 cm (9.0°) from the targets, 12 of 12 measured; saved, and found again after a restart |
| What it left in storage | – | no calibration is stored | no calibration is stored | calibration.json has 1,688 bytes: 63 numbers and these names: 0.8.2-phase8, LINEAR, LINEAR_HEAD, RING_MEAN, ROTATION_0 | no calibration is stored | calibration.json has 1,683 bytes: 63 numbers and these names: 0.8.2-phase8, CENTRE, LINEAR, LINEAR_HEAD, ROTATION_0 |
| Typed text in files or log | none in 3 files, 2,691,730 bytes of log and all of `/data` | none in 2 files, 1,788,180 bytes of log and all of `/data` | none in 3 files, 8,933,524 bytes of log and all of `/data` | none in 4 files, 22,298,222 bytes of log and all of `/data` | none in 4 files, 20,642,868 bytes of log and all of `/data` | none in 4 files, 40,755,993 bytes of log and all of `/data` |
| Camera image in storage | not measured | none; 3 files, the largest 502 bytes | none; 4 files, the largest 502 bytes | none; 5 files, the largest 435,792 bytes | none; 5 files, the largest 452,592 bytes | none; 5 files, the largest 368,336 bytes |
| After an update | the app starts at Home | the app starts at Home | the app starts at Home | the app starts at Home | the app starts at Home | the app starts at Home |
| Expired certificate | expired.badssl.com was refused | expired.badssl.com was refused | expired.badssl.com was refused | expired.badssl.com was refused | expired.badssl.com was refused | expired.badssl.com was refused |
| Followed link | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies | Link: View cookies, from https://www.gov.uk/help to https://www.gov.uk/help/cookies |
| Page still open on the turned device, and its height | yes, 1017 of 1080 px | yes, 1017 of 1080 px | yes, 957 of 1080 px | yes, 957 of 1080 px | yes, 957 of 1080 px | yes, 955 of 1080 px |
| Screens checked, English / Greek (pages) | 20 / 0 (108) | 21 / 0 (111) | 21 / 16 (224) | 21 / 16 (226) | 21 / 16 (224) | 21 / 16 (226) |

- **The camera on older versions.** On API 28 the emulator itself fails when an app starts the camera ("FATAL | Unknown format: 0x18" in its own log), so the camera test and the storage and crash checks after it could not be measured there. Every other test and check passed. On API 30, API 33 and the 16 KB emulator the camera works, but it shows the emulator's own pattern instead of a face, and the app rightly finds none.
- **Eye tracking on real hardware is not shown.** The face is a still portrait. The face model runs on the main processor; asked for the graphics processor, every emulator falls back to it (the app's own panel says: "The GPU failed (MediaPipeException), so the CPU took over."). The speeds are those of a virtual machine.
- **From the camera to a selection without a touch (TP-INST-11).** On API 36 and API 37 eye control was turned off and head control set up with the portrait, by touch. That gave a pointer, and after the last touch the pointer opened "Try the keyboard" by itself. The portrait holds still, so this shows that the chain works from the camera to a selection; it says nothing about how well a person can aim. **The screen (TP-INST-14):** with Android's screen timeout at 15 seconds and nobody touching the phone, the screen went dark within 13 seconds without a pointer, and was still lit after 45 seconds with a paused one.
- **Whole calibrations (TP-INST-15).** In the app, with a synthetic eye that looks at each target, a calibration ran to its end on all three emulators and was saved: all 12 check targets measured, the pointer 0.04 cm from them, the calculation done in 50 to 91 ms. A quick recalibration brought a pointer that was 1.31 cm off to 0.00 cm. In the release build, with the emulator's camera, on API 30, API 33 and API 36 with 16 KB pages, without a face, the app ended with "Too few dots could be measured"; on API 36 and API 37, with the still portrait, it had a result and said itself that the pointer hardly follows the eyes. **None of this says how well a living eye can be followed.**
- **With the pointer alone (TP-INST-16, TP-INST-09).** In the eleven tests of `PointerAloneTest` the pointer selected 113 to 116 controls on each emulator, and 18 in `browsingNeedsNoTouch`; nothing was touched after the start. **Flipped over (TP-INST-17):** Android kept the screen on API 28, API 36 and the 16 KB emulator. The calibration was used on its own side only.
- **Network, TP-PRIV-04 (a):** the packets are counted for the app's own user ID while its screens, keyboard, camera and face model are in use and the browser is not. The control count shows that the counter works: it rose as soon as a page was opened.
- **Network, TP-PRIV-04 (b)**, API 36 only: after visits to en.wikipedia.org and www.gov.uk, *Clear browsing data* and Home, the app opened no new connection in 313 s. 85 packets were recorded during the session, to 2 names. This is one session on one emulator; D-8 repeats it on a phone.
- **Storage, TP-PRIV-03:** after the camera session (10 minutes on API 36, 20 seconds elsewhere) no file of the app was a picture or a video, and none was as large as a small camera frame, apart from two that do not come from the camera: the face model that ships with the app, and the start-up file that Android itself writes for an app (`.art`, the largest file in the table).
- **Accessibility, TP-A11Y-01:** no error in either language. On API 30 and API 33 the tool warns about the contrast of *Back*: it estimates 3.41:1 to 3.54:1. The release check measures the same words in the picture and finds at least 21:1. The estimate takes the grey edge of thin letters for their colour. All other warnings are about the contrast of controls while they are inactive, for which WCAG 2.1 sets no minimum.
- **Followed link:** on every emulator the browser listed the links of https://www.gov.uk/help, followed *View cookies* to https://www.gov.uk/help/cookies, and later opened a page again from its bookmark.
- **Permissions of the installed app:** CAMERA, INTERNET and the app's own signature permission. On API 37 Android adds `ACCESS_LOCAL_NETWORK` by itself to apps that have INTERNET and target an earlier version (ADR-004).
- **Size on the device:** base (7,085,317 bytes), x86 (23,847,405 bytes) on API 28; base (9,997,573 bytes), x86_64 (20,689,404 bytes) on API 30, API 33, API 36, API 36 with 16 KB pages, API 37.

**The App Bundle** (build job): 42,654,191 bytes, `PAGE_ALIGNMENT_16K`, English and Greek in every download (547 texts in both languages), and 18 of 18 screen classes keep their name. bundletool estimates downloads of 14.1 MB for arm64-v8a, 13.0 MB for armeabi-v7a, 15.2 MB for x86_64 and 15.9 to 16.0 MB for x86.

**The labels (TP-INST-13).** On all three emulators no word is broken and no label is cut: `WholeWordsTest` read the layout of 464 to 468 English and 465 to 469 Greek texts, and of 269 to 272 Greek texts at Android's largest type size, and the pause button covered no other control on any of 28 screens. `LabelsTest` drew every key and quick answer on small phones: 8 answers, the smallest type 10.1 dp for "Νέα βαθμονόμηση"; 232 keys, the smallest type 10.0 dp for "αντιμετωπίσουμε"; none was shortened. On a phone held sideways the keyboard shows 15 keys at a time on 592 × 336 dp and 8 on 520 × 296 dp (TP-INST-12).

**Which ways through the app the tests go to the end.** The calibration's fault (PROJECT_PLAN §8.9, item 24) had stood behind the screen's first page since Phase 3, and no test had gone further. So every way through the app was listed, and those that no test followed to the end got a test:

| Way | Followed to its end by | With the pointer alone |
|---|---|---|
| Welcome, *Home*, every screen and back | `AppNavigationTest`, `ScreensTest` | Several screens: `PointerAloneTest`; one, from a camera picture: `HeadControlTest` |
| Camera permission and *Camera setup* | `CameraSetupTest`, `CameraTest` | Android's question needs a touch |
| Calibration, quick recalibration, accuracy check | `EyeCalibrationTest`, `CalibrationTest` | Calibration: `PointerAloneTest` |
| Setting up head control | `HeadControlTest` | `PointerAloneTest` |
| Scanning, and a gesture as its switch | `ScanningOnDeviceTest` | `PointerAloneTest` |
| Pause and resume; rest reminder | Pause: `GazeTargetOnDeviceTest` | `PointerAloneTest` |
| Typing, suggestions, passwords, leaving with half-typed text | `KeyboardTest` in both builds | A word: `PointerAloneTest` |
| Typing test; selection test | Typing test: `KeyboardTest` | Selection test: `PointerAloneTest` |
| Quick answers | `ControlMethodsTest` | `PointerAloneTest` |
| Browsing | `BrowserScreenTest`, `BrowserTest` | `BrowserScreenTest` |
| Settings, language, eye control off and on, *Delete all data* | `AppNavigationTest`, `ControlMethodsTest`, `CameraSetupTest`, `SettingsTest` | `PointerAloneTest`; the language only by touch |
| Turning the phone | `SettingsTest`, `KeyboardTest`, `BrowserTest`, `ScreenRotationTest` | – |
| Speech | `SpeechTest`, with a speech engine of the test's own, because the emulators have no offline voice | – |

In all these tests but `HeadControlTest` the pointer comes from the test and not from a face.

**Found by these tests and by the review, and fixed:** PROJECT_PLAN §8.9. Three finds are the gravest. **Until Phase 8, no release build could have tracked anyone's eyes**, because the release build had been built in every phase but never run. **No calibration could finish, in any build since Phase 3**, because no test had gone past its first page. **And whoever paused with the eyes could not resume with them, in any build since Phase 3**, because every test had paused by touch.

**What the release check does not show:**

- a phone maker's Android, a real camera, a living face, TalkBack or Switch Access in a person's hands, or the app as Google Play delivers it (D-15);
- **eye control.** The head pointer opened a button with a picture whose head never moves. That shows that the camera, the face model, the pointer and the dwell work together in the release build. It does not show that a person can aim, with the head or with the eyes;
- the graphics processor: the face model runs on the main processor unless a tester chooses otherwise (ADR-006), and no emulator can use the graphics processor for it, so the model has never run there;
- what needs a living eye: a pointer that follows the eyes, and a calibration that is of use;
- real speed. The frame rates and delays above are those of an emulator without a graphics card.

**Device procedure:** D-15 in `docs/DEVICE_TESTS.md`. It has not been run.

## 4. Accuracy and performance

### 4.1 Metric definitions

Following Holmqvist et al. (2012):

- **Accuracy:** the Euclidean distance between the estimate and the target centre. It is averaged over the stable part of each validation fixation and reported per target, as median and mean.
  - In centimetres, using the display's physical pixel density.
  - In degrees, as atan(error / viewing distance), using the estimated distance.
- **Precision (RMS-S2S):** √(mean of squared distances between successive samples) during a fixation, in cm and degrees.
- **Data loss:** the proportion of samples with no valid estimate (face lost, eyes closed, low confidence).
- **Processing latency:** from analyzer entry to `GazeSample` emission (ARCHITECTURE §7).
- **Text entry** (ADR-028), with P the presented phrase, T the transcribed text and IS the input stream:
  - WPM = ((|T| − 1) / S) × 60 / 5, with S the seconds from the first character entered to the last (as given by Wobbrock and Myers, 2006);
  - KSPC = |IS| / |T|, as a measure of performance (Soukoreff and MacKenzie, 2001; 2003). It differs from KSPC as an a priori characteristic of a technique (MacKenzie, 2002). EyeAccess counts every selection except Done and reports it as *selections per character*;
  - MSD error rate = MSD(P, T) / max(|P|, |T|), with MSD the minimum string distance (Soukoreff and MacKenzie, 2001);
  - not corrected error rate = INF / (C + INF + IF) (Soukoreff and MacKenzie, 2003, as restated by Arif and Stuerzlinger, 2009). It needs the input stream, which EyeAccess does not record (ADR-015). With INF = MSD(P, T) and C = max(|P|, |T|) − MSD(P, T), it is never above the MSD error rate, so TP-UX-02 uses the MSD error rate as its upper bound. Corrective effort is reported as the number of selections that removed text.
- **Workload and usability:** NASA-TLX; SUS. The SUS design target is ≥ 70; it is our target, not a literature claim.

### 4.2 Accuracy protocol (Phase 3 pilot and later)

| ID | Test | Conditions | Records |
|---|---|---|---|
| TP-ACC-01 | Calibration (9 points) and validation (12 separate points) | Phone on a mount at 30–40 cm, portrait, good indoor light, no glasses | Accuracy per target and per region; overall median and mean |
| TP-ACC-02 | Precision and data loss during the validation fixations | As TP-ACC-01. Phase 3 shows each validation target for 1.5 s and discards the first 400 ms; the 3-second fixations first planned would double the length of validation | RMS-S2S; data loss |
| TP-ACC-03 | Conditions | Lighting (bright, dim, backlit; measured with a lux meter where available); glasses on or off; portrait or landscape; mounted or hand-held | The TP-ACC-01 and TP-ACC-02 metrics for each condition |
| **TP-ACC-04** | **Head roll and distance limits** | Distance 25, 35 and 45 cm; head roll 0°, about ±5° and about ±10° (the model card states an 8° limit); small yaw. One calibration at 35 cm, then the accuracy check (which changes nothing) at each position | How accuracy and data loss degrade; whether the positioning check warns correctly |
| TP-ACC-05 | Stability over time | 10 minutes of use after calibration, measured with the accuracy check; then a quick 5-point recalibration and a final check | Accuracy at 0, 5 and 10 minutes; recovery after recalibration |
| TP-ACC-06 | Fairness (stratified analysis) | Optional, consented self-description, e.g. wearing glasses and age band. Skin tone only with explicit consent, using a published scale chosen by the study lead. | Metrics reported by group; no individual published |

**Gate G3** uses TP-ACC-01 to TP-ACC-03 and TP-UX-01 (PROJECT_PLAN §4). The session procedure and result templates are in `docs/PILOT_PROTOCOL.md`.

### 4.3 Performance

| ID | Phase | Test | Pass criterion |
|---|---|---|---|
| TP-PERF-01 | 2 | fps, processing latency (median and p95) and landmark presence rate on every matrix device, over 5 minutes in lab conditions | Reference mid-range device: **≥ 20 fps median; ≤ 70 ms median; ≤ 120 ms p95; landmarks in ≥ 95 % of frames** (Gate G2). Other devices: recorded. |
| TP-PERF-02 | Optional | End-to-end latency, from a light change to the cursor response | Needs a high-speed camera. **Out of scope unless that equipment is available**; documented as not run otherwise. |
| TP-PERF-03 | 2 | 30-minute soak with tracking active | No crash; memory stable (no upward trend); thermal-status timeline and battery drop recorded |
| TP-PERF-04 | 8 | Startup time and frame timing | Recorded; regressions over 10 % investigated. In Phase 8 only the first start on the emulators was recorded (§3.8), which says nothing about phones. Frame timing with Macrobenchmark needs a device (ADR-049) and was not run |
| TP-PERF-05 | 2 | GPU and CPU delegate comparison | The faster stable delegate is the default; fallback verified. Until phones have been measured (D-5), the default is the CPU (ADR-006) |

The Phase 2 measurements are read from the tester panel on the Camera setup screen, which keeps them in memory only. Step-by-step procedures and a results template are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md): D-5 covers TP-PERF-01 and TP-PERF-05, and D-6 covers TP-PERF-03. In Phase 2, latency runs to the face result rather than to a `GazeSample`, which arrives in Phase 3.

---

## 5. Usability and accessibility

| ID | Phase | Task | Measures |
|---|---|---|---|
| TP-UX-01 | 3 | **Grid selection with the cursor visible:** 3 × 6 grid (phone), 2 × 4 grid (for G3 fallback a) and the adaptive grid; 30 prompted targets each. **Then a 2-minute reading passage** with the dwell targets visible but not prompted, to measure Midas-touch false activations. From Phase 8 the cells and the text begin below the gaze pause button, which lay over two of the cells: at 3 × 6 a cell is about 1.9 cm high on a phone of 411 × 914 dp, and about 1.1 cm on one of 360 × 640 dp (computed). | Correct selections (%), time per selection, false activations per minute while reading. G3 requires ≥ 90 % correct on 3 × 6. These closed-loop results are compared with the open-loop TP-ACC-01 errors to test the sizing rule and the cursor-steering hypothesis (feasibility report §2.3). |
| TP-UX-02 | 4 | **Text entry by gaze** with the typing test screen: frozen phrase sets in English and Greek (`TypingPhrases`: a practice block of 5 and three blocks of 10 per language; lower case, no punctuation), over two sessions. Procedure in `docs/PILOT_PROTOCOL.md` §6. | WPM, selections per character (KSPC), MSD error rate (the upper bound of the not corrected error rate, §4.1), corrections; NASA-TLX (Hart and Staveland, 1988), reported as the Raw TLX (Hart, 2006), and SUS (Brooke, 1996). G4 (proposed rule, protocol §6.5): in each language, at least 70 % of participants reach a Block 3 mean of ≥ 3 WPM and ≤ 5 % MSD error rate. |
| TP-UX-03 | 5 | **Ten browsing tasks without touch:** (1) open a site by typing its address; (2) follow a named link; (3) scroll to find a fact; (4) go back; (5) open a new tab; (6) switch tabs; (7) add a bookmark; (8) open a bookmark; (9) type into a site's search field; (10) use the links list to open a link | Task completion (G5: ≥ 8 of 10), time, errors, assistance needed |
| TP-UX-04 | 3–6 | 20-minute session comfort | Breaks taken, self-reported eye strain and fatigue, recalibrations needed |
| TP-A11Y-01 | 1, 6, 8 | **Automated, from Phase 6:** the Accessibility Test Framework on every screen the API 36 emulators reach without a calibration (`AccessibilityChecksTest`, ADR-043). From Phase 8 in all four colour schemes. **Manual:** Accessibility Scanner on the other screens, TalkBack, contrast in use and the largest font scale (device procedure D-11) | No framework errors; low contrast only on inactive controls (WCAG 2.x 1.4.3 and 1.4.11); no unresolved critical findings in D-11 |
| TP-A11Y-02 | 1, 6, 8 | Every screen fully operable with **Switch Access** and **Voice Access**, including the first-run route (feasibility report §5.2), and alongside eye control (device procedure D-12) | All flows completed |
| TP-A11Y-03 | 8 | **Over web pages (ADR-052).** The pointer, the scanning highlight, the frame of an area and an outlined button are drawn over a white page, a black one and the grey with the same contrast to both colours, in all four colour schemes (`OverPagesTest`) | The two colours of the pointer and the highlight differ by at least 9:1. Of the pointer at least 200 dp² have 3:1 or more against the page (its ring alone has 264), and of the highlight and the frame a line of 2 and 1.5 dp all round. The outlined button looks the same whatever the page |

---

## 6. Security tests (Phase 5 unless stated)

Gate G5 requires zero failures in TP-SEC-01 to TP-SEC-09.

| ID | Test | Method | Pass criterion |
|---|---|---|---|
| TP-SEC-01 | Certificate errors are never bypassed | Local HTTPS test server (OkHttp's `mockwebserver3` with `okhttp-tls`, test code only; ADR-035) with an expired certificate, a self-signed certificate and a hostname mismatch; a refused certificate on a page's sub-resource | Load cancelled; error page; no `proceed()` call anywhere in the code (code search) |
| TP-SEC-02 | Blocked schemes | Pages linking, redirecting and using `window.open` to `intent:`, `file:`, `content:`, `javascript:`, `data:`, `mailto:`, `tel:`; a form that posts to an `http://` address | Navigation blocked; no external app launched; no request reaches the cleartext server |
| TP-SEC-03 | No JavaScript bridge | Code search for `addJavascriptInterface`; page script checks for injected objects | None present |
| TP-SEC-04 | File and content access | Attempt to load `file:///android_asset/…`, app files and `content://` URIs | All blocked |
| TP-SEC-05 | Mixed content | HTTPS page with HTTP sub-resources | Sub-resources blocked |
| TP-SEC-06 | Web permission requests | Pages requesting the camera, microphone and geolocation | Denied; no system prompt; no permission granted to the app |
| TP-SEC-07 | Safe Browsing | WebView's own test threat, `chrome://safe-browsing/match?type=malware` (as AndroidX's `WebViewClientCompatTest` uses it), loaded with Safe Browsing off and then on (ADR-032) | Off: nothing blocked. On, where Safe Browsing starts: back-to-safety, the page before stays and the user is told; where it cannot start, only the off half applies |
| TP-SEC-08 | Renderer crash or kill | WebView's debug addresses `chrome://crash` (named for this purpose in the `WebViewClient.onRenderProcessGone` reference) and `chrome://kill` (as Chromium's `AwContentsClientOnRenderProcessGoneTest` uses both), loaded directly in a test tab | The tab replaces its WebView, says what happened and reloads when asked; the app does not crash. Only where WebView renders in a separate process: in a single-process WebView a renderer crash ends the app, and the test is skipped |
| TP-SEC-09 | Pop-ups, downloads, file chooser, cleartext | Pages with `target=_blank`, a download link, `<input type=file>` and an `http://` link | No new window; no download; chooser refused; cleartext blocked with an explanation |

---

## 7. Privacy acceptance criteria

These turn the privacy constraints of the brief into tests. A failure blocks the current gate.

| ID | Phase | Constraint (from the brief) | Test | Pass criterion |
|---|---|---|---|---|
| TP-PRIV-01 | Every phase | "Store only necessary settings"; minimal permissions | Merged-manifest audit: permissions, exported components, `allowBackup`, data-extraction rules, `debuggable` | Requested permissions are exactly:<br>• P1: no runtime, network or special permissions;<br>• P2+: `CAMERA`;<br>• P5+: `CAMERA` and `INTERNET`.<br>Any signature-level permission added by a library is listed and justified; Phase 1 has one, from AndroidX Core.<br>**From Phase 8 also on the installed release build.** There, `ACCESS_LOCAL_NETWORK` is accepted on Android 17 or later while the app targets an API below 37, because Android grants it by itself (ADR-004). Only the launcher activity is exported without a permission. A component that a library exports must require a permission that third-party apps cannot hold, and must be listed with its justification; Phase 1 has one, ProfileInstaller's receiver, which requires `android.permission.DUMP`. Backup is off. |
| TP-PRIV-02 | Every phase | No analytics; no unexpected data flows | **Dependency audit**: the resolved runtime classpath is checked against a deny-list of analytics, crash-reporting, advertising and remote-configuration groups. **Native code, from Phase 8:** `scripts/audit_native.py` reads every native library of the release build for functions that open connections and for web addresses, and its Java code for address-like texts | No match. Every finding in native code has a written reason in `config/native-audit.json` |
| TP-PRIV-03 | 2+ | "Do not save raw eye images" | **Storage audit** after a scripted 10-minute session: scan the app's data directories for image signatures (JPEG, PNG, WebP, raw buffers of frame size) | **Zero** image files or frame-sized blobs. **On the release build (Phase 8)** the check also accepts exact copies of the app's own files, compared byte by byte: MediaPipe unpacks the app's own face model into the cache, which holds nothing of the user. After a calibration it also reads the stored file, which may hold only numbers and names |
| TP-PRIV-04 | 5 | "Do not upload camera footage"; no hidden traffic | **Network audit** on an emulator with packet capture, against a baseline without EyeAccess: (a) a session with no browsing; (b) a scripted browsing session, then Clear browsing data and 5 idle minutes. Procedure: [DEVICE_TESTS D-8](docs/DEVICE_TESTS.md) | (a) No connections from the app, apart from any WebView services the platform starts, which are listed and explained. (b) Only the visited hosts, the hosts their pages load, and WebView or system services, each named; no Safe Browsing host while Safe Browsing is off (ADR-032); no new connection to the sites once every tab is closed. |
| TP-PRIV-05 | Every phase | Frames never leave `:core:tracking`; no content logging | **Code-search rules** in CI. In `:core:tracking`: no `Bitmap.compress`, file streams or network APIs. No `Log.*` calls outside the logging facade. No `addJavascriptInterface`. From Phase 5: WebView only in `:feature:browser`; no `proceed()`, remote debugging, mixed content, file access, pop-up windows, geolocation or Safe Browsing reports; no message channels or other bridges; no other app, download or window opened from the browser. | No violations |
| TP-PRIV-06 | 4+ | "Do not collect typed text"; "Do not record user activity" | **Canary test** (`KeyboardTest.aTypedCanaryIsFoundInNoFileAndNoLog`, Phase 4): type a random canary in a practice field, close the screen, then search, as UTF-8 and UTF-16, every file in the app's data directory, external cache and external files directory, and the whole device log (`logcat -d -b all`). From Phase 5, also text typed into a web page's field (`BrowsingDataTest.textTypedIntoAPageIsFoundInNoFileAndNoLog`), with WebView's own storage searched too. | The canary is found nowhere. **Not covered:** the screenshot the system keeps for the recents screen, which is outside the app's storage. EyeAccess prevents it while a password keyboard is open (`FLAG_SECURE`, every version) and, from API level 33, for the whole app (`Activity.setRecentsScreenshotEnabled(false)`, ADR-033); on API 28 to 32 the last screen may be kept. Checked by hand in [DEVICE_TESTS D-10](docs/DEVICE_TESTS.md). |
| TP-PRIV-07 | 5 (before bookmarks are stored) | "Store only necessary settings"; no unexpected copies of user data | **Transfer check**: device-to-device transfer simulated on one device with the official `test_d2d.sh` script (Android 12 or later) and, on an Android 16 QPR2 or later device that offers it, transfer to iOS. EyeAccess declares no `<cross-platform-transfer>` section, and the Auto Backup guide does not say what happens then (ARCHITECTURE §13.2). Procedure: [DEVICE_TESTS D-9](docs/DEVICE_TESTS.md) | No EyeAccess data arrives on the target device. If any does, add a rule or a `BackupAgent` that refuses the transfer, then repeat the check. |
| TP-PRIV-08 | 8 | "Do not record user activity"; the privacy policy must say what others learn | **What a website receives** (`WhatWebsitesReceiveTest`): the browser opens a page on the test's own HTTPS server, and the page loads a script from a second one. Every header of both requests is compared with a list | Only headers that browsers based on Chromium normally send. `X-Requested-With` may name the app, and `User-Agent` names the phone's model and Android version; the privacy policy says both (ADR-051). An unknown header fails the test, so a change in a new WebView version is noticed |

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

**Protocol:** [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md), draft 0.3, ready for ethics review. It has not been submitted, no participant has been recruited, and no data exists. The points below are its minimum conditions.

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
| Emulators | Pixel 2 profile, Google APIs images: API 28 (x86) and API 36 (x86_64), Gradle-managed in CI; **16 KB page-size system image** (from Phase 2); for the release build also API 30, API 33 and API 37 (Phase 8) | UI tests; 16 KB runtime test; the release build | 1, 2, 8 |
| Camera placement | At least two devices with different front-camera positions (centred punch-hole; corner) | Position-dependent error | 3 |

**Environments:**

- bright office;
- dim room;
- backlit window;
- mount on a desk;
- mount on a wheelchair or bed arm (Phase 6, with clinicians).

---

## 10. Release checklist (Phase 8, Gate G8)

**Gate G8 is not passed.** It needs every item below met and the owner's sign-off. Status on 29 December 2026, from CI run 52566583198 (§3.8). "Met on emulators" means that a phone still has to confirm it.

| ID | Item | Status | Evidence | Still missing |
|---|---|---|---|---|
| TP-REL-01 | targetSdk meets the current Google Play requirement; target-37 review done (ADR-004); Play pre-launch report reviewed | **Partly met** | The app targets API 36, which Google Play requires; the review compared every change of target 37 with the code (ADR-004). The release build also runs on Android 17 | The pre-launch report. Google makes it after the first upload (release guide §10) |
| TP-REL-02 | **16 KB:** `zipalign -v -c -P 16 4 app.apk` passes; every native library is aligned (`scripts/check_16kb_alignment.py`, by the rules of Android's page-size guide, instead of `check_elf_alignment.sh`); the app runs on the 16 KB emulator image (Android Developers, 2026d) | **Met on emulators** | The build job checks the APKs and the App Bundle (`PAGE_ALIGNMENT_16K`); the release check repeats it on the APKs it installs and runs the app on a 16 KB emulator | A phone with 16 KB pages (D-15, step 6) |
| TP-REL-03 | Release build (R8) smoke test on every device of the matrix (§9), with a face before the camera | **Emulators only** | Six emulators (§3.8). On API 36 and API 37 the app finds the face in a still portrait, and head control set up with it opens a button without a touch; on API 30, API 33 and the 16 KB emulator the camera works without a face; on these five a calibration runs to its end; on API 28 the emulator itself fails when the camera starts | **Every phone and tablet of the matrix** (D6; D-15) |
| TP-REL-04 | Third-party notices: MediaPipe NOTICE; model card terms (not for life-critical decisions) | **Met** | *Licences and notices* in the app; `scripts/third_party_notices.py` compares its register with the App Bundle on every push; `NoticesTest`; the release check opens MediaPipe's notice | Legal confirmation, if you want it, for three entries of that notice (docs/THIRD_PARTY.md §4) and for the word lists (D3) |
| TP-REL-05 | Privacy review: TP-PRIV-01 to TP-PRIV-06 pass on the release build; privacy policy published, with a link in Play Console and in the app; Data safety form and Health apps declaration consistent with it (primary policy text re-read; ADR-044 h) | **Partly met** | TP-PRIV-01 to -06 pass on the release build on emulators (§3.8). The policy is written, in the app and as web pages, in both languages; the answers are drafted ([docs/PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md)); the policy text was read again on 23 December 2026 (ADR-044) | Developer name, contact and address, publication, and the forms themselves (D8); the network audit, transfer check and recents picture on a device (D-8, D-9, D-10) |
| TP-REL-06 | Accessibility: TP-A11Y-01 and TP-A11Y-02 pass on the release build | **Partly met** | The automated part of TP-A11Y-01 passes on the release build in both languages (§3.8) | **Accessibility Scanner, TalkBack, Switch Access and Voice Access**, all by hand on a phone (D-11, D-12, as part of D-15) |
| TP-REL-07 | Store listing and in-app text: **no medical or clinical claims**; the "not an emergency or sole communication channel" statement is present; the health-app disclaimer, in the policy's own words, unless the app is declared as a medical device (ADR-044; D7) | **Met in the drafts** | `scripts/release_readiness.py` checks the sentences, the limits and a list of words that would claim too much, in both languages, on every push | Whether the disclaimer is right depends on D7. Update the description after the phone checks |
| TP-REL-08 | Owner decisions D2 and D7 resolved (PROJECT_PLAN §5) | **Not met** | – | D2 (the licence, and the trademark and store check of the name LookPilot; the application ID is decided: `io.github.xman70.browser`) and D7 (regulatory advice) |
| TP-REL-09 | Release on a closed testing track only, until Gate G6 evidence supports wider release | **Not started** | The release guide keeps to testing tracks (§11 there) | The closed test itself (D8) |

---

## 11. Traceability: requirement to test to gate

| Requirement | Tests | Gate |
|---|---|---|
| Real front-camera eye tracking (no fake demonstration) | TP-PERF-01, TP-ACC-01 to TP-ACC-05, TP-REPLAY-01 | G2, G3 |
| Dwell selection; blink never the default | TP-UNIT-04, TP-UNIT-05, TP-UX-01 | G1, G3 |
| Calibration with an honest accuracy report | TP-UNIT-02, TP-UNIT-11, TP-INST-15, TP-ACC-01 | G3 |
| No touch needed once the app is set up | TP-INST-09, TP-INST-16, TP-UX-01 to TP-UX-03 | G3, G4, G5 |
| English and Greek typing | TP-UNIT-06, TP-UNIT-07, TP-INST-12, TP-UX-02 | G4 |
| Browser: open, scroll, links, tabs, bookmarks | TP-UX-03, TP-INST-06, TP-INST-09 | G5 |
| WebView security; certificate validation never disabled | TP-SEC-01 to TP-SEC-09, TP-UNIT-08, TP-UNIT-09 | G5 |
| Local processing; no uploads; no images stored | TP-PRIV-03, TP-PRIV-04, TP-PRIV-05 | G2, G5 |
| No analytics; no typed-text collection; minimal storage | TP-PRIV-01, TP-PRIV-02, TP-PRIV-06 | G1–G5 |
| Scanning or switch alternative | TP-UNIT-12, TP-UNIT-15, TP-INST-10, TP-A11Y-02, D-13 | G6 |
| Head control, never presented as eye tracking | TP-UNIT-13, TP-INST-11, D-13 | G6 |
| Drift correction and rest reminders | TP-UNIT-14, TP-UNIT-16, TP-REPLAY-01, D-13 | G6 |
| Optional speech, off by default, on-device voices only | TP-UNIT-17, TP-INST-11, TP-INST-18, D-13 | G6 |
| Every control touch-operable and labelled | TP-INST-02, TP-INST-11, TP-A11Y-01 | G1, G6 |
| System-wide control only as an optional experiment, off by default, with explicit consent, reading no screen content and no typed text | TP-SPIKE-01 to TP-SPIKE-04, TP-PRIV-01, TP-PRIV-02, TP-PRIV-05, D-14 | G7 |
| Not claimed ready before practical accessibility testing | §8.2 studies; TP-REL-07 | G6, G8 |
| The release build works like the tested build and keeps the same privacy | TP-REL-03, TP-REL-05, TP-REL-06, TP-PRIV-01 to TP-PRIV-06, TP-PRIV-08, D-15 | G8 |
| A screen that stays on while the eyes or the head control the app | TP-INST-14, D-15 | G8 |
| A pointer and controls that can be seen on any web page, in light and dark mode | TP-A11Y-01, TP-A11Y-03, D-11 | G8 |
| Labels that can be read whole on a small screen, and room for the keys, the content and the web page on every screen | TP-UNIT-19, TP-UNIT-20, TP-UNIT-21, TP-INST-09, TP-INST-12, TP-INST-13, TP-INST-19 | G4, G8 |
| Third-party licences and notices shown to the user | TP-REL-04 | G8 |
| 16 KB and target API | TP-REL-01, TP-REL-02 | G2, G8 |

---

## 12. Schedule by phase

| Phase | Tests added |
|---|---|
| 1 | TP-UNIT-04, -05, -10; TP-INST-01, -02, -03, -07 (DataStore part); TP-PRIV-01, -02, -05; TP-A11Y-01, -02 (shell screens). Status in §3.1: the automated tests pass; TP-INST-02 and -03 are partial, and TP-A11Y-01 and -02 are not run. |
| 2 | TP-UNIT-01; TP-INST-04, -05, -08; TP-PERF-01, -03, -05; TP-PRIV-03; TP-REL-02 (alignment check on the debug and release APKs, and the tests on a 16 KB emulator). Status in §3.2: the automated tests run in CI; the device procedures (docs/DEVICE_TESTS.md) have not been run. |
| 3 | TP-UNIT-02, -03, -11; TP-REPLAY-01; TP-ACC-01 to -06; TP-UX-01, -04. Status in §3.3: the automated tests pass; the pilot has not been run. |
| 4 | TP-UNIT-06, -07; TP-UX-02; TP-PRIV-06. Status in §3.4: the automated tests pass; the typing pilot has not been run. |
| 5 | TP-UNIT-08, -09; TP-INST-06, -07 (WebView part), -09; TP-SEC-01 to -09; TP-PRIV-04, -07; TP-UX-03. Status in §3.5: the automated tests pass; TP-PRIV-04, TP-PRIV-07 and TP-UX-03 have not been run. |
| 6 | TP-UNIT-12 to -18; TP-INST-10, -11; TP-A11Y-01 (automated part); device procedures D-11 to D-13; the study in §8.2 (`docs/STUDY_PROTOCOL.md`). Status in §3.6: the automated tests pass; the device procedures and the study have not been run. |
| 7 | TP-SPIKE-01 to -04; TP-INST-12; TP-PRIV-01, -02 and -05 extended to the spike build, the keyboard spike and the camera probe; device procedure D-14. Status in §3.7. |
| 8 | TP-REL-01 to -09; TP-PRIV-08; TP-PRIV-02 extended to native code; TP-PRIV-01 to -06 on the release build; TP-PERF-04 (first start on emulators only); device procedure D-15. TP-UNIT-19, -20; TP-INST-09 and TP-INST-12 on a phone held sideways; TP-INST-13 to -19; TP-UNIT-11 extended; TP-A11Y-03. Status in §3.8 and §10. A full regression on the device matrix needs the devices (D6). |

**References:** citations in this document (Arif and Stuerzlinger, 2009; Brooke, 1996; Casiez et al., 2012; Hart, 2006; Hart and Staveland, 1988; Holmqvist et al., 2012; Istance et al., 2012; MacKenzie, 2002; Soukoreff and MacKenzie, 2001; 2003; Wobbrock and Myers, 2006; Android Developers, 2026d) are listed in full in the [feasibility report](docs/FEASIBILITY_REPORT.md#references).
