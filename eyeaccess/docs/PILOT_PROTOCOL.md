# EyeAccess: Phase 3 Pilot Protocol (Decision D4)

**Status:** ready to run; **not yet run**. No participant data exists.
**Purpose:** collect the evidence for Gate G3 (PROJECT_PLAN §4): TP-ACC-01 to TP-ACC-05 and TP-UX-01 (TEST_PLAN §4.2 and §5).
**Labelling:** every result from this pilot is **non-representative** of the intended users. Pilot participants are adults without motor impairments; people with severe motor disabilities move, sit and fatigue differently (Istance et al., 2012). The pilot can show that gaze pointing fails; it cannot show that the app suits its intended users. That needs the Phase 6 studies (TEST_PLAN §8.2).

## 1. Ethics and consent

- The study lead confirms, before recruiting, whether their institution requires ethics review for a non-clinical usability pilot, and obtains it if so. This protocol is not a substitute for that review.
- **Participants:** at least 10 adults (n ≥ 10, Decision D4), recruited for diversity as far as recruitment allows: with and without glasses, a spread of age bands, varied skin tones and eye shapes.
- **Exclusions:** anyone who reports photosensitive epilepsy or eye strain from screens (the targets do not flash, but sessions involve sustained looking), or who is under 18.
- **Informed consent** covers, in plain language:
  1. what the app does with the camera: images are analysed on the phone, never recorded, saved or sent;
  2. what is written down: the numbers in TEST_PLAN §4.1 under a pseudonymous ID, and, only if the participant opts in, glasses (yes or no) and an age band (TP-ACC-06);
  3. that no image, video, audio or landmark trace is recorded from pilot participants (traces come only from consenting team members, TEST_PLAN §8.1);
  4. that they may stop at any time, without giving a reason, and have their numbers deleted until the analysis is published;
  5. how long the session takes (about 45 minutes, with breaks).
- The consent record and the key linking names to IDs are kept apart from the results and destroyed when the analysis is published.

## 2. Equipment and set-up

| Item | Requirement |
|---|---|
| Phone | A device from the TEST_PLAN §9 matrix; record make, model, Android version and the app version |
| Mount | Desk mount or stand holding the phone still; portrait unless the test says otherwise |
| Distance | Tape measure: eyes to screen 30–40 cm for TP-ACC-01, -02, -05 and TP-UX-01 |
| Light | Ordinary indoor light, no window behind the participant; a lux meter if available (TP-ACC-03) |
| App state | Fresh install or *Delete all data*; camera permission granted; *Camera setup* shows a good position before calibrating; screen rotation locked in the device settings (unlocked only for the landscape condition), because gaze control turns off in an orientation without a calibration |

Phones report their physical pixel density, which the app uses to convert pixels to centimetres. Before the first session on a device, the experimenter measures one on-screen distance with a ruler (for example the width of the calibration report's screen) and records the ratio to the app's value, so that results can be corrected if the device reports its density wrongly.

## 3. Session procedure

Each step lists what the participant does, what the experimenter records and the test it serves. The app shows every number on its result screen; the experimenter transcribes them. **The app stores none of them and exports nothing** (TEST_PLAN §7).

1. **Briefing and consent** (5 min).
2. **Positioning** (2 min): *Camera setup*; adjust the mount until the positioning check is good.
3. **TP-ACC-01 and TP-ACC-02** (5 min): *Calibrate eye control*. Nine calibration targets, then twelve validation targets. Record from the report: typical distance from the target (cm and degrees), pointer steadiness (RMS precision, cm), frames without the face or with eyes closed (data loss), check targets measured, recommended target size and viewing distance. Save the calibration.
4. **TP-UX-01** (10 min): *Selection test (pilot)* on the Home screen (shown once a calibration is saved): the 3 × 6 grid, then 2 × 4, then the grid sized from the calibration; 30 prompted targets each, and a target is skipped after 10 s; then the 2-minute reading passage. Record correct selections, wrong selections, timeouts, the median time to a correct selection, and the selections per minute while reading (every one of them is unintended).
5. **Break** (3 min).
6. **TP-ACC-03** (10 min): repeat calibration and validation under each condition the session covers: dim light, backlit, glasses on or off (if the participant wears them), landscape (calibrated separately). Record the step 3 numbers per condition.
7. **TP-ACC-04** (5 min, team members only or consenting participants): calibrate at 35 cm and save; then run *Check eye-control accuracy* at 25 and 45 cm, and at 35 cm with a head roll of about 5° and 10°. The check measures the saved calibration and changes nothing. Before each check, open *Camera setup* at that position and record whether it warns.
8. **TP-ACC-05** (12 min): a fresh calibration (saved; its report is the 0-minute point), then ordinary use of the app for 10 minutes, with *Check eye-control accuracy* at 5 and 10 minutes; then *Quick recalibration* (saved) and a final *Check eye-control accuracy*. Because the check changes nothing, every point before the quick recalibration measures the same calibration.
9. **Debrief** (3 min): comfort, eye strain, anything confusing. Free text without identifying details.

**Stopping rules:** stop the session at once if the participant reports discomfort, eye strain or headache, or asks to stop. Offer a break every 10 minutes.

## 4. Result templates

One row per participant and condition; pseudonymous ID only.

**TP-ACC-01 to -03 (and -05 per time point)**

| ID | Device | Condition | Distance (cm) | Median error (cm) | Median error (°) | RMS precision (cm) | Data loss (%) | Targets measured | Recommended size (cm) |
|---|---|---|---|---|---|---|---|---|---|

**TP-UX-01**

| ID | Grid | Prompts | Correct | Wrong | Timeouts | Correct (%) | Median time (s) | False activations per min (reading) |
|---|---|---|---|---|---|---|---|---|

**TP-ACC-04**

| ID | Distance (cm) | Head roll (°) | Median error (cm) | RMS precision (cm) | Data loss (%) | Positioning warning shown |
|---|---|---|---|---|---|---|

## 5. Analysis and the G3 decision

1. Per participant: TP-ACC-01 median error and RMS precision in the reference condition (mounted, 30–40 cm, good light, portrait), and TP-UX-01 percentage correct on 3 × 6.
2. **G3 passes** if, for at least 70 % of participants, both hold: (i) ≥ 90 % correct on 3 × 6, and (ii) median error ≤ 1.5 cm and RMS precision ≤ 0.5 cm.
3. Otherwise apply fallback (a) or (b) of PROJECT_PLAN §4, using the 2 × 4 results.
4. Compare each participant's TP-UX-01 accuracy with the pitch the sizing rule recommended (feasibility report §2.3) to validate or replace the rule.
5. Report medians and interquartile ranges per condition; report TP-ACC-06 groups only where each group has at least 3 participants, and never an individual.
6. Record the decision, the data summary and this protocol's version in DECISIONS.md.
