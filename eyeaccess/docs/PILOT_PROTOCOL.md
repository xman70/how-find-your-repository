# EyeAccess: Pilot Protocol (Decision D4): Phase 3 gaze pilot, Phase 4 typing pilot and Phase 5 browsing pilot

**Status:** ready to run; **not yet run**. No participant data exists. §1 to §5 describe the Phase 3 gaze pilot; §6, added in Phase 4 (10 December 2026), describes the typing pilot; §7, added in Phase 5 (11 December 2026), describes the browsing pilot.
**Purpose:** collect the evidence for Gate G3 (PROJECT_PLAN §4): TP-ACC-01 to TP-ACC-05 and TP-UX-01 (TEST_PLAN §4.2 and §5); for Gate G4: TP-UX-02 (§6); and for Gate G5: TP-UX-03 (§7).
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
| App state | Fresh install or *Delete all data*; camera permission granted; *Camera setup* shows a good position before calibrating; screen rotation locked in the device settings (unlocked only for the landscape condition), because gaze control turns off in an orientation without a calibration. Version 0.8.1-phase8 or later: in every earlier build no calibration can finish (PROJECT_PLAN §8.9, item 24), and Android turns the screen off in the middle of a task, because nobody touches the phone (ADR-022) |

Phones report their physical pixel density, which the app uses to convert pixels to centimetres. Before the first session on a device, the experimenter measures one on-screen distance with a ruler (for example the width of the calibration report's screen) and records the ratio to the app's value, so that results can be corrected if the device reports its density wrongly.

## 3. Session procedure

Each step lists what the participant does, what the experimenter records and the test it serves. The app shows every number on its result screen; the experimenter transcribes them. **The app stores none of them and exports nothing** (TEST_PLAN §7).

1. **Briefing and consent** (5 min).
2. **Positioning** (2 min): *Camera setup*; adjust the mount until the positioning check is good.
3. **TP-ACC-01 and TP-ACC-02** (5 min): *Calibrate eye control*. Nine calibration targets, then twelve validation targets. Record from the report: typical distance from the target (cm and degrees), pointer steadiness (RMS precision, cm), frames without the face or with eyes closed (data loss), check targets measured, recommended target size and viewing distance. If the report begins with *The pointer hardly follows your eyes* (ADR-053), record it, check the light and the position, and calibrate **once** more. The second report then counts, even if it is worse, because it is the calibration that the next steps use; record both, each in a row of its own. Without that notice, do not repeat a calibration because its numbers are poor. Save the calibration.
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
- **App version 0.8.2-phase8 or later, and the same version for every participant.** Before 0.8.1 no calibration can finish (PROJECT_PLAN §8.9, item 24). Before 0.8.2 a participant who pauses with the eyes cannot resume with them (item 27), and in the browser the phone's own keyboard can cover the page (item 28). In some earlier versions the keyboard's keys also moved while the typed text grew (corrected in Phase 7, PROJECT_PLAN §8.8), and on small phones the words on some keys were broken (corrected in Phase 8, §8.9), so their results must not be mixed in. The same holds for the browsing pilot (§7), which uses this keyboard.
- Eye control is on (*Settings*, *Use eye control*), and the phone has a calibration made in the same session (§6.3). The typing test sizes the keys from it. If the typing test shows *Eye control is not calibrated*, stop and calibrate: results typed by touch are not study results.
- The participant types **by gaze only**. The experimenter touches the phone only to start a block, and records any other touch.
- For each session, record:
  - the calibration report's median error (cm) and recommended target size;
  - whether the keyboard shows each letter on its own key (Level A) or letters in groups such as *abc* (Level B);
  - whether it shows the notice that the screen is too small for the recommended key size;
  - whether the participant can read every key, suggested words included, from where they sit (ADR-008).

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

## 7. Phase 5: browsing pilot (TP-UX-03, Gate G5)

The gaze pilot's labelling applies here too: the results are **non-representative** of the intended users (Istance et al., 2012). The ten tasks are those of TEST_PLAN TP-UX-03, done on Wikipedia in the participant's language, in the order below, so that each task starts where the one before ended.

### 7.1 Participants and consent

- §1 applies: ethics review where required, the exclusions and the consent points 1 to 5. The consent also says that:
  6. the participant browses only the pages of the task sheet, signs in nowhere and types nothing personal;
  7. the websites visited receive the requests as from any browser: the phone's internet address and the pages asked for. EyeAccess itself sends nothing anywhere (ADR-015) and saves no list of the pages visited (each tab remembers its pages in memory until it closes); the experimenter clears the browsing data and removes the bookmark after the session.
- Each participant browses in a language they read and write fluently: English (`en.wikipedia.org`) or Greek (`el.wikipedia.org`). The phone's language, and so the app's, is set to the same language.
- **At least 5 participants.** People from the earlier pilots may take part; record whether they did.

### 7.2 Task sheet, fixed before the first session

Wikipedia's articles change, so the study lead fixes the details before the first session and keeps the sheet unchanged for every participant of a language. For each language the sheet names:

- **Article A**, whose title is typed in task 2: a stable article, about 10 to 20 letters long, without accents in English and with at most one in Greek;
- **Fact F** in article A, at least two screens below the top of the article (a year, a number or a name), and the question that asks for it;
- **Link L1** in article A, in its first screen and visible without scrolling, to another article (task 4);
- **Link L2** in article A, to a third article (task 10).

The study lead then does a **dry run** on the study phone, by gaze. A task that fails in it is a finding about EyeAccess and is recorded. Only when the cause is the site (an article or link that no longer exists, a page that differs on the phone) may the study lead change that detail; record the change. If Wikipedia changes a detail between sessions, the experimenter records the change and uses the nearest equivalent.

### 7.3 Set-up

- As §6.2: a mount, eyes 30 to 40 cm from the screen, ordinary indoor light, portrait, rotation locked, Wi-Fi. Eye control is on, with a calibration made in the same session.
- **Before each session:** in the browser, *Menu*, *Clear browsing data*, *Clear*; in *Menu*, *Bookmarks*, no bookmark is listed. Google Safe Browsing stays off, the default. Close the browser.
- Record: the device, the Android version, the version of Android System WebView (About screen), the calibration report's median error, the keyboard level (letters on their own keys, Level A, or in groups, Level B), and whether a window of the phone itself, such as its own keyboard, ever appeared (none should, ADR-054).
- The participant uses **gaze only**. The experimenter touches the phone only as §7.4 allows, and records every touch.

### 7.4 Procedure

About 45 minutes: briefing and consent (5 min); positioning and calibration (5 min, recorded as in §4 with the condition "browsing"); introduction (5 min); the ten tasks (about 20 to 25 min); debrief (5 min).

**Introduction.** The experimenter opens Home, *Web browser (experimental)* and shows, on a page that no task uses and whose first screen has links (for example `www.gov.uk`; the first screen of `example.com` has none any more): the toolbar (Back, the address, Menu, Up, Links, Area, Down); *Links*, the list of links and controls on the visible part of the page, five at a time; *Area*, a choice of one of six parts of the page (fewer on a very small phone), which lists what is in it; the menu (Forward, Reload, Tabs, Bookmarks, *Bookmark this page*, *Clear browsing data*, *Close the browser*); and how the keyboard opens for an address or a page's field. Then *Menu*, *Clear browsing data*, *Clear*. The participant tries Up and Down once.

**Tasks.** For each task, the experimenter reads the task aloud from the sheet, then starts a stopwatch. The task is **completed** when the screen shows its end state below. Do not coach. If the participant asks for help, or has made no progress for 60 seconds, the experimenter may give **one hint**, naming the control to use (for example, "use Links"); record it. A task not completed within its limit (5 minutes for tasks 1 and 2, 3 minutes for the others) is ended: the experimenter brings the browser to its end state by touch, which counts against that task only, and the next task starts from there.

| Order | TP-UX-03 task | What the experimenter reads (in the participant's language) | Expected steps | End state |
|---|---|---|---|---|
| 1 | (1) open a site by typing its address | "Open Wikipedia by typing its address." | Address; type `en.wikipedia.org` or `el.wikipedia.org`; Done | Wikipedia's main page is shown |
| 2 | (9) type into a site's search field | "Search Wikipedia for article A, and open it." | Links (or Area); *Text field*: Wikipedia's search; type the title; Done; then Links again and the article among the suggestions, or the search button and then the article. EyeAccess has no Enter key for pages, so a page's own button sends a search | Article A is shown |
| 3 | (3) scroll to find a fact | The sheet's question about fact F. | Down, until the fact shows | The participant says fact F correctly |
| 4 | (2) follow a named link | "Follow the link L1, using Area." | Up to the top if needed; Area; the part of the page with L1; *Link*: L1 | The article of L1 is shown |
| 5 | (4) go back | "Go back to article A." | Back | Article A is shown |
| 6 | (7) add a bookmark | "Bookmark this page." | Menu; *Bookmark this page* | *Bookmark saved.* is shown |
| 7 | (5) open a new tab | "Open a new tab." | Menu; Tabs; *Open a new tab* | The new tab's start page is shown |
| 8 | (8) open a bookmark | "In the new tab, open your bookmark." | Article A in the start page's bookmarks, or Menu; Bookmarks; article A | Article A is shown in the second tab |
| 9 | (6) switch tabs | "Go back to the first tab." | Menu; Tabs; the first tab | The first tab is shown; Tabs lists it with *Shown now* below its name |
| 10 | (10) use the links list to open a link | "Using Links, open the link L2." | Links; *More* until L2 shows, or Down first; *Link*: L2 | The article of L2 is shown |

**Recording.** For each task: completed without touch (yes or no), time in seconds, errors, hint (yes or no), and any touch and by whom. An **error** is a selection that does not lead towards the end state by the expected steps or another route to it, as the experimenter observes: for example a wrong list item, or a page opened by mistake and left with Back. Starting a route again counts once.

**After the tasks.** Debrief (comfort, eye strain, what was hardest). Then the experimenter, by touch: *Menu*, *Clear browsing data*, *Clear*; *Menu*, *Bookmarks*, *Remove* for each bookmark. Take no photographs.

**Stopping rules.** §3's rules apply.

### 7.5 Result templates

One row per task, and one per participant; pseudonymous ID only.

**TP-UX-03, per task**

| ID | Language | Order | Completed without touch | Time (s) | Errors | Hint | Touch (by whom, why) | Notes, for example a site difference |
|---|---|---|---|---|---|---|---|---|

**TP-UX-03, per participant**

| ID | Language | Tasks completed without touch (of 10) | Hints | Total time (min) | Calibration median error (cm) | Keyboard level (A or B) | WebView version | Took part in earlier pilots |
|---|---|---|---|---|---|---|---|---|

### 7.6 Analysis and the G5 decision

1. For each participant, count the tasks completed without touch. A hint does not change this count, but hints are reported with it.
2. **TP-UX-03 passes** if at least 70 % of the participants (at least 5) complete **at least 8 of the 10 tasks** without touch. Gate G5 asks for ≥ 8 of 10 tasks; this rule, like G4's, asks it of most participants rather than of one.
3. This rule was proposed by the developer. The study lead may change it before the first session and records the rule used in DECISIONS.md.
4. Report, per language and task: how many participants completed it without touch, the median and range of the time, the errors and the hints. A task that most participants failed points to the capability to fix or remove (Gate G5's fallback).
5. **Gate G5** also needs zero failures in TP-SEC-01 to TP-SEC-09 and passes of TP-PRIV-01 to TP-PRIV-06 (TEST_PLAN §3.5 and §7). Record the decision, the data summary and this protocol's version in DECISIONS.md.
6. **If G5 fails:** apply PROJECT_PLAN §4: fix, or remove the failing capability from the MVP.

**References:** citations in this document are listed in full in the [feasibility report](FEASIBILITY_REPORT.md#references).
