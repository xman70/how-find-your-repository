# EyeAccess

**EyeAccess** is an experimental Android app for people with severe motor disabilities. It aims to let a person **browse the web and type in English and Greek using only their eyes**, through the device's ordinary front camera, without touching the screen once the app is set up.

> **Project status: Phase 8 (testing and release) is prepared, 29 December 2026, and checked in CI (run 52566583198). Nothing has been published. There is no result from a phone: as far as this project knows, nobody has used EyeAccess with their eyes or their head yet, and eye control's accuracy has not been measured on any real face.** The release version is built and tested on emulators; what is missing before a closed test needs a phone, a Google Play account and the owner's decisions ([PROJECT_PLAN.md](PROJECT_PLAN.md) §8.9, [docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md)). The app has onboarding, home, settings, privacy and about screens, the dwell-selection engine, a **Camera setup** screen, **eye-control calibration** (nine calibration dots, twelve check dots and an accuracy report in centimetres and degrees, which can be measured again later without recalibrating), a gaze cursor with pause and resume, gaze scroll buttons on every screen, a **gaze keyboard for English and Greek** (keys sized from the calibration, letters grouped as on a phone keypad when the keys are large, Greek accents and final sigma, word suggestions, masked passwords) and an **experimental web browser** for secure (https) sites, with addresses typed on the gaze keyboard, half-page scrolling, a list of the links and controls on the visible part of the page, selection of one of six areas of the page, up to 4 tabs, bookmarks and Clear browsing data. Phase 6 added the following, all off by default (Language follows the phone), in **Control methods** and Settings:
>
> - **Scanning**: the app highlights rows of buttons, then the buttons of a row, and a switch selects. The switch can be a Bluetooth or USB switch that sends Space or Enter, the large Select bar across the screen, or an optional facial gesture (open mouth, raised eyebrows, smile or a long eye close; never an ordinary blink).
> - **Head control**: the pointer follows the head after a two-second capture of the person's neutral pose. It is always called head control, never eye tracking, and when it is first turned on, the person must select Keep head control within 20 seconds (or 12 scanning steps, when that is longer), or the pointer goes back to eye gaze.
> - **Drift correction** of the eye pointer, learned in memory from the person's dwell selections and labelled experimental; **rest reminders**; **speech** through Android's text-to-speech, on the keyboard and the links list; and **Language** (English or Ελληνικά) inside the app on Android 13 and later.
> - An experimental **Quick answers** panel: Yes, No, Help and Recalibrate move round a circle, and following one with the eyes selects it. Help only shows the word and, when speech is on, says it; it calls no one.
>
> **EyeAccess does not control other apps.** Phase 7 built two experiments to decide whether it ever should: a *system pointer* (an Android accessibility service, only in a separate `spike` build of the app) and the gaze keyboard *as an Android keyboard* (a test app of its own, without network permission). Neither is part of the app, and neither is ready for users. The decision on each is in [PROJECT_PLAN.md](PROJECT_PLAN.md) §8.8.
>
> **Phase 8** added a privacy policy and the third-party licences and notices to the app, in English and Greek, tests of the release version itself, and drafts of the store listing and of Google Play's forms. The first test of the release version found that it could not start the face model, although the test version could; that is fixed (ADR-049). Two more faults were worse. **Before version 0.8.1 no calibration could finish**, so nobody could have used eye control, and **before version 0.8.2 whoever paused with their eyes could not go on with them**. Both are fixed, and tests now follow the app's ways to their end with a synthetic pointer alone (PROJECT_PLAN §8.9, items 24 and 27; TEST_PLAN §3.8). **Do not use a version before 0.8.2-phase8.** On small phones, words were broken on keys and buttons, and the pause button covered other buttons; both are fixed (ADR-008, ADR-023). Use a phone upright: held sideways, most screens show little at a time.
>
> **Dwell remains the default way to select, and blinking is never the default.** **Eye control and head control are experimental**: they have run only against synthetic test data and CI emulators, which have no real face, so whether they are accurate and fast enough to use is unknown until the pilots in [docs/PILOT_PROTOCOL.md](docs/PILOT_PROTOCOL.md) and the study in [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md). Every control remains a standard control, operable by touch and designed for Android's accessibility services. The screens that can be reached without a calibration pass Google's Accessibility Test Framework checks on an emulator, but testing with TalkBack, Switch Access and Voice Access has not been done yet. The device procedures are in [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md).
>
> EyeAccess has **not** been tested with people with disabilities. It is **not** a medical device. It must **not** be used as a sole or emergency communication channel. Its suitability can be established only through the study with intended users in [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md), which needs ethics approval and has not been run.

## Capabilities and their state

| Capability | Status |
|---|---|
| Front-camera eye tracking (on-device MediaPipe Face Landmarker landmarks plus per-user calibration) | Face and iris landmarks (Phase 2) and calibration with the gaze cursor (Phase 3) built; **experimental**: device and pilot measurements pending. |
| Calibration with an honest accuracy report | Built (Phase 3; it can finish since version 0.8.1-phase8): accuracy, precision, data loss and recommended target size from twelve check points, and a plain warning when the pointer hardly follows the eyes; not yet measured with participants. |
| Dwell selection with a progress ring, pause/resume and adjustable dwell time; blinking is never the default click | Built (Phases 1 and 3): respond to the gaze cursor after calibration; pause keeps only Resume active (which answers to the eyes since version 0.8.2-phase8). |
| Grouped gaze keyboard for English and Greek (accents, final sigma, prediction subject to licences) | Built (Phase 4): a key per letter, or phone-keypad groups when the keys must be large; Greek tonos, dialytika and final sigma; word suggestions from the FrequencyWords lists (licence review done, legal confirmation pending); **experimental**: typing by gaze not yet measured. |
| Hardened in-app browser: address entry, scrolling, links list, zoom-to-select, tabs, bookmarks | Built (Phase 5): https only; certificate errors are never bypassed; no JavaScript bridge, file access, downloads, pop-up windows or website permissions; Google Safe Browsing off until the user turns it on; fields inside frames, and fields for dates, times and colours, cannot be filled with the pointer; **experimental**: browsing by gaze not yet tried by anyone (TP-UX-03) |
| Scanning mode, head-pointer mode (labelled as head control), drift correction | Built (Phase 6), off by default: row-then-item scanning with a hardware switch (Space or Enter), the Select bar or a facial gesture; head control with a neutral-pose capture and a keep-or-revert check; drift correction of the eye pointer; **experimental**: not yet used by anyone (D-13) |
| Pursuit Yes/No/Help panel; facial-gesture switch | Built (Phase 6), **experimental**, off by default: Quick answers by following a moving answer; the gesture switch works only in scanning mode and has a Try it screen |
| Rest reminders, text-to-speech, language choice | Built (Phase 6): reminders off by default; speech off by default and uses only voices installed on the device; Language inside the app on Android 13 and later (ADR-042) |
| Control of other apps (AccessibilityService or IME) | **Not in the app.** Two experiments (Phase 7), not ready for users: no-go for the release; afterwards the system pointer may be developed further under conditions, and the keyboard only together with it (PROJECT_PLAN §8.8) |

## Privacy commitments

These are part of the architecture and are tested (see [TEST_PLAN.md](TEST_PLAN.md) §7):

- Eye tracking runs **only on the device**. Camera images are processed in memory and are **never saved or uploaded**.
- The camera runs only while EyeAccess is visible: on Camera setup, during calibration and, once eye control is calibrated and on, on every screen, including while eye control is paused. **Settings → Use eye control** turns it off while keeping the calibration; because eye control cannot then turn itself back on, the app warns first. While the camera follows the eyes or the head, the screen stays on too, because Android counts only touches and keys as use of the phone (ADR-022). Android's camera permission can be turned off at any time.
- **No analytics, crash-reporting or advertising SDKs.** No recording of user activity, and no collection of typed text: typed text stays in memory, in the keyboard and the field it was typed for, and a canary test checks that it reaches no file or log (TEST_PLAN TP-PRIV-06).
- Only the settings that are needed are stored: preferences, calibration parameters and bookmarks. **Delete all data** is available in Settings.
- **Speech**, when the user turns it on, uses the text-to-speech engine installed on the device. EyeAccess offers only voices that the engine reports as installed and not needing the network, and it stores and logs none of the text it speaks. Whether an engine sends anything elsewhere is up to the engine, which the user chooses in Android's settings (ADR-041).
- The only network use is the built-in browser, for the sites the user opens and what their pages load. Certificate validation is never disabled. The browser saves no list of visited pages: each tab remembers its pages, for Back and Forward, in memory only. Cookies and site data stay until **Clear browsing data** or **Delete all data**. Every website can see the app's identifier, because Android's browser component sends it with each request (ADR-051). WebView's metrics upload is turned off. From Android 13, the screenshot the system keeps for the recents screen is turned off too.
- The one optional cloud service is **Google Safe Browsing**, which checks the addresses of pages against Google's lists of dangerous sites. It is off by default; only the user can turn it on, in Settings, where it is explained (ADR-032). Any future cloud feature would likewise be off by default and would need informed consent.

## Documents

| Document | Contents |
|---|---|
| [docs/FEASIBILITY_REPORT.md](docs/FEASIBILITY_REPORT.md) | Evidence-based feasibility assessment (Harvard references), MVP, risks |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Modules, data flow, interfaces, WebView hardening, privacy architecture, dependency matrix |
| [DECISIONS.md](DECISIONS.md) | Architecture decision records ADR-001 to ADR-052 (updated in Phases 1 to 8) |
| [PROJECT_PLAN.md](PROJECT_PLAN.md) | Roadmap for Phases 0–8, gates G1–G8, risk register, owner decisions, next instruction |
| [TEST_PLAN.md](TEST_PLAN.md) | Unit, instrumented, accuracy, usability, security and privacy tests; device matrix; release checklist |
| [docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) | Step-by-step procedures and a results template for tests on devices and emulators (Phase 2: permission flow, benchmark, 30-minute soak, storage check; Phase 5: network audit, transfer check, recents screenshot; Phase 6: Accessibility Scanner, TalkBack, Switch Access, Voice Access and the new modes with a real face, D-11 to D-13; Phase 7: the two experiments on a test phone, D-14; Phase 8: the release build on a phone, D-15) |
| [docs/PILOT_PROTOCOL.md](docs/PILOT_PROTOCOL.md) | The pilots (Decision D4): the Phase 3 gaze pilot (TP-ACC-01 to -05 and TP-UX-01; Gate G3), the Phase 4 typing pilot (TP-UX-02; Gate G4) and the Phase 5 browsing pilot (TP-UX-03; Gate G5): consent, procedures, result templates and analyses |
| [docs/STUDY_PROTOCOL.md](docs/STUDY_PROTOCOL.md) | The study with intended users for Gate G6 (Decision D5): a draft protocol for ethics review, with eligibility, consent and assent, safeguards, procedures, measures and analysis. **Not approved and not run** |
| [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md) | Licence review of the word lists used for word suggestions (ADR-016; the legal confirmation, decision D3, is pending) |
| [docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) | What only the owner can do before a closed test: decisions, signing key, Google Play Console, testers. **Nothing has been published** |
| [docs/PLAY_DECLARATIONS.md](docs/PLAY_DECLARATIONS.md) | Draft answers for Google Play's forms (Data safety, Health apps declaration and others), each with the code or audit that supports it |
| [docs/privacy-policy/](docs/privacy-policy/) | The privacy policy as web pages in English and Greek, made from the app's own texts. **Drafts:** the publisher's details are open |
| [docs/store-listing/](docs/store-listing/) | The store texts and four screenshots in English and Greek, the icon and the feature graphic |
| [docs/THIRD_PARTY.md](docs/THIRD_PARTY.md) | Review of the third-party licences, notices and model terms behind the app's *Licences and notices* screen |

## Repository layout

This folder is **self-contained**. The repository root holds an unrelated Python project that EyeAccess does not use or modify (ADR-002). EyeAccess is on the branch `claude/wonderful-rubin-h1p3bi`; the repository's default branch does not have this folder. From Phase 1, the Gradle project lives here: `eyeaccess/settings.gradle.kts`, `eyeaccess/app/`, `eyeaccess/core/…` and `eyeaccess/feature/…`. The Phase 7 experiments are in `eyeaccess/spike/…`; the debug and release builds of the app contain none of them. `eyeaccess/releasecheck/` holds the tests of the release build (Phase 8), and `eyeaccess/build-logic/` the project's own build plugins.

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

The release version is an Android App Bundle, `app/build/outputs/bundle/release/app-release.aab`. It is built **unsigned**; only the owner signs it ([docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md)):

```bash
./gradlew :app:bundleRelease
```

**Without building:** every CI run offers the app for tests on your own phone, ready to install, as the debug build and as a release build signed with a throwaway key ([docs/DEVICE_TESTS.md](docs/DEVICE_TESTS.md) §3).

`api28DebugAndroidTest` and `api36DebugAndroidTest` run the instrumented tests on Gradle-managed emulators with a Pixel 2 profile: API 28 (x86) and API 36 (x86_64). On an API 36 image with 16 KB memory pages they run on an emulator with 4 GB of memory, which `scripts/with_emulator.py` creates and removes (its first lines show the command), because a managed device has only 2 GB. AGP downloads the system images the first time they are used, provided their SDK licences have been accepted (in Android Studio's SDK Manager, or with `sdkmanager --licenses`). The emulators need hardware virtualisation.

**The word lists.** The build downloads the FrequencyWords 2018 English and Greek word lists (`en_50k.txt` and `el_50k.txt`) from a pinned commit and stops unless their SHA-256 values match those pinned in `feature/keyboard/build.gradle.kts`. They are shipped unmodified and credited under *About*, *Licences and notices* (CC BY-SA 4.0; [docs/LEXICON_LICENCES.md](docs/LEXICON_LICENCES.md)). They are not stored in this repository.

**The face model.** The build downloads MediaPipe's Face Landmarker model (`face_landmarker.task`, 3,758,596 bytes) from Google's model storage and stops unless its SHA-256 matches the value pinned in `core/tracking/build.gradle.kts`. The model is not stored in this repository.

**Continuous integration.** [`.github/workflows/eyeaccess-android.yml`](../.github/workflows/eyeaccess-android.yml) runs both commands on every push that changes this folder. It also runs the privacy audits in `scripts/`:

- TP-PRIV-01: the merged manifest;
- TP-PRIV-02: the dependency deny-list and, since Phase 8, the native libraries of the release build;
- TP-PRIV-05: forbidden calls in the source code.

It also builds the release version with R8, checks its manifest, contents, licences and notices and its 16 KB alignment (TP-REL-02, TP-REL-04), and then **runs the release build itself** on emulators with API 28, API 30, API 33, API 36, API 36 with 16 KB pages and API 37: every screen in both languages, typing, the browser, a camera session, and what the app stores, logs and sends (`scripts/release_check.py`; TP-REL-03, TP-REL-05 and TP-REL-06; ADR-049). The instrumented tests run on API 28 and API 36 emulators and, for information, on a 16 KB page-size emulator; there, runs were often cut short until Phase 8 gave that emulator 4 GB of memory. On API 36 the app's screens are also checked with Google's Accessibility Test Framework (TP-A11Y-01; ADR-043). The same privacy audits cover the Phase 7 experiments, whose instrumented tests run on API 36, and an informational job asks API 36 and API 37 emulators with a software front camera whether an app may use the camera while none of its screens is visible (`scripts/camera_probe.py`; ADR-045). The workflow keeps Gradle's downloaded dependencies between the runs of a branch (`actions/cache`), because Maven Central has refused its downloads with HTTP 429 (Too Many Requests). The results are in [PROJECT_PLAN.md](PROJECT_PLAN.md) §8.1, §8.2 and §8.4 to §8.9, and in [TEST_PLAN.md](TEST_PLAN.md) §3.1 to §3.8.

**Name.** Users see the app as **LookPilot** (chosen on 29 December 2026; ADR-018). `EyeAccess` was the working name, and the project, its folders and its records keep it.

**Application ID.** `io.github.xman70.browser`, chosen by the owner on 29 December 2026 (ADR-018). Nothing has been uploaded under it yet; the first upload makes it permanent. It is set in `config/publisher.json`, together with the developer's name, the privacy contact and the policy's address, which are still open ([docs/RELEASE_GUIDE.md](docs/RELEASE_GUIDE.md) §2 and §6).

## Licence

Not yet chosen. Apache-2.0 is proposed (ADR-018). Third-party components keep their own licences. MediaPipe and the Face Landmarker model are Apache-2.0, and the Face Mesh model card excludes life-critical uses.

**Change to MediaPipe.** When the app is built, EyeAccess changes one MediaPipe class: the factory that creates MediaPipe's usage logger returns MediaPipe's own no-op logger, so that no usage statistics are collected or sent. The library that would send them is left out of the app (ADR-020). This notice is given under section 4(b) of the Apache License 2.0.
