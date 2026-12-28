# EyeAccess: Phase 0 Technical Feasibility Report

**Topic:** Controlling an Android browser and on-screen keyboard with the eyes, using only the device's front camera
**Document status:** Phase 0 deliverable, version 1.1 (revised twice after self-review, see Appendix C)
**Date:** 8 December 2026
**Referencing:** Harvard (author–date). Three or more authors are cited in the text as "first author et al.". The reference list gives every author that was verified. Where the full author list could not be verified, the verified authors are followed by "et al."
**Companion documents:** [`../ARCHITECTURE.md`](../ARCHITECTURE.md), [`../PROJECT_PLAN.md`](../PROJECT_PLAN.md), [`../DECISIONS.md`](../DECISIONS.md), [`../TEST_PLAN.md`](../TEST_PLAN.md)

> **Important limitation.** This report assesses *technical feasibility*. It does not show that EyeAccess is suitable for people with disabilities. No version of EyeAccess has been tested with disabled users. It must not be presented as ready for them, as a medical device, or as a sole or emergency communication channel (see §7.4 and §8).

---

## Executive summary

**Verdict: feasible with significant constraints; proceed, with an explicit go/no-go gate after Phase 3.**

1. **Front-camera eye tracking works on phones, but accuracy limits the design.** In the published studies, phone and tablet front-camera gaze estimation reaches mean errors of about **1.3–3.2 cm** without per-user calibration or with conventional calibration (Krafka et al., 2016; Huang et al., 2017). It reaches about **0.5 cm** only with a large, Google-trained, personalised model in favourable conditions (Valliappan et al., 2020). We did not find that model as a licensable component. Results from a 2026 Android system that used MediaPipe landmarks were much worse (mean static error ≈ 390 px; Drăgoi et al., 2026). EyeAccess should therefore plan for **about 1–2.5 cm error after calibration in good conditions**, and more in difficult conditions. This planning band is our inference from the evidence, not a measured result.
2. **The user interface must adapt to accuracy, not assume it.** On a typical 6.5-inch phone (about 6.8 cm wide), an error of about 1 cm allows roughly **3 columns** of reliable targets by our sizing rule (§2.3). Larger errors allow fewer, unless users can steer a visible cursor onto targets. Phase 3 tests that hypothesis. A full QWERTY keyboard (10 keys across, about 0.7 cm each) is therefore not realistic for most users on a phone. The default keyboard will be a **large, grouped, two-step keyboard with word prediction**, and the layout will be scaled to each user's measured accuracy. Tablets allow larger layouts.
3. **Selection by dwell, with safeguards.** The default is dwell selection with visual progress feedback and an adjustable dwell time. It adds a pause/clutch mode, cooldown, target "magnetism", and two-step selection for small web links. This follows Majaranta et al. (2006, 2009), Penkar et al. (2012), Chen and Shi (2019) and Mott et al. (2017). **Blinking is never the default click**, as the brief requires and as the evidence on eyelid-gesture accuracy supports (Fan et al., 2020).
4. **Technology stack (versions verified on official sources, December 2026):**
   - Kotlin and Jetpack Compose.
   - CameraX 1.7.0 for the camera.
   - **MediaPipe Face Landmarker** (`com.google.mediapipe:tasks-vision:1.3.0`). It provides 478 landmarks including the irises, blendshapes and head pose, runs entirely on-device and is Apache-2.0 licensed.
   - A **per-user regression model** that maps those features to screen coordinates, behind a replaceable `GazeEstimator` interface.
   - Android System WebView, hardened, for the browser.
5. **Platform constraints are manageable for an in-app MVP:**
   - **minSdk 28**: MediaPipe tasks-vision requires API 28.
   - **targetSdk 36**: required by Google Play for new apps and updates from 31 August 2026.
   - **compileSdk 37**: the maximum supported by AGP 9.5.
   - The camera runs only while EyeAccess is visible. This avoids foreground-service and background-camera restrictions.
   - System-wide control through an AccessibilityService or a custom keyboard (IME) is **deferred to Phase 7 as experimental**, because of policy and background-camera uncertainties.
6. **Main risks:**
   - (R1) Real-world accuracy, especially for the intended users, may be insufficient.
   - (R2) Positioning: users need a fixed device mount. In-the-wild phone use shows the full face only about 29% of the time (Khamis et al., 2018b).
   - (R3) Results from able-bodied pilot participants may not transfer to disabled users (Istance et al., 2012).
   - (R4) First-time setup needs a caregiver or another assistive tool, because the system permission dialogs cannot be operated with gaze inside EyeAccess.
   - Also: battery and thermal load, Greek language resources and their licences, and Google Play policy for later system-wide features.
7. **MVP (Phases 1–5).** Inside EyeAccess, a user can, without touching the screen once it is set up:
   - calibrate;
   - move a gaze cursor;
   - dwell-select large buttons;
   - type English and Greek text;
   - open a website;
   - scroll;
   - select links;
   - go back and forward;
   - manage a few tabs and bookmarks.

   All processing stays on the device, and no images are stored.

---

## 1. Introduction and scope

### 1.1 Problem

People with severe motor disabilities often cannot use a touchscreen reliably. Dedicated infrared eye trackers support gaze-based communication and computer access. They are separate, comparatively expensive devices, however, and mobile phones have no infrared illumination. EyeAccess asks whether the **ordinary front camera of an Android phone or tablet** can support **web browsing and text entry by gaze alone**, with all processing on the device.

The intended users include people whose voluntary eye movements are more reliable than their hand or head movements. Some people living with ALS are an example; they were among the participants in Zhang et al. (2017) and Mott et al. (2017). Clinical characterisation of the user groups is outside the scope of this phase and needs clinical partners (see §8, R3).

### 1.2 Research questions

| ID | Question |
|---|---|
| RQ1 | Can front-camera gaze estimation provide the **accuracy, precision and robustness** that dwell selection of on-screen targets needs on phones and tablets? |
| RQ2 | Which **selection, text-entry and browsing techniques** tolerate the accuracy that can realistically be expected? |
| RQ3 | What do **Android and Google Play** allow and require (permissions, background limits, policies, API levels)? |
| RQ4 | Which **technology stack and architecture** minimise technical risk while keeping the system replaceable and testable? |
| RQ5 | What could make the project fail, how will we detect it early, and what is the **MVP**? |

### 1.3 Method and sources

- **Official technical documentation**, read directly on `developer.android.com` in December 2026:
  - the AndroidX versions table (Android Developers, 2026j);
  - the Compose BOM mapping (Android Developers, 2026n);
  - the CameraX release notes (Android Developers, 2026i);
  - the AGP 9.5 release notes (Android Developers, 2026k);
  - the built-in Kotlin migration guide (Android Developers, 2026l);
  - behaviour changes for Android 16 and 17 (Android Developers, 2026a, 2026b);
  - the target API level requirements (Android Developers, 2026c);
  - the 16 KB page-size guide (Android Developers, 2026d);
  - the foreground-service guides (Android Developers, 2026e, 2026f);
  - the accessibility-service guide (Android Developers, 2026g);
  - the WebView management guide (Android Developers, 2026h);
  - the security risks index (Android Developers, 2026m).

  We also read the Kotlin releases page (JetBrains, 2026) and the MediaPipe Face Mesh V2 model card, a PDF (Yan and Grishchenko, 2022).
- **Library source and samples:**
  - MediaPipe `FaceLandmarker.java`;
  - the official MediaPipe Face Landmarker Android sample (`libs.versions.toml`);
  - the tasks-vision manifest;
  - the Project Gameface Android build and manifest files.
- **Peer-reviewed literature**, found through the SciSpace index (more than 280 million records). For each work we checked the title, authors, venue, year and DOI, and took the quoted figures from the abstract or from a targeted extraction.
- **Policy pages on `support.google.com`.** These could not be fetched directly from the research environment. Their content was taken from search-engine summaries and is labelled **"secondary"** wherever it is used.

Appendix A lists every source with its verification status. Appendix B lists what could not be verified.

---

## 2. Feasibility of front-camera eye tracking (RQ1)

### 2.1 How camera-based gaze estimation works

An infrared eye tracker uses the pupil and corneal reflections of controlled infrared light. A phone's front camera sees only visible-light images. Two families of method exist:

- **Appearance-based estimation.** A convolutional network maps face and eye images directly to a gaze point (for example, iTracker; Krafka et al., 2016). The best results need very large training sets. The public datasets carry **non-commercial or research-only licences** (§4.3).
- **Feature (landmark)-based estimation.** A face-landmark model locates the eye corners, eyelids and iris centres. Geometric features, such as the iris position within the eye opening plus head pose, are then mapped to screen coordinates by a **per-user calibration regression**. Recent webcam systems built on MediaPipe landmarks follow this pattern (Chhimpa et al., 2024; Drăgoi et al., 2026).

Data quality is reported in three ways, following Holmqvist et al. (2012):

- **Accuracy** is the systematic offset between the true and the reported gaze position.
- **Precision** is the sample-to-sample dispersion when the gaze is fixed.
- **Data loss** is the proportion of samples with no valid estimate.

All three matter for interaction. Accuracy determines how large targets must be. Precision determines how much the cursor jitters. Data loss determines how often the cursor "freezes".

### 2.2 Evidence matrix

| Study | Setting | Calibration | Reported accuracy or quality | Assessment for EyeAccess |
|---|---|---|---|---|
| Krafka et al. (2016), iTracker / GazeCapture | Phones and tablets; more than 1,450 people; about 2.5 million frames | None, or per-user | **1.71 cm** phone and 2.53 cm tablet without calibration; **1.34 / 2.12 cm** with calibration; 10–15 fps | Strong, large-scale evidence that centimetre-level error is typical for phone appearance models. Dataset is research-only (§4.3). |
| Huang et al. (2017), TabletGaze | Tablets; 51 subjects; 4 postures; 35 gaze locations | Person-independent baseline | **3.17 cm** mean error (HoG + random forest) | Shows the effects of posture, glasses and person dependency. An older method gives the upper bound. |
| He et al. (2019) | Phone; on-device personalisation | 2–5 points | **24–26 %** better than without personalisation | A few calibration points help substantially. Supports a short calibration. |
| Valliappan et al. (2020) | Phone; near-frontal; 25–40 cm | About 30 s per user | **1.92 cm → 0.46 cm** after personalisation (about 0.7°–1.0°); best and worst participants 0.23 / 0.75 cm; **0.42 cm with the phone on a stand**, against 0.55 cm for Tobii Pro 2 glasses in the same study | Best case, from a large proprietary model in favourable conditions. We found no publicly licensable release of the model (Appendix B). Treat it as an upper bound, not a plan. |
| Chhimpa et al. (2024) | Desktop **webcam**; MediaPipe face mesh iris landmarks; 13 participants | 5 points + regression; real-time recalibration | **1.12°** with head movement, **1.3°** without; sensitive to low light and distance; moderate effect of glasses; 0.047 s per frame | The closest analogue to the EyeAccess estimator. On a phone at 35 cm, 1.3° ≈ 0.8 cm, but transfer from a desktop webcam to a phone is unproven. |
| Drăgoi et al. (2026) | **Android front camera**; MediaPipe landmarks + TFLite model; 36 students | Per-user mapping | Mean static error **390 px**, p95 **789 px**; 33 of 36 mappings accepted | Recent, realistic counter-evidence. On a typical ≈ 400 ppi screen (our assumption), 390 px ≈ 2.5 cm. Phone gaze in practice can be coarse. |
| Huang et al. (2016), PACE | Desktop webcam; 31 subjects | **Implicit**, from user interactions | **2.56°** average in an in-situ study | Calibration can be refined from ordinary selections. Supports drift correction in EyeAccess. |
| Papoutsaki et al. (2016), WebGazer | Web browser, webcam | Implicit, from clicks and cursor movement | Authors judge it "sufficient for approximating" gaze | Same principle as PACE. Coarse accuracy. |
| Khamis et al. (2018b) | 25,726 in-the-wild front-camera photos | n/a | Full face visible only **about 29 %** of the time | Hand-held use is not viable. **A mount is a requirement.** |
| Yan and Grishchenko (2022), Face Mesh V2 model card | MediaPipe model used by Face Landmarker | n/a | Intended for AR entertainment; "not intended for human life-critical decisions". Not suitable when the face is turned more than 80° away, "inclined from the vertical orientation (more than 8°)", less than 50 % visible, or too far away to rescale to 192×192. Jitter increases in poor light, noise or motion. Normalised error 2.49–2.90 % across skin-tone groups (tracking mode) | The landmarks are good enough for a regression front end, but must not underpin safety-critical communication. Head roll and distance limits must be tested (TEST_PLAN TP-ACC-04). |
| Kartynnik et al. (2019); Ablavatski et al. (2020) | Origin of the face-mesh and pupil-tracking models | n/a | 468-vertex mesh at 100–1000+ fps on mobile GPUs; pupil tracking above 50 fps on modern phones | On-device real-time performance is plausible. The models were designed for AR and puppetry, not gaze measurement. |
| Blignaut and Wium (2014) | IR tracker; three ethnic groups | Standard | Data quality varied with ethnicity, and most strongly with **operating distance** | Data quality differs between people and set-ups. Fairness and distance must be part of testing. |

### 2.3 Synthesis: what the evidence means in screen terms

**1. A realistic accuracy band.** The sources differ in device, distance, method and metric, so no single figure transfers directly. Taken together, they suggest that a calibrated, landmark-based estimator on a phone held in a mount at 30–40 cm, in good light, can plausibly reach **≈ 1–2.5 cm** mean error. Errors will be larger with poor light, glasses, head movement or a hand-held device. This is an **inference** from the evidence. Phase 3 replaces it with measurements.

**2. Geometry of a phone screen.** A 6.5-inch 20:9 display measures about **6.8 × 15.1 cm**. The table below follows from this, with about 13.5 cm of usable height.

**3. Grid capacity at different pitches (illustrative):**

| Target pitch | Grid on phone (portrait) | Needed by the sizing rule in point 4 (median offset + 2 × RMS precision) |
|---|---|---|
| 3.4 cm | 2 × 4 = 8 targets | ≲ 1.7 cm |
| 2.2 cm | 3 × 6 = 18 targets | ≲ 1.1 cm |
| 1.6 cm | 4 × 8 = 32 targets | ≲ 0.8 cm |
| 0.7 cm (QWERTY, 10 across) | 30+ keys | ≲ 0.35 cm. Only the best-case model of Valliappan et al. (2020) approaches this. |

The rule describes *open-loop* error, where the cursor is not visible or not used. With a visible cursor, users may partly compensate for a constant offset by "steering" it. Magnetism also snaps the cursor to the nearest target. Selection success may therefore exceed what open-loop error predicts. This is our hypothesis, not an established finding. Phase 3 tests it with a functional grid task (TEST_PLAN TP-UX-01), which is why Gate G3 includes one.

An 11-inch 16:10 tablet measures about 23.7 × 14.8 cm, so it fits more targets. It is usually viewed from further away, however, so each degree of error covers more centimetres.

**4. Sizing rule.** EyeAccess will **measure accuracy and precision for each user** at calibration (validation targets) and size targets from the result. As a starting heuristic, to be validated in Phase 3 and not taken from the literature:

> target pitch ≥ 2 × (median offset + 2 × RMS precision), and at least 1.2 cm.

Two findings support the principle that jitter and size interact. Spatial jitter sharply increases errors on small targets (Pavlovych and Stuerzlinger, 2009). Large buttons with short dwell times maximise accuracy when content is kept outside the clickable area (Penkar et al., 2012).

### 2.4 Factors that degrade tracking

| Factor | Evidence | Mitigation in EyeAccess |
|---|---|---|
| Face not fully visible; hand-held phone | Khamis et al. (2018b); model card | Mount required; live positioning guide; tracking-quality indicator; auto-pause when the face is lost |
| Distance | Blignaut and Wium (2014); Chhimpa et al. (2024); model card | Guide the user to 30–40 cm; estimate distance from landmarks; recalibrate when distance changes markedly |
| Low light, noise, motion | Model card; Chhimpa et al. (2024) | Positioning check; CameraX Low Light Boost where supported (Android 15+; Android Developers, 2026i); warning UI |
| Glasses | Zhang et al. (2017): gesture recognition 89.7 % without glasses, 80.4 % with; Chhimpa et al. (2024): moderate effect | Test with glasses (TEST_PLAN); larger targets if accuracy is lower |
| Head roll and pose | Model card (8° roll limit as stated); Valliappan et al. (2020): near-frontal conditions | Head-pose features in the regression; warn when outside the calibrated range |
| Device orientation | Android 16 ignores orientation locks on large screens (sw ≥ 600 dp) for apps targeting API 36 (Android Developers, 2026a) | Separate calibration profile per orientation; detect rotation and prompt recalibration |
| Fatigue and long sessions | Dwell typing studies report learning and adaptation over sessions (Majaranta et al., 2009; Tuisku et al., 2008) | Adjustable dwell; pause mode; rest reminders; quick recalibration |
| Conditions in the target population (e.g. eyelid droop, involuntary eye movements) | Not established in this phase | **Open risk R3.** Investigate with clinicians in Phase 6. |

### 2.5 Answer to RQ1

Front-camera gaze estimation on Android is **technically feasible at centimetre-level accuracy** for a seated user with a mounted device. It is **not** feasible at the near-degree accuracy of infrared trackers with off-the-shelf components. Gaze **pointing** is therefore feasible only with large, adaptive targets. Fine-grained interaction (small links, full keyboards on phones) needs interaction techniques that compensate (§3). Whether the needed accuracy is reached for real users is the project's main uncertainty. The Phase 3 go/no-go gate is designed to settle it (PROJECT_PLAN §4).

---

## 3. Interaction techniques (RQ2)

### 3.1 The Midas-touch problem and dwell selection

Eyes are used for looking. Treating every fixation as a command therefore causes unintended activations: the "Midas touch" (Jacob, 1990). Dwell time is the standard remedy, but its length trades speed against errors:

- **Majaranta et al. (2006)** found that feedback must match the dwell time, and that combined visual and auditory feedback helps.
- **Majaranta et al. (2009)** let users adjust dwell over sessions. Dwell fell from 876 ms to 282 ms and typing speed rose from 6.9 to 19.9 wpm, with errors decreasing. This was with a desktop infrared tracker.
- **Mott et al. (2017)** found that cascading dwell times, adapted to key likelihood, raised typing speed from 10.62 to 12.39 WPM. Five participants with ALS reached 9.51 WPM.
- **Penkar et al. (2012)** found that large buttons with short dwell work best when content is placed outside the activation area.
- **Chen and Shi (2019)** used two-step selection with variable dwell in a gaze browser. They reported about 50 % fewer errors and 60 % faster responses than with fixed dwell times.

**Implications.** EyeAccess will use:

- a default dwell time of about 1 s (a design default, adjustable from 0.4 to 3 s);
- a visible progress ring;
- an optional sound;
- cooldown after each selection;
- hysteresis, so that short tracking dropouts do not reset progress;
- **two-step selection** for dense content.

**Mode switching** (clutch or pause) follows the idea of Snap Clutch (Istance et al., 2008): the user deliberately switches gaze interaction off while reading or resting. In EyeAccess, a dedicated pause target suspends all selections. Resuming requires a deliberate dwell on a "resume" target.

### 3.2 Signal processing

- **Smoothing:** a One Euro filter, which adapts the cut-off to speed to balance jitter against lag (Casiez et al., 2012). The trade-off between jitter and latency is well documented (Pavlovych and Stuerzlinger, 2009).
- **Fixation detection:** dispersion-threshold identification (I-DT) (Salvucci and Goldberg, 2000). Dwell timers start only during fixations.
- **Drift correction:** implicit recalibration from confirmed selections (Huang et al., 2016; Papoutsaki et al., 2016). It updates model parameters only, never images.

### 3.3 Blinks, eyelid gestures and facial gestures

Fan et al. (2020) detected nine eyelid gestures on smartphones with **0.76** (user-dependent) and **0.69** (user-independent) overall accuracy. Twelve able-bodied participants and four with severe motor impairments took part. These accuracies are too low for a primary click. Involuntary blinks also make blink-clicking prone to the Midas touch.

**Decision:** blinks never select by default. A blink freezes the cursor briefly, so that the eyelid moving does not push it. An optional, experimental "long close to confirm" setting may be evaluated in Phase 6. It will be off by default.

Facial gestures (for example, opening the mouth in Project Gameface, or the gestures in Android Camera Switches) may serve as an *optional* switch for users who can produce them reliably.

### 3.4 Gaze gestures and smooth pursuit

- **Gaze gestures.** Dybdal et al. (2012) found that gaze gestures produced lower error rates than dwell for small targets on a phone (11 participants). GazeSpeak (Zhang et al., 2017) recognised smartphone eye gestures with 86 % accuracy, decoded with the help of a communication partner.
- **Smooth pursuit.** On hand-held devices, pursuit selection was faster than dwell, especially with many targets. Users preferred pursuits while stationary and **dwell while walking**. Gaze gestures were slower but suited contexts where accuracy matters more than speed (Namnakani et al., 2023, 24 participants).

**Implications.** Pursuit selection matches the *shape* of an eye movement to a moving target's trajectory by correlation, and correlation is unaffected by constant offsets and scale errors. It can therefore work **without calibration** and with coarse accuracy. This is our reasoning from the method, to be tested in Phase 6. It is a strong candidate for an emergency **"Yes / No / Help / Recalibrate"** panel in Phase 6. Gesture typing in the style of GazeSpeak is a candidate fallback for users whose pointing accuracy is too low. Both are classified **experimental** and are outside the MVP.

### 3.5 Text entry

| Technique | Evidence | Fit with front-camera accuracy |
|---|---|---|
| Dwell QWERTY | 6.9 → 19.9 wpm with IR trackers (Majaranta et al., 2009); 10.62–12.39 WPM (Mott et al., 2017) | Poor on phones (keys too small); possible on tablets for accurate users |
| **Grouped, two-step keys plus word prediction** | Two-step selection reduces errors (Chen and Shi, 2019); large buttons help (Penkar et al., 2012) | **Good: MVP default on phones** |
| Dasher (continuous zooming) | 2.5 → 17.3 wpm over sessions (Tuisku et al., 2008; Ward and MacKay, 2002) | Tolerant of noise; complex. Candidate for Phase 6+. |
| Dwell-free / swipe | Up to 46 wpm in a simulation with a perfect recogniser (Kristensson and Vertanen, 2012) | Needs accurate continuous gaze. Research only. |
| Gesture alphabets | 86 % recognition (Zhang et al., 2017) | Fallback for very low accuracy (experimental) |
| Switch scanning | Android Switch Access / Camera Switches (Google Accessibility Help, n.d., secondary) | Robust fallback for users unable to point (Phase 6) |

These speeds were mostly measured with infrared trackers. **Front-camera EyeAccess should be expected to be slower.** The Phase 4 target is therefore modest: ≥ 3 WPM with ≤ 5 % uncorrected errors after practice, measured as words per minute, keystrokes per character (KSPC) and the MSD error rate (Soukoreff and MacKenzie, 2001; 2003). *(Citation corrected in Phase 4: KSPC as a measured rate, |IS| / |T|, is defined by Soukoreff and MacKenzie (2001); MacKenzie (2002) defines KSPC as an a priori characteristic of a technique, the sense used for the keyboard layouts. TEST_PLAN §4.1 and DECISIONS ADR-028 give the definitions used.)* The target is a design threshold, not a literature value.

**Greek-specific requirements:**

- the 24-letter alphabet;
- tonos and dialytika (accent marks): ά έ ή ί ό ύ ώ ϊ ϋ ΐ ΰ;
- automatic word-final sigma (σ → ς).

These need a dedicated layout and prediction lexicon. The licences of candidate resources are checked in §4.3.

### 3.6 Web browsing

Web pages contain many small, densely packed links, so pointing at them directly will fail at centimetre accuracy. EyeAccess will combine three techniques:

1. **Zoom-to-select (two-step):** dwell on a region opens a magnified view with enlarged links (Chen and Shi, 2019).
2. **"Links on screen" list:** visible links are extracted into large, paged buttons.
3. **Magnetism:** the cursor snaps to the nearest interactive element within a tolerance radius.

Scrolling uses dedicated dwell zones and page-up/page-down targets, not gaze near the screen edges. Surveys of gaze on hand-held devices identify posture, occlusion and accuracy as the key barriers (Khamis et al., 2018a; Lei et al., 2023), which supports these design choices.

### 3.7 Answer to RQ2

The following tolerate 1–2.5 cm error:

- dwell with feedback, pause and cooldown;
- accuracy-adaptive large targets;
- two-step selection for links and letters;
- grouped keys with prediction.

Calibration-free pursuits and gaze gestures are valuable fallbacks, but stay experimental. Blink selection is excluded as a default.

---

## 4. Technology comparison (RQ4)

### 4.1 Gaze estimation options

| Option | On-device | Licence | Accuracy evidence | Android integration | Effort / risk | Decision |
|---|---|---|---|---|---|---|
| **MediaPipe Face Landmarker + per-user regression** | Yes | Apache 2.0 | ≈ 1.1–1.3° on a webcam (Chhimpa et al., 2024); coarse on Android (Drăgoi et al., 2026) | Official Android Tasks API (`tasks-vision` 1.3.0, minSdk 28); `detectAsync` LIVE_STREAM API verified in source | Medium / medium | **Selected for MVP** |
| Custom appearance-based CNN (iTracker-like) through LiteRT/TFLite | Yes | Model is ours, but training-data licences are restrictive (§4.3) | 1.3–1.7 cm (Krafka et al., 2016); 0.46 cm best case (Valliappan et al., 2020) | Custom model; more native code | High / high | **Research track** behind `GazeEstimator`, after the MVP |
| Commercial mobile gaze SDKs | Varies | Proprietary | Not evaluated in Phase 0 | Vendor SDK | Unknown cost and privacy terms | Not evaluated; may be compared later |
| Classical OpenCV pupil detection | Yes | Mixed | Generally less robust in visible light (not reviewed in depth) | Native libraries | High / high | Rejected |
| Head pointer (Gameface approach) | Yes | Apache 2.0 | Smartphone head pointing: 0.61 bps throughput with motor impairments (Cicek et al., 2020) | Same Face Landmarker pipeline | Low / low | **Alternative input mode** for users with head control. Always labelled as head control, **never as eye tracking.** |
| External IR eye tracker | n/a | Proprietary | Highest accuracy (e.g. Tobii Pro 2 glasses, 0.55 cm; Valliappan et al., 2020) | USB/Bluetooth, vendor-specific | n/a | Outside the brief, which asks for the front camera |

### 4.2 Application stack

| Concern | Options considered | Choice and reason |
|---|---|---|
| Language and UI | Kotlin + Compose; Kotlin + Views; cross-platform frameworks | **Kotlin + Jetpack Compose** (Compose BOM 2026.12.00, which maps to Compose UI 1.13.1 and Material3 1.5.0; Android Developers, 2026n). First-class Android APIs (CameraX, WebView, accessibility) without bridging; declarative UI suits dynamic target sizing. |
| Camera | CameraX; Camera2 | **CameraX 1.7.0** (`ImageAnalysis`, RGBA output, `ImageProxy.toBitmap()`, `ResolutionSelector`, deterministic frame-rate API; all verified in the release notes: Android Developers, 2026i) |
| Browser engine | Android System WebView; Custom Tabs; embedded third-party engine | **WebView + AndroidX Webkit 1.18.0** (Android Developers, 2026j). Custom Tabs run in another app's UI, so EyeAccess cannot overlay or control them with gaze. A third-party engine was not evaluated and would enlarge the app. Hardening follows the WebView management guide and the Android security risks index (Android Developers, 2026h, 2026m); see ARCHITECTURE §11. |
| Persistence | DataStore; Room | **DataStore 1.3.0** with kotlinx.serialization: small documents (settings, calibration, bookmarks). No relational needs in the MVP. |
| Dependency injection | Manual; Hilt (needs annotation processing) | **Manual container.** AGP 9's built-in Kotlin does not support kapt (Android Developers, 2026l), so Hilt would need KSP. A few singletons do not justify it. |
| Build | AGP 9.5.3, Gradle 9.6.0, JDK 17, Kotlin 2.4.21 | Compatibility is documented: AGP 9.5 supports up to API 37 and needs Gradle ≥ 9.6.0 and JDK 17 (Android Developers, 2026k). Declaring the Kotlin compose, serialization or JVM plugins at a version aligns the built-in Kotlin Gradle plugin to that version (Android Developers, 2026l). Kotlin 2.4.21 (released 8 October 2026) is preferred to 2.5.0 (released 2 December 2026) for maturity. The 2.4 line is supported until 3 December 2027 (JetBrains, 2026). See DECISIONS ADR-005. |

### 4.3 Data and language-resource licences

| Resource | Licence (as found) | Verification | Consequence |
|---|---|---|---|
| MediaPipe (code and Face Landmarker) | Apache 2.0 | Repository licence and model card (primary) | Can be bundled. Keep the NOTICE and the model card's intended-use limits. |
| GazeCapture dataset | Research purposes only (README) | Secondary (search summary) | Not usable to train a distributable model without permission |
| MPIIFaceGaze | CC BY-NC-SA 4.0 | Secondary | Non-commercial and share-alike. Unsuitable for a model we might distribute widely. |
| ETH-XGaze | Code CC BY-NC-SA 4.0; dataset terms unconfirmed | Secondary | Treat as non-commercial until verified |
| Greek Hunspell dictionary (el_GR) | Tri-licence GPL / LGPL / MPL (packager metadata) | Secondary | MPL may allow bundling the unmodified file. **Legal review needed.** |
| FrequencyWords (OpenSubtitles-derived lists, including Greek) | Code MIT; content CC BY-SA 4.0 | Secondary | Attribution and share-alike apply to derived word lists. **Legal review needed.** |

**Implication.** The MVP's landmark-plus-regression design needs **no** third-party gaze training data, which is a strong licensing advantage. Before Phase 4, word-prediction resources must be cleared, or built from material with compatible licences.

*Phase 4 update (ADR-016).* The lexicon licences were reviewed from the projects' own files ([LEXICON_LICENCES.md](LEXICON_LICENCES.md)). EyeAccess uses the FrequencyWords 2018 English and Greek lists, unmodified and with attribution; it does not use the Hunspell dictionaries or wordfreq. A legal confirmation (decision D3) is still needed before public release.

### 4.4 Prior art

- **Apple iOS 18 Eye Tracking** (announced May 2024) uses the front camera and on-device machine learning, with Dwell Control for selection. Setup takes seconds, and the device should rest on a stable surface about 1.5 ft from the face (MacRumors, 2024, secondary). It shows that a platform vendor judged front-camera gaze control viable for accessibility, with a mount and dwell. Both choices match ours.
- **Android:**
  - **Camera Switches** turns facial gestures (looking left, right or up; smiling; raising the eyebrows; opening the mouth) into switches for Switch Access. Google notes that it **cannot be used together with other apps that use the camera** (Google Accessibility Help, n.d., secondary). A Camera Switches user therefore cannot use it at the same time as EyeAccess, and EyeAccess must provide its own scanning mode (Phase 6).
  - **Project Activate** and **Look to Speak** offer gesture-triggered actions and gaze-based phrase selection.
  - **Project Gameface (Android)** is open-source (Apache 2.0). An AccessibilityService and MediaPipe Face Landmarker move a cursor by head movement and trigger actions with facial gestures. Its build declares only the CAMERA permission and targets API 34. It is a precedent for Phase 7, to be re-verified for API 36/37.
- **Research prototypes:** GazeSpeak (Zhang et al., 2017) and the 2026 gaze+BCI Android system (Drăgoi et al., 2026).

---

## 5. Platform and policy constraints (RQ3)

### 5.1 API levels

| Setting | Value | Evidence |
|---|---|---|
| minSdk | **28** (Android 9) | MediaPipe `tasks-vision` declares minSdkVersion 28; the official sample uses minSdk 28. CameraX has required ≥ 23 since 1.5.0 (Android Developers, 2026i). |
| targetSdk | **36** (Android 16) | Google Play: from 31 August 2026, new apps and updates must target API 36 or higher (extension possible to 1 November 2026) (Android Developers, 2026c) |
| compileSdk | **37** | AGP 9.5 supports up to API 37 (Android Developers, 2026k) |

**Android 16 changes that apply when targeting 36** (Android Developers, 2026a):

- Edge-to-edge can no longer be opted out of.
- Predictive back is on by default: `onBackPressed` is not called and `KEYCODE_BACK` is not dispatched. Back must be handled through the AndroidX/Compose back APIs.
- On displays with smallest width ≥ 600 dp, orientation, resizability and aspect-ratio restrictions are ignored. A temporary opt-out property exists.

**Android 17 changes that will apply once we target 37** (Android Developers, 2026b):

- The large-screen opt-out is removed.
- Certificate transparency is on by default.
- Encrypted Client Hello is supported, configurable in the network security configuration.
- An `ACCESS_LOCAL_NETWORK` runtime permission is needed for LAN access. This may affect browsing to local addresses, such as a router page, and needs verification.
- Native libraries loaded with `System.load()` must be read-only.
- Background audio is hardened.

Moving to targetSdk 37 was planned for Phase 8, or earlier if Play required it. **The Phase 8 review (23 December 2026) keeps 36** (ADR-004): at target 37 an app can no longer turn off Android's Content Capture without blocking screenshots (Android Developers, 2026b; 2026ao), which outweighs the advantages for now. Local addresses in WebView then need the app's `ACCESS_LOCAL_NETWORK` permission (Android Developers, 2026ap).

### 5.2 Permissions

| Permission | Phase | Notes |
|---|---|---|
| `CAMERA` (runtime) | 2+ | A while-in-use permission. The camera runs only while an EyeAccess activity is visible. |
| `INTERNET` (normal) | 5+ | Used only by WebView, for sites the user opens and WebView's Safe Browsing |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `POST_NOTIFICATIONS` | 7 only, if ever | A camera foreground service needs type `camera` plus the CAMERA permission. Services that need while-in-use permissions **cannot be started from the background, even under the general exemptions** (Android Developers, 2026e, 2026f). |
| `BIND_ACCESSIBILITY_SERVICE` / `BIND_INPUT_METHOD` | 7 only | Held by the system to bind our services; declared on the service (Android Developers, 2026g, for the accessibility service) |
| Storage, microphone, location, contacts | Never in the MVP | Not needed. Web pages' camera, microphone and location requests are denied. |

**The first-run paradox.** System permission dialogs and Android Settings are outside EyeAccess and cannot be operated with in-app gaze. Initial setup therefore needs one of the following:

- a caregiver;
- the user's existing access method (for example Voice Access or Switch Access);
- one-time touch.

This is a deliberate MVP limitation, documented in onboarding.

### 5.3 Google Play policies (primary since Phase 7, 21 and 22 December 2026)

In Phase 0 these pages could be read only through search summaries. In Phase 7 the owner allowed `support.google.com` for the build environment, and the pages were read directly on 21 and 22 December 2026. ADR-044 quotes each requirement word for word.

- **AccessibilityService API (Phase 7 only; Google Play Console Help, n.d.a; n.d.c):**
  - Only services designed to help people with disabilities may declare `isAccessibilityTool`, and their primary purpose must be to support them. "Switch-based input systems which support people with motor impairments" is one of the examples.
  - Tools are exempt from the prominent disclosure, but complete a Play Console declaration: one core feature, the disability types served (Motor, in our case), the target users and a video of the service being enabled and used.
  - Apps without the flag must show a prominent disclosure inside the app and get affirmative consent.
  - Use of the API to "autonomously initiate, plan, and execute actions or decisions" is prohibited, with an exemption for verified tools. EyeAccess actions are always user-directed.
  - The API must not be used to work around Android's security or privacy controls, its use "must be documented in the Google Play listing", and narrower APIs must be used where they are enough (n.d.c).
- **Data safety (primary since Phase 7):** "Collect" means "transmitting data from your app off a user’s device", and data processed only on the device need not be disclosed (Google Play Console Help, n.d.b). Every app must still complete the form and link a privacy policy, and an on-device transfer to another app can count as sharing (ADR-044 f). EyeAccess processes camera frames only in memory and on the device. A privacy policy will still state this explicitly.
- **Health apps declaration (primary, Phase 7; needed in Phase 8):** every app on Google Play must complete it, also in closed testing, and one of its features to declare, "Physical Therapy and Rehabilitation", "Includes tools for those with disabilities to improve accessibility and mobility." (Google Play Console Help, n.d.j). A health or medical app that is not a regulated medical device must say so in its description, in the policy's own words (n.d.i). See ADR-044 (h).
- **The release (primary, Phase 8, 23 December 2026):** all pages quoted here were read again, unchanged. The rules for the privacy policy, the listing, release notes, test tracks, signing and application IDs (n.d.o to n.d.ad) are in ADR-044, [PLAY_DECLARATIONS.md](PLAY_DECLARATIONS.md) and [RELEASE_GUIDE.md](RELEASE_GUIDE.md). Android System WebView tells every website the application ID (Android Developers, 2026ba; ADR-051).
- **Keyboards (Phase 7 only):** the complete Developer Program Policy names neither keyboards nor input methods; its general rules on user data and spyware apply (n.d.h). Every app must respect other apps' `FLAG_SECURE` (n.d.h).
- **16 KB memory pages (primary):** "Starting February 1, 2027, if your app updates don't support 16 KB memory page sizes, you won't be able to release these updates". This applies to apps targeting API 35+ on 64-bit devices (Android Developers, 2026d). MediaPipe ships native libraries. A forum post says MediaPipe packages support 16 KB from v0.10.26, but an older GitHub issue reports misalignment. **Unverified for 1.3.0 in Phase 0; confirmed since:** the libraries of the built APKs (Phase 2) and of the App Bundle (Phase 8) are aligned to 16 KB (TEST_PLAN TP-REL-02).

### 5.4 Regulatory note (flag only)

Software marketed to compensate for a disability may fall under medical-device regulation in some jurisdictions. This was not assessed in Phase 0. **Until expert advice is obtained:**

- EyeAccess makes no medical or clinical claims;
- its store listing avoids therapeutic language;
- the model card's exclusion of "human life-critical decisions" is respected (Yan and Grishchenko, 2022).

### 5.5 Answer to RQ3

An in-app MVP needs only CAMERA and INTERNET, no foreground service and no special policy declarations. Google Play's target-API and 16 KB requirements are known and testable. System-wide control is policy-sensitive and technically uncertain, and is therefore isolated in Phase 7.

---

## 6. Hardware constraints and minimum device profile

| Constraint | Effect | Mitigation |
|---|---|---|
| No IR illumination; visible-light front camera | Lower accuracy than IR trackers; sensitive to light | Landmark features + per-user calibration; lighting checks; Low Light Boost where supported |
| Camera position (top bezel, punch-hole; differs by device and orientation) | Systematic, position-dependent errors | Calibration over the full screen; per-orientation profiles |
| Camera frame rate (often 30 fps) and resolution | Limits temporal resolution and iris detail | CameraX deterministic frame-rate API; choose analysis resolution by benchmark |
| CPU/GPU inference cost; thermals; battery | Throttling and drain during long sessions | Measure the CPU vs GPU delegate; adaptive frame rate; pause when idle; thermal-status listener |
| 16 KB page-size devices | MediaPipe native libraries must be aligned | Phase 2 alignment gate |
| Screen size | Phones limit grid capacity | Accuracy-adaptive layouts; tablets recommended where possible |
| Holding the device | Face only partly visible (Khamis et al., 2018b) | Mount required |

**Proposed minimum device profile (to be validated by benchmark in Phase 2):**

- Android 9+ (API 28), 64-bit ARM (arm64-v8a);
- front camera capable of 720p at 30 fps;
- at least 3 GB RAM (assumption);
- a stable mount at 30–40 cm.

**Recommended:** Android 13+ mid-range or better, or a ≥ 10-inch tablet.

---

## 7. MVP definition (RQ5)

### 7.1 In scope (Phases 1–5)

| Area | MVP capability | Classification |
|---|---|---|
| Setup | Onboarding with caregiver guidance; camera permission; live positioning guide (preview shown on screen only, never recorded) | Working target |
| Tracking | Front camera → MediaPipe landmarks → features → per-user regression → filtered cursor; tracking-quality indicator; auto-pause when the face is lost | Working target |
| Calibration | 9-point calibration + 12-point validation; accuracy report in cm; 5-point quick recalibration; per-orientation profiles; profile stored locally (parameters only) | Working target |
| Interaction | Dwell selection with progress ring, adjustable dwell, cooldown, hysteresis, magnetism; pause/resume target; accuracy-adaptive target sizes | Working target |
| Keyboard | English and Greek grouped two-step keyboard; space, backspace, accents, final-sigma handling; basic word prediction if licences are cleared; otherwise a frequency list we build ourselves | Working target (prediction depends on licence review) |
| Browser | Hardened WebView; address bar with gaze keyboard; open site; scroll zones; back/forward; zoom-to-select; links list; up to 4 tabs; bookmarks | Working target |
| Settings & privacy | Dwell time, target scale, high contrast, keyboard language (EN/EL; the UI follows the device language); privacy screen explaining processing; delete-all-data | Working target |

### 7.2 Out of scope for the MVP (later phases)

- Switch scanning mode; pursuit-based Yes/No panel; drift correction; text-to-speech (Phase 6).
- System-wide control through an AccessibilityService, and an IME for other apps (Phase 7, experimental).
- Appearance-based CNN estimator (research track).
- Cloud features of any kind. None are planned. Any future one would be **off by default and need informed consent**.

### 7.3 MVP success criteria

These are design targets, measured in Phases 2–5. TEST_PLAN gives the methods.

- **Pipeline (Gate G2):** landmarks present in ≥ 95 % of frames in lab conditions; ≥ 20 fps median on the reference mid-range device; processing latency ≤ 70 ms median and ≤ 120 ms p95.
- **Accuracy (Gate G3):** mounted phone at 30–40 cm. For ≥ 70 % of pilot participants:
  - **(i)** ≥ 90 % correct selections on a 3 × 6 grid, with the cursor visible. This is the functional criterion.
  - **(ii)** Median open-loop validation error ≤ 1.5 cm and RMS precision ≤ 0.5 cm.

  Criterion (ii) is deliberately looser than the conservative sizing rule in §2.3. Phase 3 data will validate or replace that rule.
- **Text:** ≥ 3 WPM with ≤ 5 % uncorrected error after practice (pilot).
- **Browsing:** ≥ 8 of 10 scripted tasks completed without touch.
- **Privacy:** zero image files written; no network traffic except to the sites the user opens and to WebView services; zero typed text in logs.

### 7.4 What the MVP will *not* claim

- That it is ready for, or validated with, people with disabilities. That requires Phase 6 studies with the intended users, with ethics approval.
- That it can replace an AAC device or serve as an emergency channel.
- Any eye-tracking accuracy before Phase 3 has measured it.

---

## 8. Technical risks (summary)

PROJECT_PLAN §6 holds the full register, with owners and triggers.

| ID | Risk | Likelihood | Impact | Early signal | Mitigation |
|---|---|---|---|---|---|
| R1 | Real-world accuracy too low for usable targets | Medium–high | Critical | Gate G3 metrics | Adaptive layouts; two-step selection; head-pointer mode; pursuit and scanning fallbacks; research track (CNN) |
| R2 | Users cannot keep a suitable position (no mount, lying down) | High | High | Data loss in pilots | Mount guidance; positioning UI; tolerance testing; caregiver set-up |
| R3 | Results from able-bodied pilots do not transfer to disabled users | High | High | First target-user sessions | Involve clinicians and target users early in Phase 6; ethics approval; do not over-claim (Istance et al., 2012) |
| R4 | First-run setup cannot be done by gaze | Certain | Medium | n/a | Caregiver flow; compatibility with Voice Access and Switch Access; clear documentation |
| R5 | MediaPipe native libraries not 16 KB aligned, or API changes | Low–medium | High (Play release) | Phase 2 alignment check | Version upgrade; contact upstream; release blocked until fixed |
| R6 | Battery drain and thermal throttling | Medium | Medium | Phase 2 30-min soak test | Adaptive frame rate; idle pause; lower analysis resolution |
| R7 | Synthetic input into WebView unreliable (focus, text insertion, Greek characters) | Medium | High | Phase 5 spike | JavaScript insertion into the focused element; links-list fallback; restrict scope |
| R8 | Greek prediction resources not licence-compatible | Medium | Medium | Licence review before Phase 4 | Build our own frequency list from compatible sources; ship without prediction if needed |
| R9 | Policy friction for system-wide features | Medium | Medium | Phase 7 policy review | Keep the MVP in-app; prepare the accessibility-tool declaration |
| R10 | Build environment: the cloud session has no Android SDK and cannot reach `dl.google.com` | Certain (today) | Medium | Observed in Phase 0 | GitHub Actions CI or a local Android Studio build (ADR-017) |
| R11 | Over-reliance on a fragile tool for communication | Medium | Critical (user safety) | Study observations | Explicit warnings; keep existing AAC and caregiver routes; never present as an emergency channel |
| R12 | Fairness: lower accuracy for some groups (e.g. glasses, skin tone, eye shape) | Medium | High | Stratified pilot analysis | Diverse pilots; report by group; adapt targets per user (Blignaut and Wium, 2014; Yan and Grishchenko, 2022) |

---

## 9. Conclusions and recommendations

1. **Proceed to Phase 1.** The concept is technically feasible as an **in-app, mounted-device, dwell-based system with accuracy-adaptive, large-target interfaces**.
2. **Treat accuracy as a measured variable, not an assumption.** Make Gate G3 binding. If it fails, re-scope towards head pointing, scanning or pursuit fallbacks, or towards the CNN research track, before investing in the browser.
3. **Build privacy in by architecture.** Frames stay in memory inside a single platform module. Algorithms run in pure-Kotlin modules with no Android, camera or network access. No analytics are used, and backups are disabled.
4. **Keep system-wide control experimental** until policy and the background-camera behaviour are verified on API 36/37.
5. **Test with intended users** as early as ethics allows. Report able-bodied pilot results as non-representative.

---

## References

**Software and data sources cited in the text (primary unless marked):**

- MediaPipe (`google-ai-edge/mediapipe`): `FaceLandmarker.java`, the tasks-vision manifest and `version.bzl`. Licence Apache 2.0. In Phase 8, at tag v1.3.0 (read 23 December 2026): `tasks/cc/core/task_runner.cc`, `tasks/cc/core/logging/factory/logging_factory.h`, `tasks/java/com/google/mediapipe/tasks/core/TaskRunner.java`, `tasks/java/com/google/mediapipe/tasks/retrieval/jni/BUILD`, `java/com/google/mediapipe/framework/jni/graph.cc` and `tasks/java/version_script.lds` (ADR-020).
- Chromium (`chromium/chromium`, main branch, read 23 December 2026): `services/network/public/cpp/cors/cors.cc` and `services/network/cors/cors_url_loader.cc`, on extra request headers across sites (ADR-051). On 24 December 2026 also `docs/security/url_display_guidelines/url_display_guidelines.md` (*Guidelines for URL Display*; ADR-030) and, at tags 69.0.3497.100 and 133.0.6943.137, the code that reports page titles: `content/browser/web_contents/web_contents_impl.cc`, `android_webview/java/src/org/chromium/android_webview/AwContents.java` and `android_webview/glue/java/src/com/android/webview/chromium/WebHistoryItemChromium.java` (ADR-031); at tag 133.0.6943.137, what a tab keeps of a page's form fields: `third_party/blink/renderer/core/html/forms/html_form_control_element_with_state.cc` and `password_input_type.cc`, and `third_party/blink/public/common/page_state/page_state_serialization.h` (ADR-051). On 27 December 2026, from the main branch, `third_party/blink/renderer/core/page/touch_adjustment.cc`, on the area around a tap in which it looks for links and controls (ADR-029).
- MediaPipe samples (`google-ai-edge/mediapipe-samples`): the Face Landmarker Android `libs.versions.toml`. In Phase 8 (main branch, read 25 December 2026) also `FaceLandmarkerHelper.kt` and `FaceLandmarkerViewModel.kt`, on the processor that the sample starts with and on threads (ADR-006).
- Project Gameface (`google/project-gameface`): Android `build.gradle`, `AndroidManifest.xml` and README. Licence Apache 2.0. In Phase 7 the manifest was read again (21 December 2026): it declares `.CursorAccessibilityService` protected by `android.permission.BIND_ACCESSIBILITY_SERVICE`, and the CAMERA permission is its only permission.
- Android Open Source Project (`aosp-mirror/platform_frameworks_base`, GitHub mirror, branch `android16-release`, read 21 December 2026): `services/accessibility/java/com/android/server/accessibility/AccessibilityServiceConnection.java`, `services/core/java/com/android/server/inputmethod/InputMethodBindingController.java`, `services/core/java/com/android/server/am/OomAdjuster.java` and `core/java/android/view/inputmethod/BaseInputConnection.java`; read on 22 December 2026, for the Back handling of ADR-047: `core/java/android/inputmethodservice/InputMethodService.java`, `core/java/android/view/ImeBackAnimationController.java` and `core/java/com/android/internal/pm/pkg/parsing/ParsingPackageUtils.java`; and, from the mirror's `main` branch (Android 16 development), `core/java/android/app/ActivityManager.java`. On 27 December 2026, for the speech engine's connection (ADR-041): `core/java/android/speech/tts/TextToSpeech.java` at the tag `android-9.0.0_r1` and in the branches `android11-release`, `android12-release` and `android16-release`; from the last two also `services/texttospeech/java/com/android/server/texttospeech/TextToSpeechManagerPerUserService.java`; and from the last one `core/java/com/android/internal/infra/ServiceConnector.java`, `core/java/android/content/ServiceConnection.java` and `core/java/android/speech/tts/TextToSpeechService.java`. Licence Apache 2.0. The mirror has no Android 17 source (ADR-045) and no camera service source; for the camera service, LineageOS's copy of Android 16 was read instead (`LineageOS/android_frameworks_av`, branch `lineage-23.0`, 22 December 2026: `services/camera/libcameraservice/CameraService.cpp`, `common/Camera2ClientBase.cpp` and `device3/Camera3Device.cpp`), a derived version, not the official source.
- AndroidX (`androidx/androidx`, androidx-main): `ComposeTestRuleExt.android.kt` and `AndroidComposeTestRuleExt.android.kt` in `compose/ui/ui-test-junit4-accessibility`, which state that the accessibility checks need API 34 or later and do not work on Robolectric, and the module's build file, which declares Accessibility Test Framework 4.1.1. Licence Apache 2.0. (Phase 6.) In Phase 8 (read 27 December 2026) also `compose/ui/ui-text/src/androidMain/kotlin/androidx/compose/ui/text/platform/extensions/SpannableExtensions.android.kt`, and `AndroidDensity.android.kt` and `fontscaling/FontScaleConverterFactory.android.kt` in `compose/ui/ui-unit/src/androidMain/kotlin/androidx/compose/ui/unit`, on the height of a line in larger type (ARCHITECTURE §10.1).
- W3C Web Content Accessibility Guidelines (`w3c/wcag`, main branch): the source text of success criteria 1.4.3, Contrast (Minimum), and 1.4.11, Non-text Contrast (`guidelines/sc/20/contrast-minimum.html` and `guidelines/sc/21/non-text-contrast.html`), read in December 2026. The published W3C Recommendation was not consulted. (Phase 6.) In Phase 8 also the source of technique C40, on two-colour focus indicators (W3C, n.d.b).
- Dataset and lexicon licence statements in §4.3. Secondary, from search summaries of the GazeCapture README, the MPIIFaceGaze dataset page, the ETH-XGaze repository, Fedora/Arch/Gentoo `hunspell-el` metadata and the FrequencyWords repository.

---

Ablavatski, A., Vakunov, A., Grishchenko, I., Raveendran, K. and Zhdanovich, M. (2020) 'Real-time pupil tracking from monocular video for digital puppetry', *arXiv preprint* (Computer Vision and Pattern Recognition), 19 June.

Android Developers (2026a) *Behavior changes: apps targeting Android 16 or higher*. Available at: https://developer.android.com/about/versions/16/behavior-changes-16 (Accessed: 8 December 2026; read again on 21 December 2026).

Android Developers (2026b) *Behavior changes: apps targeting Android 17 or higher*. Available at: https://developer.android.com/about/versions/17/behavior-changes-17 (Accessed: 8 December 2026; read again on 21 and 23 December 2026).

Android Developers (2026c) *Meet Google Play's target API level requirement*. Available at: https://developer.android.com/google/play/requirements/target-sdk (Accessed: 8 December 2026).

Android Developers (2026d) *Support 16 KB page sizes*. Available at: https://developer.android.com/guide/practices/page-sizes (Accessed: 8 December 2026).

Android Developers (2026e) *Foreground service types*. Available at: https://developer.android.com/develop/background-work/services/fgs/service-types (Accessed: 8 December 2026; read again on 21 December 2026).

Android Developers (2026f) *Restrictions on starting a foreground service from the background*. Available at: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start (Accessed: 8 December 2026; read again on 21 December 2026).

Android Developers (2026g) *Create your own accessibility service* (titled *Create an accessibility service* when read again; last updated 23 October 2026). Available at: https://developer.android.com/guide/topics/ui/accessibility/service (Accessed: 8 December 2026; read again on 21 December 2026).

Android Developers (2026h) *Manage WebView objects*. Available at: https://developer.android.com/develop/ui/views/layout/webapps/managing-webview (Accessed: 8 December 2026).

Android Developers (2026i) *CameraX release notes*. Available at: https://developer.android.com/jetpack/androidx/releases/camera (Accessed: 8 December 2026; read again on 25 December 2026).

Android Developers (2026j) *AndroidX versions*. Available at: https://developer.android.com/jetpack/androidx/versions (Accessed: 8 December 2026).

Android Developers (2026k) *Android Gradle plugin 9.5.0 release notes (October 2026)*. Available at: https://developer.android.com/build/releases/agp-9-5-0-release-notes (Accessed: 8 December 2026).

Android Developers (2026l) *Migrate to built-in Kotlin*. Available at: https://developer.android.com/build/migrate-to-built-in-kotlin (Accessed: 8 December 2026).

Android Developers (2026m) *Mitigate security risks in your app* (index of common Android security issues). Last updated 16 November 2026. Available at: https://developer.android.com/privacy-and-security/risks (Accessed: 8 December 2026).

Android Developers (2026n) *BOM to library version mapping* (Jetpack Compose). Available at: https://developer.android.com/develop/ui/compose/bom/bom-mapping (Accessed: 8 December 2026).

Android Developers (2026o) *Per-app language preferences*. Available at: https://developer.android.com/guide/topics/resources/app-languages (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026p) *TextToSpeech* (API reference). Available at: https://developer.android.com/reference/android/speech/tts/TextToSpeech (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026q) *Voice* (API reference). Available at: https://developer.android.com/reference/android/speech/tts/Voice (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026r) *Test your app's accessibility*. Available at: https://developer.android.com/guide/topics/ui/accessibility/testing (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026s) *Testing* (Jetpack Compose accessibility). Available at: https://developer.android.com/develop/ui/compose/accessibility/testing (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026t) *Make apps more accessible*. Available at: https://developer.android.com/guide/topics/ui/accessibility/apps (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026u) *Features and APIs overview* (Android 14). Available at: https://developer.android.com/about/versions/14/features (Accessed: 18 December 2026). *(Added in Phase 6.)*

Android Developers (2026v) *AccessibilityService* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026w) *AccessibilityServiceInfo* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026x) *Context* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/content/Context (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026y) *Behavior changes: all apps* (Android 9). Last updated 3 March 2026. Available at: https://developer.android.com/about/versions/pie/android-9.0-changes-all (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026z) *Foreground services in Android 11*. Last updated 16 December 2026. Available at: https://developer.android.com/about/versions/11/privacy/foreground-services (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026aa) *Background audio hardening* (Android 17). Last updated 16 December 2026. Available at: https://developer.android.com/about/versions/17/changes/bg-audio (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ab) *Behavior changes: all apps* (Android 16). Last updated 16 December 2026. Available at: https://developer.android.com/about/versions/16/behavior-changes-all (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ac) *Behavior changes: all apps* (Android 17). Last updated 16 December 2026. Available at: https://developer.android.com/about/versions/17/behavior-changes-all (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ad) *Advanced Protection Mode*. Last updated 29 July 2026. Available at: https://developer.android.com/privacy-and-security/advanced-protection-mode (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ae) *Create an input method*. Last updated 16 December 2026. Available at: https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026af) *InputMethodService* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/inputmethodservice/InputMethodService (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ag) *EditorInfo* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/view/inputmethod/EditorInfo (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ah) *InputType* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/text/InputType (Accessed: 21 December 2026). *(Added in Phase 7.)*

Android Developers (2026ai) *Add support for the predictive back gesture*. Last updated 22 December 2026. Available at: https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture (Accessed: 22 December 2026). *(Added in Phase 7.)*

Android Developers (2026aj) *CameraDevice.StateCallback* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/hardware/camera2/CameraDevice.StateCallback (Accessed: 22 December 2026). *(Added in Phase 7.)*

Android Developers (2026ak) *CameraAccessException* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/hardware/camera2/CameraAccessException (Accessed: 22 December 2026). *(Added in Phase 7.)*

Android Developers (2026al) *Frequently asked questions* (Android developer verification). Last updated 3 December 2026. Available at: https://developer.android.com/developer-verification/guides/faq (Accessed: 22 December 2026). *(Added in Phase 7.)*

Android Developers (2026am) *Android 17 features and changes list*. Last updated 9 November 2026. Available at: https://developer.android.com/about/versions/17/summary (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026an) *Release notes* (Android 17). Last updated 22 December 2026. Available at: https://developer.android.com/about/versions/17/release-notes (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ao) *ContentCaptureManager* (API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/view/contentcapture/ContentCaptureManager (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ap) *Local network permission*. Last updated 4 December 2026. Available at: https://developer.android.com/privacy-and-security/local-network-permission (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026aq) *Adopting Encrypted Client Hello (ECH)*. Last updated 9 December 2026. Available at: https://developer.android.com/privacy-and-security/encrypted-client-hello (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ar) *Network security configuration*. Last updated 9 December 2026. Available at: https://developer.android.com/privacy-and-security/security-config (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026as) *Android Certificate Transparency Policy*. Last updated 3 December 2026. Available at: https://developer.android.com/privacy-and-security/certificate-transparency-policy (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026at) *Configure the base module* (Android App Bundle). Last updated 1 December 2026. Available at: https://developer.android.com/guide/app-bundle/configure-base (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026au) *Sign your app*. Last updated 15 December 2026. Available at: https://developer.android.com/studio/publish/app-signing (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026av) *bundletool*. Last updated 28 August 2026. Available at: https://developer.android.com/tools/bundletool (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026aw) *Enable app optimization with R8*. Last updated 21 December 2026. Available at: https://developer.android.com/topic/performance/app-optimization/enable-app-optimization (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ax) *Write automated tests with UI Automator*. Last updated 23 December 2026. Available at: https://developer.android.com/training/testing/other-components/ui-automator (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ay) *Test Uiautomator* (release notes). Last updated 4 November 2026. Available at: https://developer.android.com/jetpack/androidx/releases/test-uiautomator (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026az) *Macrobenchmark instrumentation arguments*. Last updated 19 May 2026. Available at: https://developer.android.com/topic/performance/benchmarking/macrobenchmark-instrumentation-args (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026ba) *Webkit* (release notes). Last updated 16 December 2026. Available at: https://developer.android.com/jetpack/androidx/releases/webkit (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026bb) *Profile* (`androidx.webkit` API reference). Last updated 16 December 2026. Available at: https://developer.android.com/reference/androidx/webkit/Profile (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026bc) *Start the emulator from the command line*. Last updated 17 December 2026. Available at: https://developer.android.com/studio/run/emulator-commandline (Accessed: 23 December 2026). *(Added in Phase 8.)*

Android Developers (2026bd) *apksigner*. Last updated 5 March 2026. Available at: https://developer.android.com/tools/apksigner (Accessed: 24 December 2026). *(Added in Phase 8.)*

Android Developers (2026be) *Use window size classes*. Last updated 9 December 2026. Available at: https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes (Accessed: 24 December 2026). *(Added in Phase 8.)*

Android Developers (2026bf) *About Android Gradle plugin*. Last updated 22 December 2026. Available at: https://developer.android.com/build/releases/about-agp (Accessed: 24 December 2026). *(Added in Phase 8.)*

Android Developers (2026bg) *Keep the screen on*. Last updated 23 December 2026. Available at: https://developer.android.com/develop/background-work/background-tasks/awake/screen-on (Accessed: 24 December 2026). *(Added in Phase 8.)*

Android Developers (2026bh) *CameraX use case rotations*. Last updated 23 December 2026. Available at: https://developer.android.com/media/camera/camerax/orientation-rotation (Accessed: 25 December 2026). *(Added in Phase 8.)*

Android Developers (2026bi) *WindowManager.LayoutParams* (Android API reference). Last updated 17 December 2026. Available at: https://developer.android.com/reference/android/view/WindowManager.LayoutParams (Accessed: 27 December 2026). *(Added in Phase 8.)*

Arif, A.S. and Stuerzlinger, W. (2009) 'Analysis of text entry performance metrics', in *2009 IEEE Toronto International Conference: Science and Technology for Humanity (TIC-STH)*. IEEE. doi: 10.1109/TIC-STH.2009.5444533. *(Added in Phase 4.)*

Betke, M., Gips, J. and Fleming, P. (2002) 'The Camera Mouse: visual tracking of body features to provide computer access for people with severe disabilities', *IEEE Transactions on Neural Systems and Rehabilitation Engineering*. doi: 10.1109/TNSRE.2002.1021581. *(Added in Phase 6. The SciSpace record names an IEEE EMBS conference as the venue; its publisher field and the DOI are those of the journal named here.)*

Blignaut, P. and Wium, D. (2014) 'Eye-tracking data quality as affected by ethnicity and experimental design', *Behavior Research Methods*. doi: 10.3758/s13428-013-0343-0.

Brooke, J. (1996) 'SUS: a "quick and dirty" usability scale', in Jordan, P.W. et al. (eds) *Usability evaluation in industry*. CRC Press. doi: 10.1201/9781498710411-35. *(Added in Phase 4.)*

Casiez, G., Roussel, N. and Vogel, D. (2012) '1€ filter: a simple speed-based low-pass filter for noisy input in interactive systems', in *Proceedings of the SIGCHI Conference on Human Factors in Computing Systems (CHI '12)*. New York: ACM. doi: 10.1145/2207676.2208639.

Chen, Z. and Shi, B.E. (2019) 'Using variable dwell time to accelerate gaze-based web browsing with two-step selection', *International Journal of Human–Computer Interaction*. doi: 10.1080/10447318.2018.1452351.

Chhimpa, G.R., Kumar, A., Garhwal, S., Sangwan, D., Khan, F. and Moon, Y.-K. (2024) 'Revolutionizing gaze-based human-computer interaction using iris tracking: a webcam-based low-cost approach with calibration, regression and real-time re-calibration', *IEEE Access*. doi: 10.1109/ACCESS.2024.3498441.

Cicek, M., Dave, A., Feng, W., Huang, M.X., Haines, J.K. and Nichols, J. (2020) 'Designing and evaluating head-based pointing on smartphones for people with motor impairments', in *Proceedings of the 22nd International ACM SIGACCESS Conference on Computers and Accessibility (ASSETS '20)*. New York: ACM. doi: 10.1145/3373625.3416994.

Drăgoi, M.-V., Nisipeanu, I., Marin, I., Cristoiu, C.A. and Alexe, C.-G. (2026) 'Bio-inspired gaze and neural command fusion for assistive smartphone interaction', *Biomimetics*, 11(7), 514. doi: 10.3390/biomimetics11070514.

Drewes, H., Khamis, M. and Alt, F. (2018) 'Smooth pursuit target speeds and trajectories', in *Mobile and Ubiquitous Multimedia (MUM 2018)*. New York: ACM. doi: 10.1145/3282894.3282913. *(Added in Phase 6.)*

Dybdal, M.L., San Agustin, J. and Hansen, J.P. (2012) 'Gaze input for mobile devices by dwell and gestures', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '12)*. New York: ACM. doi: 10.1145/2168556.2168601.

Fager, S., Sorenson, T., Jakobs, E., Koester, H.H., Jakobs, T. and Beukelman, D.R. (2022) 'Multi-modal access method (eye-tracking + switch-scanning) for individuals with severe motor impairment: a preliminary investigation', *Assistive Technology*. doi: 10.1080/10400435.2022.2053895. *(Added in Phase 6.)*

Fan, M., Li, Z. and Li, F.M. (2020) 'Eyelid gestures on mobile devices for people with motor impairments', in *Proceedings of the 22nd International ACM SIGACCESS Conference on Computers and Accessibility (ASSETS '20)*. New York: ACM. doi: 10.1145/3373625.3416987.

Gips, J., Betke, M. and DiMattia, P. (2001) 'Early experiences using visual tracking for computer access by people with profound physical disabilities', in *International Conference on Human-Computer Interaction*. Available at: https://scispace.com/papers/early-experiences-using-visual-tracking-for-computer-access-2r5kcnu7kf (Accessed: 20 December 2026). *(Added in Phase 6. The record gives no DOI, publisher or pages.)*

Google Accessibility Help (n.d.) *Use Camera Switches*. Available at: https://support.google.com/accessibility/android/answer/11150722 (Accessed: 8 December 2026; content obtained through a search-engine summary).

Google Play Console Help (n.d.a) *Use of the AccessibilityService API*. Available at: https://support.google.com/googleplay/android-developer/answer/10964491 (Accessed: 21 December 2026; read directly. On 8 December 2026 only a search-engine summary was available).

Google Play Console Help (n.d.b) *Provide information for Google Play's Data safety section*. Available at: https://support.google.com/googleplay/android-developer/answer/10787469 (Accessed: 21 December 2026; read directly. On 8 December 2026 only a search-engine summary was available).

Google Play Console Help (n.d.c) *Permissions and APIs that Access Sensitive Information*. Available at: https://support.google.com/googleplay/android-developer/answer/16558241 (Accessed: 21 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.d) *Preview: Permissions and APIs that Access Sensitive Information*. Available at: https://support.google.com/googleplay/android-developer/answer/16909972 (Accessed: 21 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.e) *User Data*. Available at: https://support.google.com/googleplay/android-developer/answer/10144311 (Accessed: 21 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.f) *Understanding foreground service and full-screen intent requirements*. Available at: https://support.google.com/googleplay/android-developer/answer/13392821 (Accessed: 21 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.g) *Declare permissions for your app*. Available at: https://support.google.com/googleplay/android-developer/answer/9214102 (Accessed: 21 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.h) *Developer Program Policy*. Available at: https://support.google.com/googleplay/android-developer/answer/18977446 (Accessed: 22 December 2026; read directly; the page says that it is effective from 9 December 2026, unless otherwise stated). *(Added in Phase 7.)*

Google Play Console Help (n.d.i) *Health Content and Services*. Available at: https://support.google.com/googleplay/android-developer/answer/16679511 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.j) *Provide information for the Health apps declaration form*. Available at: https://support.google.com/googleplay/android-developer/answer/14738291 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.k) *Health app categories and additional information*. Available at: https://support.google.com/googleplay/android-developer/answer/13996367 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.l) *Target API level requirements for Google Play apps*. Available at: https://support.google.com/googleplay/android-developer/answer/11926878 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.m) *App testing requirements for new personal developer accounts*. Available at: https://support.google.com/googleplay/android-developer/answer/14151465 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.n) *Registering Play package names*. Available at: https://support.google.com/googleplay/android-developer/answer/16984799 (Accessed: 22 December 2026; read directly). *(Added in Phase 7.)*

Google Play Console Help (n.d.o) *Create and set up your app*. Available at: https://support.google.com/googleplay/android-developer/answer/9859152 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.p) *Prepare and roll out a release*. Available at: https://support.google.com/googleplay/android-developer/answer/9859348 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.q) *Metadata*. Available at: https://support.google.com/googleplay/android-developer/answer/9898842 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.r) *Add preview assets to showcase your app*. Available at: https://support.google.com/googleplay/android-developer/answer/9866151 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.s) *Prepare your app for review*. Available at: https://support.google.com/googleplay/android-developer/answer/9859455 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.t) *Set up an open, closed, or internal test*. Available at: https://support.google.com/googleplay/android-developer/answer/9845334 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.u) *Use Play App Signing*. Available at: https://support.google.com/googleplay/android-developer/answer/9842756 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.v) *Use a pre-launch report to identify issues*. Available at: https://support.google.com/googleplay/android-developer/answer/9842757 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.w) *Monitor your app's technical quality with Android vitals*. Available at: https://support.google.com/googleplay/android-developer/answer/9844486 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.x) *Advertising ID*. Available at: https://support.google.com/googleplay/android-developer/answer/6048248 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.y) *Manage target audience and app content settings*. Available at: https://support.google.com/googleplay/android-developer/answer/9867159 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.z) *Content rating requirements for apps, games, and the ads served on both*. Available at: https://support.google.com/googleplay/android-developer/answer/9859655 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.aa) *Choose a category and tags for your app or game*. Available at: https://support.google.com/googleplay/android-developer/answer/9859673 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.ab) *Prevent unauthorized redistribution with automatic protection and prompt users to get your app on Google Play*. Available at: https://support.google.com/googleplay/android-developer/answer/10183279 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.ac) *Understanding Google Play's app account deletion requirements*. Available at: https://support.google.com/googleplay/android-developer/answer/13327111 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Console Help (n.d.ad) *Publish your app*. Available at: https://support.google.com/googleplay/android-developer/answer/9859751 (Accessed: 23 December 2026; read directly). *(Added in Phase 8.)*

Google Play Help (n.d.) *Use Google Play Protect to help keep your apps safe & your data private*. Available at: https://support.google.com/googleplay/answer/2812853 (Accessed: 24 December 2026; read directly). *(Added in Phase 8.)*

Government Digital Service (n.d.a) *GOV.UK Frontend: checkboxes* (source file `_mixin.scss`). Available at: https://raw.githubusercontent.com/alphagov/govuk-frontend/main/packages/govuk-frontend/src/govuk/components/checkboxes/_mixin.scss (Accessed: 27 December 2026). *(Added in Phase 8.)*

Government Digital Service (n.d.b) *GOV.UK Frontend: radios* (source file `_mixin.scss`). Available at: https://raw.githubusercontent.com/alphagov/govuk-frontend/main/packages/govuk-frontend/src/govuk/components/radios/_mixin.scss (Accessed: 27 December 2026). *(Added in Phase 8.)*

Grishchenko, I., Yan, G., Zanfir, A. and Bazavan, E.G. (2022) *Model card: Blendshape V2*. Google. Available at: https://storage.googleapis.com/mediapipe-assets/Model%20Card%20Blendshape%20V2.pdf (Accessed: 9 December 2026).

Hart, S.G. (2006) 'NASA-Task Load Index (NASA-TLX); 20 years later'. SAGE Publications. doi: 10.1177/154193120605000909. *(Added in Phase 4. The SciSpace record gives no journal name, volume or pages.)*

Hart, S.G. and Staveland, L.E. (1988) 'Development of NASA-TLX (Task Load Index): results of empirical and theoretical research', in *Advances in Psychology*. North-Holland. doi: 10.1016/S0166-4115(08)62386-9. *(Added in Phase 4.)*

Hastie, T., Tibshirani, R. and Friedman, J. (2009) *The elements of statistical learning: data mining, inference, and prediction*. 2nd edn. New York: Springer. *(Cited in Phase 3 for the one-standard-error rule, §7.10. Bibliographic details not checked against a catalogue in Phase 3: Crossref and doi.org were unreachable.)*

He, J., Pham, K., Valliappan, N. et al. (2019) 'On-device few-shot personalization for real-time gaze estimation', in *Proceedings of the IEEE/CVF International Conference on Computer Vision Workshops (ICCVW)*. IEEE. doi: 10.1109/ICCVW.2019.00146.

Hoerl, A.E. and Kennard, R.W. (1970) 'Ridge regression: biased estimation for nonorthogonal problems', *Technometrics*, 12(1), pp. 55–67. *(Cited in Phase 3. Volume and pages not checked against a database: Crossref and doi.org were unreachable. The authors' companion paper of the same year and journal, 'Ridge regression: applications to nonorthogonal problems', was confirmed in the SciSpace index.)*

Holmqvist, K., Nyström, M. and Mulvey, F. (2012) 'Eye tracker data quality: what it is and how to measure it', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '12)*. New York: ACM. doi: 10.1145/2168556.2168563.

Huang, M.X., Kwok, T.C.K., Ngai, G., Chan, S.C.F. and Leong, H.V. (2016) 'Building a personalized, auto-calibrating eye tracker from user interactions', in *Proceedings of the 2016 CHI Conference on Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/2858036.2858404.

Huang, Q., Veeraraghavan, A. and Sabharwal, A. (2017) 'TabletGaze: dataset and analysis for unconstrained appearance-based gaze estimation in mobile tablets', *Machine Vision and Applications*. doi: 10.1007/s00138-017-0852-4.

Istance, H., Bates, R., Hyrskykari, A. and Vickers, S. (2008) 'Snap clutch, a moded approach to solving the Midas touch problem', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '08)*. New York: ACM. doi: 10.1145/1344471.1344523.

Istance, H., Vickers, S. and Hyrskykari, A. (2012) 'The validity of using non-representative users in gaze communication research', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '12)*. New York: ACM. doi: 10.1145/2168556.2168603.

Jacob, R.J.K. (1990) 'What you look at is what you get: eye movement-based interaction techniques', in *Proceedings of the SIGCHI Conference on Human Factors in Computing Systems (CHI '90)*. New York: ACM. doi: 10.1145/97243.97246.

JetBrains (2026) *Kotlin releases*. Available at: https://kotlinlang.org/docs/releases.html (Accessed: 8 December 2026).

Johnson, S.E. and Rosenfield, M. (2022) '20-20-20 rule: are these numbers justified?', *Optometry and Vision Science*. doi: 10.1097/OPX.0000000000001971. *(Added in Phase 6. Published online on 6 December 2022, according to the record.)*

Kartynnik, Y. and Ablavatski, A. (2021) *MediaPipe BlazeFace model card (short range)*. Google. Available at: https://storage.googleapis.com/mediapipe-assets/MediaPipe%20BlazeFace%20Model%20Card%20(Short%20Range).pdf (Accessed: 9 December 2026).

Kartynnik, Y., Ablavatski, A., Grishchenko, I. and Grundmann, M. (2019) 'Real-time facial surface geometry from monocular video on mobile GPUs', *arXiv preprint* (Computer Vision and Pattern Recognition), 15 July.

Khamis, M., Alt, F. and Bulling, A. (2018a) 'The past, present, and future of gaze-enabled handheld mobile devices: survey and lessons learned', in *Proceedings of the 20th International Conference on Human-Computer Interaction with Mobile Devices and Services (MobileHCI '18)*. New York: ACM. doi: 10.1145/3229434.3229452.

Khamis, M., Baier, A., Henze, N., Alt, F. and Bulling, A. (2018b) 'Understanding face and eye visibility in front-facing cameras of smartphones used in the wild', in *Proceedings of the 2018 CHI Conference on Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/3173574.3173854.

Krafka, K., Khosla, A., Kellnhofer, P., Kannan, H., Bhandarkar, S., Matusik, W. and Torralba, A. (2016) 'Eye tracking for everyone', in *Proceedings of the IEEE Conference on Computer Vision and Pattern Recognition (CVPR)*. IEEE. doi: 10.1109/CVPR.2016.239.

Kristensson, P.O. and Vertanen, K. (2012) 'The potential of dwell-free eye-typing for fast assistive gaze communication', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '12)*. New York: ACM. doi: 10.1145/2168556.2168605.

Lei, Y., He, S., Khamis, M. and Ye, J. (2023) 'An end-to-end review of gaze estimation and its interactive applications on handheld mobile devices', *ACM Computing Surveys*. doi: 10.1145/3606947.

Leys, C., Ley, C., Klein, O., Bernard, P. and Licata, L. (2013) 'Detecting outliers: do not use standard deviation around the mean, use absolute deviation around the median', *Journal of Experimental Social Psychology*, 49(4), pp. 764–766. *(Cited in Phase 3 for the 2.5 MAD threshold. Not verified in Phase 3: Crossref and doi.org were unreachable and the SciSpace index did not return it.)*

MacKenzie, I.S. (2002) 'KSPC (keystrokes per character) as a characteristic of text entry techniques', in *Human Computer Interaction with Mobile Devices (Mobile HCI 2002)*, Lecture Notes in Computer Science. Berlin: Springer. doi: 10.1007/3-540-45756-9_16.

MacKenzie, I.S. and Soukoreff, R.W. (2003) 'Phrase sets for evaluating text entry techniques', in *Human Factors in Computing Systems (CHI '03)*. New York: ACM. doi: 10.1145/765891.765971. *(Added in Phase 4.)*

MacRumors (2024) *Apple announces iOS 18 accessibility features, including eye tracking*, 15 May. Available at: https://www.macrumors.com/2024/05/15/ios-18-accessibility-features (Accessed: 8 December 2026; secondary source).

Majaranta, P., Ahola, U.-K. and Špakov, O. (2009) 'Fast gaze typing with an adjustable dwell time', in *Proceedings of the SIGCHI Conference on Human Factors in Computing Systems (CHI '09)*. New York: ACM. doi: 10.1145/1518701.1518758.

Majaranta, P., MacKenzie, I.S., Aula, A. and Räihä, K.-J. (2006) 'Effects of feedback and dwell time on eye typing speed and accuracy', *Universal Access in the Information Society*. doi: 10.1007/s10209-006-0034-z.

Mott, M.E., Williams, S., Wobbrock, J.O. and Morris, M.R. (2017) 'Improving dwell-based gaze typing with dynamic, cascading dwell times', in *Proceedings of the 2017 CHI Conference on Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/3025453.3025517.

Namnakani, O., Abdrabou, Y., Grizou, J., Esteves, A. and Khamis, M. (2023) 'Comparing dwell time, pursuits and gaze gestures for gaze interaction on handheld mobile devices', in *Proceedings of the 2023 CHI Conference on Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/3544548.3580871.

Papoutsaki, A., Sangkloy, P., Laskey, J., Daskalova, N., Huang, J. and Hays, J. (2016) 'WebGazer: scalable webcam eye tracking using user interactions', in *Proceedings of the 25th International Joint Conference on Artificial Intelligence (IJCAI-16)*. Palo Alto, CA: AAAI Press.

Pavlovych, A. and Stuerzlinger, W. (2009) 'The tradeoff between spatial jitter and latency in pointing tasks', in *Proceedings of the 1st ACM SIGCHI Symposium on Engineering Interactive Computing Systems (EICS '09)*. New York: ACM. doi: 10.1145/1570433.1570469.

Penkar, A.M., Lutteroth, C. and Weber, G. (2012) 'Designing for the eye: design parameters for dwell in gaze interaction', in *Proceedings of the 24th Australian Computer-Human Interaction Conference (OzCHI '12)*. New York: ACM. doi: 10.1145/2414536.2414609.

Salvucci, D.D. and Goldberg, J.H. (2000) 'Identifying fixations and saccades in eye-tracking protocols', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '00)*. New York: ACM. doi: 10.1145/355017.355028.

Sheppard, A.L. and Wolffsohn, J.S. (2018) 'Digital eye strain: prevalence, measurement and amelioration', *BMJ Open Ophthalmology*, 3(1), e000146. doi: 10.1136/bmjophth-2018-000146. *(Added in Phase 6.)*

Simpson, R.C., Koester, H.H. and LoPresti, E. (2006) 'Evaluation of an adaptive row/column scanning system', *Technology and Disability*. doi: 10.3233/TAD-2006-18305. *(Added in Phase 6.)*

Simpson, R.C., Koester, H.H. and LoPresti, E. (2007) 'Selecting an appropriate scan rate: the ".65 rule"', *Assistive Technology*. doi: 10.1080/10400435.2007.10131865. *(Added in Phase 6.)*

Soukoreff, R.W. and MacKenzie, I.S. (2001) 'Measuring errors in text entry tasks: an application of the Levenshtein string distance statistic', in *CHI '01: Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/634067.634256. *(Added in Phase 4.)*

Soukoreff, R.W. and MacKenzie, I.S. (2003) 'Metrics for text entry research: an evaluation of MSD and KSPC, and a new unified error metric', in *Proceedings of the SIGCHI Conference on Human Factors in Computing Systems (CHI '03)*. New York: ACM. doi: 10.1145/642611.642632.

Tuisku, O., Majaranta, P., Isokoski, P. and Räihä, K.-J. (2008) 'Now Dasher! Dash away! Longitudinal study of fast text entry by eye gaze', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '08)*. New York: ACM. doi: 10.1145/1344471.1344476.

Valliappan, N., Dai, N., Steinberg, E., He, J., Rogers, K., Ramachandran, V., Xu, P., Shojaeizadeh, M., Guo, L., Kohlhoff, K. and Navalpakkam, V. (2020) 'Accelerating eye movement research via accurate and affordable smartphone eye tracking', *Nature Communications*, 11. doi: 10.1038/s41467-020-18360-5.

Vidal, M., Bulling, A. and Gellersen, H. (2013) 'Pursuits: spontaneous interaction with displays based on smooth pursuit eye movement and moving targets', in *Ubiquitous Computing (UbiComp 2013)*. New York: ACM. doi: 10.1145/2493432.2493477. *(Added in Phase 6.)*

W3C (n.d.a) *WCAG 2.1 Understanding Orientation* (source file of W3C's explanation of success criterion 1.3.4). Available at: https://raw.githubusercontent.com/w3c/wcag/main/understanding/21/orientation.html (Accessed: 24 December 2026). *(Added in Phase 8.)*

W3C (n.d.b) *C40: Creating a two-color focus indicator to ensure sufficient contrast with all components* (source file of the technique). Available at: https://raw.githubusercontent.com/w3c/wcag/main/techniques/css/C40.html (Accessed: 24 December 2026). *(Added in Phase 8.)*

W3C (n.d.c) *WCAG 2.1 Understanding Reflow* (source file of W3C's explanation of success criterion 1.4.10). Available at: https://raw.githubusercontent.com/w3c/wcag/main/understanding/21/reflow.html (Accessed: 28 December 2026). *(Added in Phase 8.)*

Ward, D.J. and MacKay, D.J.C. (2002) 'Fast hands-free writing by gaze direction', *Nature*, 418, p. 838. doi: 10.1038/418838a.

Wobbrock, J.O. and Myers, B.A. (2006) 'Analyzing the input stream for character-level errors in unconstrained text entry evaluations', *ACM Transactions on Computer-Human Interaction*. doi: 10.1145/1188816.1188819. *(Added in Phase 4.)*

Yan, G. and Grishchenko, I. (2022) *Model card: MediaPipe Face Mesh V2*. Google. Available at: https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Face%20Mesh%20V2.pdf (Accessed: 8 December 2026).

Zhang, M.R. and Wobbrock, J.O. (2019) 'Beyond the input stream: making text entry evaluations more flexible with transcription sequences', in *UIST '19: ACM Symposium on User Interface Software and Technology*. New York: ACM. doi: 10.1145/3332165.3347922. *(Added in Phase 4.)*

Zhang, X., Kulkarni, H. and Morris, M.R. (2017) 'Smartphone-based gaze gesture communication for people with motor disabilities', in *Proceedings of the 2017 CHI Conference on Human Factors in Computing Systems*. New York: ACM. doi: 10.1145/3025453.3025790.

## Appendix A: Source register (verification status)

| Source | What was used | Verified how | Status |
|---|---|---|---|
| Android Developers pages (2026a–n) | Versions, API levels, behaviour changes, FGS, 16 KB, WebView, accessibility, Compose BOM mapping | Pages downloaded and read in full, December 2026 | **Verified (primary)** |
| JetBrains (2026) | Kotlin 2.4.20/2.4.21/2.5.0 release dates; 2.5.20 planned March 2027 | Page downloaded and read | **Verified (primary)** |
| MediaPipe source and samples | API names (`createFromOptions`, `detectAsync`, `setResultListener`, `setErrorListener`, `RunningMode.LIVE_STREAM`, `setNumFaces`, `setMin*Confidence`, `setOutputFaceBlendshapes`, `setOutputFacialTransformationMatrixes`, `ImageProcessingOptions`, `BitmapImageBuilder`, `MPImage`, iris connection sets); minSdk 28; sample versions | Source files downloaded and searched | **Verified (primary)** |
| Face Mesh V2 model card | Intended use, limitations, fairness figures | PDF downloaded and text extracted | **Verified (primary)** |
| Project Gameface Android | Architecture, permissions, versions | Build and manifest files downloaded | **Verified (primary)** |
| Scholarly literature (36 entries above: 34 peer-reviewed papers and 2 arXiv preprints, Kartynnik et al., 2019, and Ablavatski et al., 2020) | Bibliographic data, quoted figures | SciSpace records (title, authors, venue, DOI, abstract); targeted extraction for the Valliappan et al. and Zhang et al. figures | **Verified (record level)**. Page ranges and volume numbers were not verified and are omitted. |
| Text-entry measures (Phase 4 additions: Soukoreff and MacKenzie, 2001; Wobbrock and Myers, 2006; Arif and Stuerzlinger, 2009; Zhang and Wobbrock, 2019; MacKenzie and Soukoreff, 2003) | Definitions of WPM, KSPC, the MSD error rate, INF and C, the total error rate; the limits of the input-stream paradigm; the published phrase set's form (500 phrases, no punctuation, 16 to 43 characters, mean 28), which EyeAccess's own phrases follow | SciSpace records, and SciSpace text extraction from the papers. The full texts of the 2001 and 2003 papers were not read: the authors' site is blocked here. The 2003 identities INF = MSD(P, T) and C = max(\|P\|, \|T\|) − MSD(P, T) were checked through Arif and Stuerzlinger's (2009) restatement, and the WPM formula through Wobbrock and Myers (2006) and Arif and Stuerzlinger (2009) | **Verified (record level; formulas through secondary restatement)** |
| Questionnaires for TP-UX-02 (Phase 4 additions: Brooke, 1996; Hart, 2006; Hart and Staveland, 1988) | SUS as a usability scale; NASA-TLX's six subscales (mental, physical and temporal demand, own performance, effort, frustration), rated on a line quantified from 1 to 100 and weighted from pairwise comparisons; the Raw TLX, which drops the weighting: the ratings are "simply averaged or added" (Hart, 2006) | SciSpace records (authors, year, title, publisher, DOI) and SciSpace text extraction for both NASA-TLX papers. The weighted score's formula was not in the text available, so the pilot reports the Raw TLX. The SUS chapter's text was not available, so its scoring rule is not restated in these documents; the pilot protocol asks the study lead to take it from the chapter. The book's title and editors come from SciSpace's record of the 1996 book; that the chapter's DOI belongs to that book was not checked with the publisher (doi.org is blocked here) | **Verified (record level)** |
| Phase 6 additions: Betke, Gips and Fleming, 2002; Gips, Betke and DiMattia, 2001; Fager et al., 2022; Simpson, Koester and LoPresti, 2006 and 2007; Vidal, Bulling and Gellersen, 2013; Drewes, Khamis and Alt, 2018; Sheppard and Wolffsohn, 2018; Johnson and Rosenfield, 2022 | Camera Mouse results (9 of 12 users with cerebral palsy or traumatic brain injury); eye tracking with switch scanning slower but with fewer errors; the .65 rule; pursuit windows (about 500 ms), the 0.8 correlation threshold and target speeds of 5 to 15 degrees per second; the prevalence of digital eye strain; no measured benefit of 20-second breaks | SciSpace records (authors, year, title, venue, DOI, abstract), read in December 2026. The pursuit window, threshold and speeds come from SciSpace's text extraction from the two pursuit papers, not from reading their full texts | **Verified (record level)**; the pursuit figures **secondary (extracted)**. Volumes and pages omitted, except for Sheppard and Wolffsohn, whose open-access address gives them |
| Android Developers pages (2026o–u) | Per-app languages; `TextToSpeech` and `Voice`; accessibility testing, Compose accessibility checks, Android's contrast and touch-target guidance; font scaling to 200% on Android 14 | Pages downloaded and read, 18 December 2026 | **Verified (primary)** |
| AndroidX `ui-test-junit4-accessibility` source; W3C `w3c/wcag` source (for 1.3.4: W3C, n.d.a; for technique C40: W3C, n.d.b) | API 34 requirement and ATF version; WCAG 1.4.3 and 1.4.11 wording on inactive components; WCAG 2.1's success criterion 1.3.4, Orientation, and its explanation, and the 9:1 rule for two colours over any ground (Phase 8) | Source files downloaded and read, December 2026 | **Verified (primary, source files)**; the W3C Recommendation itself not read |
| Namnakani et al. (2023) author list | First author | Glasgow and Lancaster repository records via search (SciSpace listed a truncated author list) | **Corrected and verified** |
| Google Play Console Help (n.d.a–n.d.n) | Policy statements: AccessibilityService, sensitive APIs, User Data, Data safety, foreground services, permission declarations, the complete Developer Program Policy, health apps, target API level, testing rules for new personal accounts, package-name registration | Phase 7: pages downloaded and read directly on 21 December 2026 (n.d.a–n.d.g) and 22 December 2026 (n.d.h–n.d.n); every quote in ADR-044 checked word for word against the saved page text | **Verified (primary)**. Re-read before Phase 8 and before any upload. |
| Google Accessibility Help (n.d.) | Camera Switches | Search-engine summary; not read directly | **Secondary** |
| Android Developers pages (2026v–ah) | Accessibility service and input-method APIs; background camera rules; Android 16 and 17 behaviour changes | Pages downloaded and read (21 December 2026); quotes in ADR-045 and ADR-047 checked word for word | **Verified (primary)** |
| Android Developers pages (2026am–be) | Android 17 changes, Content Capture, local network permission, App Bundle, signing, UI Automator, WebKit release notes, emulator options, window size classes | Phase 8: pages downloaded and read (23 and 24 December 2026); quotes in ADR-004 and ADR-048 to ADR-051 checked word for word | **Verified (primary)** |
| Google Play Console Help (n.d.o–n.d.ad) | Rules for the privacy policy, listing, release notes, testing tracks, signing, audience, category, vitals | Phase 8: pages downloaded and read directly (23 December 2026), with n.d.a–n.d.n read again and unchanged; quotes checked word for word | **Verified (primary)**. The pages on financial features and government apps could not be opened. |
| MediaPipe v1.3.0 source, Phase 8 | Which code creates the native usage logger (`task_runner.cc`, `logging_factory.h`, `TaskRunner.java`, the JNI build files and `version_script.lds`) | Source files downloaded and read (23 December 2026) | **Verified (primary, public source)**. Google's published binary may be built from other sources. |
| Chromium source, Phase 8 | How WebView treats extra request headers across sites (`cors_url_loader.cc`); when it reports a page's title; what a tab keeps of form fields; how addresses should be shown | Source files and guidelines downloaded and read (23 and 24 December 2026) | **Verified (primary, source files)**. The titles were also seen in a test (TP-INST-09); the request headers and the form fields were not measured |
| AOSP source (Android 16) | How the system binds accessibility services and input methods, and how capabilities pass through bindings | Source files of the `android16-release` branch of the GitHub mirror downloaded and read (21 December 2026) | **Verified (primary) for Android 16 only**. No Android 17 source was available. |
| MacRumors (2024) | iOS 18 Eye Tracking description | Search results | **Secondary** |
| Dataset and lexicon licences | §4.3 | Gaze datasets: search summaries. Lexicons (Phase 4): the candidates' own README and LICENSE files, read at pinned commits ([LEXICON_LICENCES.md](LEXICON_LICENCES.md)); the CC BY-SA 4.0 legal code and the OPUS terms were not read (hosts blocked) | Gaze datasets: **Secondary**. Lexicons: **Verified (primary, project files)**; legal confirmation (D3) still needed. |

## Appendix B: Verification limitations

1. **Google Play policy pages and Google support pages** could not be fetched directly in Phase 0. *Phase 7 update: the Google Play pages were read directly on 21 December 2026 (ADR-044); the Google Accessibility Help page was not.* In Phase 0 the host was blocked from the research environment, and a second attempt through the session's page-fetch tool also failed, because the session's network settings did not allow `support.google.com`; their content came from search summaries. The Data safety definitions are re-read before Phase 8.
2. **MediaPipe 16 KB alignment** for `tasks-vision` 1.3.0 is **unverified**. The evidence conflicts (a forum statement against an older GitHub issue). Phase 2 must check the built APK.
3. **Google Maven (`dl.google.com`) and Maven Central** were unreachable or rate-limited. Versions were taken from the official AndroidX versions table, the release notes and the official MediaPipe sample instead of from Maven metadata. Phase 1 must confirm that every artifact resolves.
4. **Kotlin 2.4.21 with AGP 9.5.3 and Gradle 9.6.0.** Each is documented separately. Phase 1 must confirm the combination by building it.
5. **Valliappan et al. (2020) model availability.** We found no public, licensable release. Absence could not be proven.
6. **Paper-level details.** Page ranges, volume and issue numbers could not be verified, so they are omitted, except where the DOI or URL encodes them.
   - The SciSpace records do not contain these fields.
   - The Crossref metadata service (`api.crossref.org`) is not reachable from this session.
   - Figures quoted from abstracts are only as precise as the abstracts.
   - Author lists were completed where the SciSpace record lists all authors, as for Valliappan et al. (2020).
7. **Clinical claims about user populations** were deliberately not made. They need clinical sources and partners.
8. **Platform API details not yet read in the API reference** are marked "to verify" in ARCHITECTURE.md. Examples: `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST`, `WebChromeClient.onPermissionRequest`, the WebView scrolling APIs, the blendshape category names, and the model asset download location.

## Appendix C: Quality assessment and revision log (self-assessment)

The assessment follows the default 100-point rubric in the project preferences, adapted to a technical feasibility report. It covers the whole Phase 0 document set. It is an honest estimate by the author, not an external grade.

| Criterion | Max | Draft 1 | v1.0 (as first self-assessed) | v1.1 (final) | Notes on v1.1 |
|---|---:|---:|---:|---:|---|
| Fulfilment of Phase 0 requirements (feasibility, comparison, hardware, documentation, permissions and policy, minimum Android, architecture, MVP, risks, roadmap, tests, next instruction) | 15 | 13 | 14 | 14 | Every item is covered across the six documents. The roadmap gives relative effort, not calendar dates, because staffing is unknown. |
| Research quality and source reliability | 20 | 15 | 17 | 17 | Primary Android documentation and MediaPipe source were read. There are 34 peer-reviewed papers and 2 preprints. Policy pages and dataset or lexicon licences remain **secondary**. Some long-standing WebView APIs are marked "known" rather than re-read. |
| Critical analysis and independent reasoning | 20 | 15 | 17 | 17 | Counter-evidence (Drăgoi et al., 2026); geometry and sizing analysis; the open-loop versus closed-loop distinction and the cursor-steering hypothesis (§2.3); the identifiability of head-pose terms with 9 calibration targets (ARCHITECTURE §8); the Camera Switches conflict; the first-run paradox. The 1–2.5 cm planning band remains a judgement across heterogeneous studies, not a formal synthesis. |
| Argument development and coherence | 15 | 12 | 13 | 14 | All research questions are answered. Decisions trace to ADRs, gates to risks, and requirements to tests (TEST_PLAN §11). Cross-references, ADR and test IDs, gates and risks were checked by script across all six documents. |
| Evidence and citation integrity | 15 | 11 | 13 | 13 | In-text citations and the 56 reference entries now correspond one to one (script-checked). Author-list errors were corrected. Volumes, issues and page ranges are omitted because they could not be verified (Appendix B, item 6). |
| Language and presentation | 10 | 8 | 9 | 9 | Tables and four Mermaid diagrams (plus a plain-text fallback for the system context). The diagrams were reviewed by hand, not render-tested. |
| Formatting and compliance | 5 | 4 | 5 | 4 | Harvard author–date style throughout. Journal entries lack volume, issue or pages. No word limit was specified. |
| **Total** | **100** | **78** | **88** | **88** | |

**The v1.0 score was too generous.** The second review found three things the first self-assessment had missed:

- eight reference entries with no in-text citation;
- a wrong source count in Appendix A;
- an inconsistency between the sizing rule (§2.3) and Gate G3.

Judged correctly at the time, v1.0 would have scored about **85**. The v1.1 revisions bring the honest score to **88**.

**Revisions in v1.0 (after Draft 1):**

1. Added the newest Android-specific counter-evidence (Drăgoi et al., 2026) and a webcam MediaPipe analogue (Chhimpa et al., 2024), so the report does not rest on best-case results.
2. Corrected the Namnakani et al. (2023) author list after cross-checking repository records.
3. Quoted the model-card limitations verbatim instead of paraphrasing.
4. Added the screen-geometry and target-capacity analysis (§2.3), which turns accuracy figures into design consequences.
5. Added the Camera Switches incompatibility (§4.4) and the first-run paradox (§5.2).
6. Added the verification-limitations appendix and labelled all secondary sources.

**Revisions in v1.1 (second self-review):**

1. **Citations and references:**
   - Added in-text citations for eight reference entries that had none (Android Developers, 2026g–j, 2026l, 2026m; Google Play Console Help, n.d.a; JetBrains, 2026).
   - Added the Compose BOM mapping page (Android Developers, 2026n), which was used but not listed.
   - Corrected the source count in Appendix A (36 scholarly entries, not 31).
   - Completed the Valliappan et al. (2020) author list from its SciSpace record.
2. **Accuracy and gates:**
   - Reconciled the grid table, the executive summary, Gate G3 and its fallback with the sizing rule.
   - Separated open-loop accuracy from closed-loop selection with a visible cursor, and stated the cursor-steering idea as a hypothesis for Phase 3.
3. **Reasoning made explicit:** stated the reasoning behind "pursuits work without calibration" (correlation is unaffected by offset and scale) instead of asserting it.
4. **Alignment with the other documents:**
   - The MVP criteria now match the gates: G2 includes p95 latency, and calibration uses 12 validation points.
   - The UI language follows the device language; the keyboard language is chosen in the app.
5. **New finding:** Kotlin's 2.4 release line is supported until 3 December 2027 (JetBrains, 2026). This now drives ADR-005's review trigger.
6. **Verification attempts that failed (recorded, not routed around):**
   - Primary fetches of the Play policy pages and of Crossref metadata (Appendix B, items 1 and 6).
   - Automated rendering of the Mermaid diagrams.

**Why the score is below 90, and what would raise it:**

- **Primary verification of the Play policy pages and the licence texts.** This needs network access to `support.google.com` and the dataset sites, or a legal review. It would add about 2 marks for research quality.
- **Complete bibliographic details.** Volumes, issues and page ranges need publisher or Crossref access. It would add about 2 marks for citation integrity and formatting.
- **Empirical data from EyeAccess itself.** No measurement can exist before Phases 2–3. A feasibility claim backed by our own pilot measurements would be substantially stronger.
- **Clinical input** on the intended user groups (risk R3).

The first two could be done in a later session with the network access described. The last two cannot be resolved honestly inside Phase 0; they are scheduled in PROJECT_PLAN.md.
