# EyeAccess: Pilot Protocol (Decision D4): Phase 3 gaze pilot and Phase 4 typing pilot

**Status:** ready to run; **not yet run**. No participant data exists. §1 to §5 describe the Phase 3 gaze pilot; §6, added in Phase 4 (10 December 2026), describes the typing pilot.
**Purpose:** collect the evidence for Gate G3 (PROJECT_PLAN §4): TP-ACC-01 to TP-ACC-05 and TP-UX-01 (TEST_PLAN §4.2 and §5); and for Gate G4: TP-UX-02 (§6).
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

## 6. Phase 4: typing pilot (TP-UX-02, Gate G4)

The gaze pilot's labelling applies here too: the results are **non-representative** of the intended users (Istance et al., 2012).

### 6.1 Participants and consent

- §1 applies: ethics review where required, the exclusions and the consent points 1 to 5. The consent also says that:
  6. the phrases are set by the study; what the participant types is not saved or sent, and it is cleared when the screen closes (TEST_PLAN TP-PRIV-06);
  7. the two questionnaires are filled in on paper and filed under the pseudonymous ID.
- Each participant types in a language they read and write fluently: English or Greek. A participant fluent in both may type both, on different days; alternate which language comes first.
- **At least 5 participants per language**, because Gate G4 is assessed in each language. People from the gaze pilot may take part; record whether they did.

### 6.2 Set-up

- As §2: a mount, eyes 30 to 40 cm from the screen, ordinary indoor light, portrait, rotation locked.
- Eye control is on (*Settings*, *Use eye control*), and the phone has a calibration made in the same session (§6.3). The typing test sizes the keys from it. If the typing test shows *Eye control is not calibrated*, stop and calibrate: results typed by touch are not study results.
- The participant types **by gaze only**. The experimenter touches the phone only to start a block, and records any other touch.
- For each session, record:
  - the calibration report's median error (cm) and recommended target size;
  - whether the keyboard shows each letter on its own key (Level A) or letters in groups such as *abc* (Level B);
  - whether it shows the notice that the screen is too small for the recommended key size.

### 6.3 Procedure

At the gate speed of 3 words per minute, a block of 10 phrases takes about 16 to 19 minutes of typing alone; the phrases average 25 to 29 characters per block. Each language therefore takes **two sessions on different days, at most 7 days apart**.

**Session A (about 60 minutes)**

1. **Briefing and consent** (5 min).
2. **Positioning and calibration** (5 min): *Camera setup*, then *Calibrate eye control*; save. Record the report in the §4 TP-ACC template, with the condition "typing, session A".
3. **Introduction** (5 min): on *Try the keyboard*, the experimenter shows how letters, groups, *More*, Delete, Space, Shift and, for Greek, Accent work, and where word suggestions appear. The participant types a few words of their own choice, which are not recorded.
4. **Practice block** (about 8 min at 3 words per minute): Home, *Typing test (pilot)*, the language, *Practice: 5 phrases*. Read out the screen's instruction: copy the phrase above the keys as quickly and accurately as possible, then select Done, and correct a mistake only if you notice it. Do not coach during a block. Transcribe the results; they do not count for G4.
5. **Break** (5 min).
6. **Block 1** (about 16 to 19 min). Transcribe the results.
7. **Debrief** (2 min): comfort and eye strain.

**Session B (about 60 minutes)**

1. **Positioning and a new calibration** (5 min), because mount and posture differ between days. Record the report with the condition "typing, session B".
2. **Block 2** (about 16 to 19 min). Transcribe the results.
3. **Break** (5 min).
4. **Block 3** (about 16 to 19 min). Transcribe the results. Block 3 is the one Gate G4 uses: it comes after the practice block and two measured blocks.
5. **Questionnaires** (10 min), on paper: the six NASA-TLX ratings for the Block 3 task (Hart and Staveland, 1988), without the pairwise comparisons of the subscales that a weighted score needs, then SUS for the keyboard (Brooke, 1996).
6. **Debrief** (3 min).

**Results screen.** After a block, the app shows one line per finished phrase (words per minute, selections per character, error rate, corrections) and the block's means. They disappear when the screen closes. Transcribe every line and check it against the screen before leaving it. Take no photographs.

**Stopping rules.** §3's rules apply. A block may also be ended with *End block*: the finished phrases stay in the results. The experimenter ends a block that reaches 25 minutes. Record every early end and its reason.

### 6.4 Result templates

One row per phrase, and one per block; pseudonymous ID only.

**TP-UX-02, per phrase**

| ID | Language | Session | Block | Phrase | Words per minute | Selections per character | Error rate (%) | Corrections |
|---|---|---|---|---|---|---|---|---|

**TP-UX-02, per block**

| ID | Language | Block | Phrases finished | Ended early (reason) | Mean words per minute | Mean selections per character | Mean error rate (%) | Level (A or B) | Small-screen notice | Calibration median error (cm) |
|---|---|---|---|---|---|---|---|---|---|---|

**Questionnaires**

| ID | Language | NASA-TLX: six ratings | NASA-TLX: raw score (mean of the six ratings) | SUS score |
|---|---|---|---|---|

### 6.5 Analysis and the G4 decision

1. For each participant and language, take the Block 3 means that the app shows. Each is the unweighted mean over the block's finished phrases. The error rate is the MSD error rate. It is never below the not corrected error rate (TEST_PLAN §4.1), so the criterion below is at least as strict as the gate's wording.
2. A participant who finished fewer than 5 phrases in Block 3 counts as not reaching the criteria, and the reason is reported.
3. **G4 passes in a language** if at least 70 % of that language's participants (at least 5) reach a Block 3 mean of **at least 3 words per minute** and a Block 3 mean error rate of **at most 5 %**. **G4 passes** if it passes in English and in Greek. Gate G4's other conditions are checked in CI (the `GreekRules` tests) and in DECISIONS.md (the licence review).
4. This rule was proposed by the developer. The study lead may change it before the first session and records the rule used in DECISIONS.md.
5. Report, per language and block, the medians and interquartile ranges of words per minute, selections per character, error rate and corrections, which show learning across blocks; and the medians and ranges of the NASA-TLX and SUS scores. NASA-TLX is reported as the Raw TLX, the mean of the six ratings: Hart (2006) describes this variant as dropping the weighting process, the ratings being "simply averaged or added", and it spares participants the 15 pairwise comparisons of the six subscales. Score SUS as its source describes (Brooke, 1996); its scoring rule could not be read here (feasibility report, Appendix A), so the study lead takes it from the source.
6. Compare with published results only loosely. The phrases are EyeAccess's own, written in the form of the set published by MacKenzie and Soukoreff (2003): lower case, no punctuation, and pilot participants are not the intended users.
7. **If G4 fails:** apply PROJECT_PLAN §4: larger groups, stronger prediction or Dasher-style entry, evaluated in Phase 6. Record the decision, the data summary and this protocol's version in DECISIONS.md.

**References:** citations in this document are listed in full in the [feasibility report](FEASIBILITY_REPORT.md#references).
