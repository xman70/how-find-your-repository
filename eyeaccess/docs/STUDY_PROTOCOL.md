# EyeAccess: Study protocol for intended users (Gate G6)

> **Results pending, 24 December 2026.** Phase 8's last CI run is still running. A name in double braces stands for a value that it will give; until then, no sentence with such a name says that the run has passed.

| Item | Entry |
|---|---|
| **Full title** | Usability, workload and safety of a camera-based eye-gaze, head-control and scanning interface on Android phones for adults with severe motor impairments: a descriptive mixed-methods study |
| **Short title** | EyeAccess intended-user study |
| **Protocol version** | Draft 0.4, 24 December 2026. Draft 0.1 (18 December 2026) was changed for the selection test and key sizes with head control (§1 item 8, §9.3, §9.4, §18); draft 0.2 (20 December 2026) and draft 0.3 (22 December 2026) for the build to study (§1 item 8). |
| **Status** | **Draft for ethics review. Not submitted and not approved. No participant has been recruited and no data exists.** Nothing in this document reports a result. |
| **App version studied** | 0.8.2-phase8 (commit `{{COMMIT}}` or later), or a later version fixed before the first session (§1, item 8). The version is recorded at every session and never changed during a participant's sessions. |
| **Sponsor** | To be named (owner decision D5) |
| **Chief investigator** | To be named |
| **Clinical partners** | To be named: occupational therapists, speech and language therapists, or the participants' own clinicians (D5) |
| **Ethics committee** | To be named |
| **Data protection officer** | To be named |
| **Registration** | The sponsor decides whether the study is registered in a public study registry before recruitment |

**Related documents:** [Test plan](../TEST_PLAN.md) §8.2 sets the requirements this protocol meets · [Project plan](../PROJECT_PLAN.md) §4, Gate G6 · [Pilot protocol](PILOT_PROTOCOL.md), whose procedures this protocol adapts · [Device tests](DEVICE_TESTS.md), which run on the study phones first · [Decisions](../DECISIONS.md) ADR-007, ADR-015 and ADR-036 to ADR-042.

> EyeAccess has **not** been tested with the people it is meant for. This protocol describes how such a test would be done. It does not show that the app is safe or suitable for anyone, and the app must not be described as ready for people with disabilities until a study like this one has been done and reported.

---

## 1. Preconditions: nothing starts until all of these are met

1. **Ethics approval** of this protocol and of every participant document: information sheets, consent forms, questionnaires and the interview guide, in each language used (owner decision D5).
2. **Clinical partners** named, trained in EyeAccess (§8.4) and available for every session (D5).
3. **Regulatory status confirmed in writing** by a regulatory adviser, for each country where sessions take place. The adviser states whether the study is a clinical investigation of a medical device under Regulation (EU) 2017/745 (the MDR) or national law, and which authorisations it then needs. This moves the regulatory part of owner decision D7 forward from Phase 8 to before the study. The reasons:
   - Whether software is a medical device depends on the intended purpose the manufacturer states (Keutzer and Simonsson, 2020; Desteghe et al., 2026).
   - National authorities interpret the MDR differently for the same study: six of 14 countries placed one multinational trial outside the MDR, and the others applied different MDR routes to it (Desteghe et al., 2026).
   - EyeAccess's documents say that it is not a medical device and make no medical claims (feasibility report §5.4). That is the project's position, not a regulatory determination.
   - The text of the Regulation was not consulted for this draft, because its official site could not be reached from the build environment. The adviser checks this section against it.
4. **Data protection** confirmed by the sponsor's data protection officer (§13.5).
5. **Insurance or indemnity** for the sponsor and the investigators, as the sponsor requires.
6. **Pilots and device checks done first:**
   - the Phase 3 to 5 pilots with adults without motor impairments (owner decision D4; [pilot protocol](PILOT_PROTOCOL.md)), so that the study is not the first use of each task by anyone;
   - the [device tests](DEVICE_TESTS.md) D-1 to D-3 and D-11 to D-13, and step 3 of D-15 (calibrating, pausing and browsing with the eyes, and a screen that stays on), on every study phone, with results recorded. A study phone that fails D-1, D-2, D-13 or the screen check is not used.
7. **Participant materials in each language** (English, Greek or both). Each translation is checked by a bilingual clinician, with back-translation where the committee requires it.
8. **The study build is fixed and recorded.** It is the Phase 8 build (version 0.8.2-phase8, commit `{{COMMIT}}` or later; the debug or release build, never the `spike` build) or a later one. **No earlier build may be used:** before 0.8.1 no calibration could finish (PROJECT_PLAN §8.9, item 24), before 0.8.2 a participant who paused with the eyes could not resume with them (item 27), and no release build before Phase 8 could follow a face (ADR-049). In this build the selection test (TP-UX-01) also works with head control, key sizes from an eye-gaze calibration are not used with head control (ADR-037), the gaze keyboard's keys stay in place while the typed text grows (PROJECT_PLAN §8.8), the words on keys and quick answers are never broken (§8.9), and the screen stays on while the app follows the eyes or the head (ADR-022). Every study phone runs the same build for the whole study.

---

## 2. Background and rationale

**The need.** People with amyotrophic lateral sclerosis (ALS), high spinal cord injury, brainstem stroke and similar conditions may lose the use of their hands and speech while keeping control of their eyes or head. Dedicated eye-tracking communication devices help many of them:

- Among 35 regular users with ALS, tetraplegia and anarthria, eye-tracking communication devices reduced communication disability and were associated with better quality of life (Caligari et al., 2013).
- In a telephone survey of 30 people with advanced ALS, the median daily use was 300 minutes. Seven of them (23.3%) used their device little, mainly because of eye-gaze tiredness and oculomotor dysfunction (Spataro et al., 2014).
- In users with motor impairments who spelled through a browser-based interface over four sessions, an eye tracker gave a higher information transfer rate and a higher System Usability Scale (SUS) score than a P300 brain-computer interface, with lower workload (Pasqualotto et al., 2015).

**The gap.** Those devices use infrared illumination and dedicated hardware. EyeAccess uses only an Android phone's front camera, which is far less accurate (feasibility report §2). It therefore also offers head control, camera-based scanning with one switch, and an experimental pursuit panel (ADR-036, ADR-037 and ADR-040). The Phase 3 to 5 pilots use adults without motor impairments, and results from such participants do not show that a gaze interface suits people with severe motor impairments (Istance, Vickers and Hyrskykari, 2012). Only a study with intended users can show whether, and for whom, EyeAccess works.

**Fatigue.** Eye-gaze tiredness limits the use of dedicated devices (Spataro et al., 2014), and digital eye strain may affect 50% or more of computer users (Sheppard and Wolffsohn, 2018). Sessions are therefore short, broken up and monitored (§11).

**Inclusion and consent.** People with complex communication needs are often left out of research because of assumptions about their capacity to consent, which conflicts with the United Nations Convention on the Rights of Persons with Disabilities (Taylor and Balandin, 2020). Accessible consent takes more time and communication methods beyond speech, and consent continues through a study rather than being given once (Cameron and Murphy, 2007). The format of information can be chosen for each person: with people with aphasia, a structured tool predicted the best format for 11 of 13 participants, and 9 of 10 preferred adapted formats (Jayes and Palmer, 2014). A helper chosen by the participant can support the consent conversation while the decision stays with the participant (Stein and Brady Wagner, 2006). Interviews can be adapted for people who use augmentative and alternative communication (AAC) and tire easily, for example online, jointly with a helper, or by email (Wilson and Turner, 2024). This protocol uses all of these (§7 and §10.3).

**Ethical framework.** The study follows the principles of the Declaration of Helsinki (World Medical Association, 2024) as the ethics committee applies them.

---

## 3. Aims, research questions and Gate G6

**Aim.** To describe whether, how well and at what cost in effort adults with severe motor impairments can use EyeAccess to select controls, type short phrases and do basic web tasks, with which control method and settings, and what stops them.

| No. | Research question | Main measures (§10) |
|---|---|---|
| RQ1 | Which control methods can each participant use to complete the core tasks (§9.7)? | Core-task completion, time, hints |
| RQ2 | How accurate is gaze pointing for each participant in their usual position, and does it change during a session? | Calibration report; accuracy checks at the start and end of sessions |
| RQ3 | What typing speed and error rate do participants reach, with which method? | Typing-test results (TP-UX-02, adapted) |
| RQ4 | How usable, demanding and tiring do participants find EyeAccess? | SUS; Raw TLX (optional); tiredness and eye-discomfort ratings |
| RQ5 | What barriers and safety problems arise? | Observations; stop reasons; incidents |
| RQ6 | What would EyeAccess need before it could be used in daily life? | Interview themes |

**Gate G6** (project plan §4) needs: the study completed under ethics approval; SUS reported, with a design target of 70 or more; no safety incident (as defined in §12.4); and participants who do not reach G3-level gaze accuracy completing the core tasks through scanning or head control. The study is descriptive: it reports each participant's results and does not test hypotheses. G6 is assessed from those results (§14.4).

---

## 4. Design

- **Type:** descriptive, mixed-methods usability and feasibility study, with repeated sessions and comparisons within each participant. It is not a trial of a treatment and has no clinical outcome.
- **Sessions:** a screening and consent visit, then up to four sessions per participant (§9), at least a day apart and within six weeks. A session can be split across days if the participant tires.
- **Setting:** where the participant usually spends their day (home, care setting or clinic), as the participant and the clinical partner prefer, provided the set-up in §8 can be met.
- **No randomisation and no control group.** The order in which control methods are tried follows the clinical partner's assessment of what each participant can do (§9.3), and is recorded. Results are not used to claim that one method is better than another in general.

---

## 5. Participants

### 5.1 Sample

- **Target:** 8 to 12 participants, with at least 4 for each language studied. This is set by feasibility, not by a power calculation: the study is descriptive and reports each participant's results.
- **Purposive sampling:** the clinical partners aim for variety in diagnosis, in the control of the eyes and of the head, in the use of glasses and in age, because Gate G6 needs participants who cannot reach G3-level gaze accuracy as well as those who can.
- The committee and the clinical partners may set another number; it is recorded as an amendment (§17).

### 5.2 Inclusion criteria

1. Aged 18 or over.
2. A severe motor impairment that makes using a phone by touch difficult or impossible, as judged by the clinical partner. Examples: ALS or motor neurone disease, high spinal cord injury, brainstem stroke, cerebral palsy, muscular dystrophy.
3. At least one of: voluntary eye movements; voluntary head movements of about 10 degrees each way; one reliable voluntary movement that can press a switch or make a facial gesture.
4. An established way to communicate (speech, AAC, an alphabet board, or reliable yes and no signals) that is good enough to take part in the consent conversation and to give the stop signal (§7.4), as confirmed by the speech and language therapist.
5. Reads English or Greek.
6. Can see the phone's screen at 30 to 40 cm with their usual glasses or lenses.
7. Has the capacity to consent to this study, assessed for this decision with the participant's own communication method and the supports in §7 (§5.4).

### 5.3 Exclusion criteria

1. Photosensitive epilepsy reported by the participant or their clinician. EyeAccess shows no flashing content, but sessions involve sustained looking at a screen; the same rule applies in the pilots.
2. An eye condition for which the participant's clinician advises against sustained screen use.
3. Acute illness or medical instability, as judged by the clinical team. The person may join later.
4. A set-up in which the phone cannot be mounted safely (§8.2).
5. Taking part in another study at the same time that the clinical team judges would add too much burden.

### 5.4 Capacity

- Capacity is assessed for this decision, at the time it is made, by a member of the clinical team with the communication supports in §7. A communication impairment is not a reason to assume that capacity is missing (Taylor and Balandin, 2020).
- **Adults who lack capacity to consent are not included in this version.** Including them would need the safeguards that the law of the study's country sets, and the committee's approval of an amendment.
- If capacity appears to change during the study (for example, during illness), sessions stop until the clinical team has reassessed it.

---

## 6. Recruitment

1. The clinical partners identify people who may be eligible and make the first approach. The research team contacts only people who agree to this.
2. People may also hear of the study from patient associations or clinics that the sponsor approves. Anyone who responds is passed to a clinical partner, who checks eligibility.
3. The information materials (§7.1) are given at least 48 hours before the consent conversation, or longer if the committee requires it or the person asks.
4. Taking part, declining or withdrawing never affects the person's care, services or relationship with their clinicians. The clinical partner says this before the research team is involved.
5. Travel or other costs of taking part are reimbursed as the sponsor's policy and the committee allow. Payment is never large enough to influence the decision.
6. A screening log records the number of people approached, the number found eligible, the number who agreed and the reasons people did not take part, without names.

---

## 7. Accessible consent

### 7.1 Information materials

- An **information sheet** in plain language, in English or Greek, with the key points of Appendix D. It is available in large print, in an easy-read version with pictures, and as a file that can be read on the participant's own device or AAC system.
- The format for each person is chosen with the speech and language therapist, who asks the participant which format they prefer (Jayes and Palmer, 2014).
- A short **demonstration** of EyeAccess by the investigator, on the study phone, so that the participant sees what the sessions involve.

### 7.2 The consent conversation

1. **Present:** the investigator; the speech and language therapist or another clinical partner who knows the participant's communication method; and, if the participant wishes, a **helper** of their choice (a family member, a carer or a friend). The helper supports communication; the decision is the participant's (Stein and Brady Wagner, 2006).
2. **Communication:** the participant's own method throughout: speech, AAC, an alphabet board, partner-assisted scanning, or yes and no signals. **EyeAccess is never used for the consent conversation**, because it is the thing being studied.
3. **Pace:** the conversation may be split across visits. Each key point is presented in turn, and the participant may ask questions.
4. **Checking understanding:** the investigator asks short questions about the key points (Appendix C), for example "Can you stop whenever you want?" and "Does the app record pictures of your face?". Misunderstandings are explained again. If understanding cannot be shown, the person is not enrolled and is thanked.
5. **Decision:** the participant states their decision by their own method. A decision not to take part is accepted without further persuasion.

### 7.3 Recording consent

- The participant signs the consent form, or makes a mark, if they can.
- Otherwise, an **independent witness** (not the helper and not a member of the research team) observes consent given by the participant's own method, and signs to confirm it. The method used is written on the form.
- The committee and the law of the study's country decide which of these forms are acceptable; the form used is recorded.
- The participant receives a copy in their chosen format.

### 7.4 Ongoing consent and the stop signal

- **Ongoing consent:** at the start of every session, the investigator asks whether the participant still wants to take part, and watches during the session for signs that they do not, such as turning away, closing the eyes for long periods or signs of distress (Cameron and Murphy, 2007). Any sign of dissent pauses the session, and the investigator asks.
- **Stop signal:** before the first task of the first session, the participant, the clinical partner and the investigator agree a stop signal that **does not depend on EyeAccess**: a word, a sound, a symbol on the participant's own AAC, a gesture, or the participant's established "no" signal. It is tested before any task. For a participant whose only reliable signal is with the eyes (including blinks), that signal is used for the stop signal, and the investigator or clinical partner watches the participant's face throughout. This signal belongs to the participant's own communication; it is not a selection method of EyeAccess, where blinking is never the default (ADR-007).
- The participant's **own communication aid stays within reach or sight, switched on and usable, throughout every session**. EyeAccess is never the only channel of communication.

### 7.5 Withdrawal

- The participant may withdraw at any time, by any means, without giving a reason and without any effect on their care.
- On withdrawal, the participant chooses whether the data already collected may be kept or must be deleted. Deletion is possible until the analysis is locked (§14.5); after that, the data are pseudonymous and are no longer linked to the participant.
- A clinical partner may also end a participant's involvement for their well-being (§11.3). The reason is recorded.

---

## 8. Equipment and set-up

### 8.1 Study phones and app

- Phones from the device matrix in the test plan (§9), each passing the device tests listed in §1. The make, model, Android version and EyeAccess version are recorded at each session.
- EyeAccess is installed **only on the study phones**. Nothing is installed on, or changed in, the participant's own devices.
- Each participant uses one study phone for all their sessions where possible. Before a phone is given to a new participant, the investigator selects *Settings*, *Delete all data* and confirms. At the end of each participant's last session, the same is done.
- The app is used in the participant's language: chosen in the app's *Language* setting on Android 13 and later, or in the phone's settings on Android 9 to 12 (ADR-042).
- EyeAccess cannot unlock a phone. It keeps the screen on while it follows the participant's eyes or head, but a member of the team must be present to unlock the phone if someone presses its power button or if eye control is turned off.

### 8.2 Mounting and position

- The occupational therapist chooses and positions the mount (for example, a clamp arm on a wheelchair, bed or table), so that the phone is 30 to 40 cm from the participant's eyes, facing them, in portrait, with screen rotation locked.
- The mount must not be able to fall on the participant, press on them or block their view of their own communication aid. The occupational therapist checks it before each task.
- Ordinary indoor light, with no bright window behind the participant.
- *Camera setup* in EyeAccess is used to check the position before calibrating or setting up head control.

### 8.3 Switches

For scanning, a participant may select with:

- the **Select** bar at the bottom of the screen, by gaze or head control;
- a **switch** connected through a switch interface that sends the Space or Enter key to the phone (for example over USB or Bluetooth);
- the **facial gesture switch** (experimental): opening the mouth, raising the eyebrows, smiling, or closing both eyes for at least 0.8 seconds (ADR-040).

Scanning runs with the camera, so it needs eye gaze or head control to be set up, even when a switch selects (ADR-036). The participant's own switches are used only with their agreement and their clinician's, and are returned to their usual set-up afterwards.

### 8.4 Training of the team

Before the first session, each investigator and clinical partner:

1. completes the device tests D-11 to D-13 on a study phone (to learn every control method);
2. learns the participant-facing parts of this protocol: the stop signal, the stop rules, breaks and incident reporting;
3. learns, from the speech and language therapist, how to be a communication partner for people who use AAC, including not speaking for the participant and allowing time.

---

## 9. Procedures

### 9.1 Overview

| Visit | Content | Active use of EyeAccess |
|---|---|---|
| Visit 0: screening and consent | Eligibility; information; consent (§7); agreeing the stop signal; demonstration | None by the participant |
| Session 1: set-up and selection | Positioning; trying the control methods the clinical partner suggests; calibration or head-control set-up; selection test or core tasks CT1 and CT2 | At most 30 minutes |
| Session 2: typing | Keyboard introduction; typing test practice block; core task CT3 | At most 30 minutes |
| Session 3: browsing | Browser introduction; core task CT4; further browsing tasks if the participant wishes; Quick answers (optional) | At most 30 minutes |
| Session 4: use and views | Free use; questionnaires (§10.2); interview (§10.3) | At most 20 minutes, plus questionnaires and interview |

- **Session length:** at most 60 minutes including set-up and breaks, and **at most 30 minutes of active use**, unless the clinical partner sets a shorter limit before the session. The participant may always stop earlier. These limits are proposals for the committee and the clinical partners; the limits used are recorded.
- **Breaks:** at least every 10 minutes of active use, and whenever the participant asks (§11).
- **Touch by the team:** the investigator touches the phone only to start a test, to recover from a state the participant cannot leave, or when the participant asks. Every touch is recorded. All EyeAccess controls also work by touch, so the team can always recover.
- **Ratings at every session:** tiredness and eye discomfort (§10.1) at the start, at every break and at the end.
- **Accuracy checks:** with eye gaze, *Check eye-control accuracy* at the start and the end of each session after Session 1 (TP-ACC-05, adapted).

### 9.2 Visit 0: screening and consent

1. The clinical partner confirms the inclusion and exclusion criteria (§5).
2. Information and the consent conversation (§7). If the participant agrees, consent is recorded (§7.3).
3. The stop signal is agreed and tested (§7.4).
4. The investigator records, with the participant's agreement: age band (18–39, 40–59, 60–79, 80 or over); diagnosis group; usual access method and communication aid; glasses or lenses (yes or no); language. Nothing else about the participant is recorded.
5. Demonstration of EyeAccess by the investigator.

### 9.3 Session 1: set-up and selection

1. Ongoing consent (§7.4); ratings (§10.1).
2. Positioning (§8.2) and *Camera setup*.
3. **Eye gaze**, if the participant has voluntary eye movements: *Calibrate eye control*; save; transcribe the calibration report (median error in cm and degrees, RMS precision, data loss, recommended target size). If the report says that the pointer hardly follows the eyes (ADR-053), that is a result about the app, not about the participant, and is recorded; the participant decides whether to calibrate once more, to go on to step 5 or 6, or to stop. Otherwise the *Selection test (pilot)*: the 3 × 6 grid, then the 2 × 4 grid, 30 prompted targets each, as in the pilot protocol §3 step 4, without the reading passage. A grid is skipped if the participant or the clinical partner asks.
4. **G3-level accuracy** is noted for each participant who used eye gaze: met if they reach at least 90% correct selections on the 3 × 6 grid, a median error of 1.5 cm or less and an RMS precision of 0.5 cm or less (project plan §4, G3).
5. **Head control**, if the clinical partner suggests it, or if eye gaze did not reach G3-level accuracy and the participant wishes to try it: *Settings*, *Control methods*, *Set up head control*; read the screen's explanation that head control follows the head, not the eyes; *Set the centre*; choose the head turn (10 to 30 degrees) with the occupational therapist. EyeAccess then asks *Keep head control?* and returns to eye gaze if nobody answers (ADR-037); the investigator explains this beforehand. Then the *Selection test (pilot)* with head control: the 3 × 6 grid, then the 2 × 4 grid, as in step 3. The grid sized from a calibration is not offered with head control, because its size comes from eye-gaze accuracy. These results describe head control; G3-level accuracy (step 4) is noted for eye gaze only.
6. **Scanning**, if the clinical partner suggests it, or if neither eye gaze nor head control was usable for direct selection: *Control methods*, *Scanning*; choose the select input (§8.3) and the scanning step time with the clinical partner, starting at the default of 1.5 seconds and making it longer if the participant needs more time to react (ADR-036). If the facial gesture switch is used, set it up on its screen and check, with *Try it*, that the gesture is detected when made and not otherwise.
7. **Core tasks CT1 and CT2** (§9.7) with each method that the participant can use, in the order tried.
8. Debrief: comfort, tiredness and anything confusing, by the participant's own method.

### 9.4 Session 2: typing

1. Ongoing consent; ratings; positioning; with eye gaze, a new calibration (posture differs between days) or *Check eye-control accuracy*, as the participant prefers; with head control, *Set the centre again*.
2. **Introduction** on *Try the keyboard*, as in the pilot protocol §6.3, step 3. The participant may type a few words of their own choice, which are not recorded and which EyeAccess does not keep.
3. **Core task CT3:** *Typing test (pilot)*, the participant's language, *Practice: 5 phrases*. Read out the screen's instruction. Transcribe the results screen (per phrase: words per minute, selections per character, error rate, corrections) before leaving it; take no photographs.
4. **Optional:** one block of 10 phrases, if the participant wishes and the clinical partner agrees, with a break before it.
5. Record the method and settings used, and the note the typing test showed about key size:
   - with head control, the keys always use the smallest size, 1.2 cm, and the test says so, because the eye-gaze calibration does not apply to head control;
   - with eye gaze, the keys follow the calibration of this screen orientation; without one they use 1.2 cm, and the test notes that eye control is not calibrated;
   - with scanning, the keys follow the pointer in use, as above; scanning, not pointing, selects them, so the number of keys on a page sets how long a scan takes.
6. Debrief.

### 9.5 Session 3: browsing

1. Ongoing consent; ratings; positioning; calibration or centre as in §9.4.
2. **Introduction** to *Web browser (experimental)*, as in the pilot protocol §7.4.
3. **Core task CT4** (§9.7), on Wikipedia in the participant's language, from the task sheet fixed for the browsing pilot (pilot protocol §7.2).
4. **Further browsing tasks** from the pilot protocol §7.4, if the participant wishes and time allows.
5. **Quick answers (optional, experimental):** if the participant wishes and moving targets do not trouble them, turn it on (*Control methods*, *Show Quick answers on the home screen*), open it, and select Yes, No and Help in turn when asked. Record whether each was selected by following it, by dwell or by touch. The investigator explains first that **Help shows and speaks the word but does not call anyone**, and that Quick answers is not an alarm.
6. After the session: *Menu*, *Clear browsing data*, *Clear*, and remove any bookmark (pilot protocol §7.3).
7. Debrief.

### 9.6 Session 4: use and views

1. Ongoing consent; ratings; positioning.
2. **Free use** (up to 20 minutes): the participant chooses what to do with the method they prefer, for example typing a message, browsing a site of their choice or trying speech output. Nothing typed or visited is recorded. Speech output, if used, comes from the phone's own text-to-speech engine with an offline voice (ADR-041).
3. **Questionnaires** (§10.2), with breaks as needed.
4. **Interview** (§10.3).
5. Thanks; information about how the results will be shared (§15).
6. *Delete all data* on the study phone (§8.1).

### 9.7 Core tasks

Core tasks are fixed before the first session and are the same for every participant. A core task is **completed** when the participant does it with the method being assessed, without anyone touching the phone, within the time limit, and with at most one hint naming the control to use.

| Task | What the participant does | End state | Time limit |
|---|---|---|---|
| **CT1 Navigate** | From Home, open *Settings*, then go back to Home | Home is shown | 3 minutes |
| **CT2 Pause and resume** | Pause control (*Pause*, at the top right), then resume it (*Resume*, in the same place) | Control is active again | 3 minutes |
| **CT3 Type** | Finish at least 3 of the 5 phrases of the typing test's practice block | The practice block's results are shown with 3 or more finished phrases | 25 minutes (the pilot's block limit) |
| **CT4 Browse** | Open Wikipedia by typing its address, follow the task sheet's link L1, then go back | Article A's link target was shown, then the previous page | 5 minutes for the address, 3 minutes for each other step |

The clinical partner may set longer limits for a participant before the session; the limits used are recorded. The speed and errors of CT3 are recorded (§10.1) but are not part of completion.

---

## 10. Measures

### 10.1 Measures recorded during sessions

| Measure | Test plan item | How it is recorded |
|---|---|---|
| Calibration report: median error (cm and degrees), RMS precision, data loss, recommended target size | TP-ACC-01, -02 | Transcribed from the report screen |
| Accuracy at the start and end of a session | TP-ACC-05, adapted | *Check eye-control accuracy*, transcribed |
| Selection test: correct, wrong, timed out, median time to a correct selection | TP-UX-01, adapted | Transcribed from the results screen |
| Core tasks CT1 to CT4: completed or not, time, hints, touches | TP-UX-01 to -03, adapted | Stopwatch and session record (Appendix A) |
| Typing: words per minute, selections per character, error rate, corrections | TP-UX-02, adapted | Transcribed from the results screen |
| Browsing tasks beyond CT4 | TP-UX-03, adapted | As in the pilot protocol §7.5 |
| Method and settings: pointer (eye gaze or head control), selection (dwell or scanning), dwell time, scanning step, head turn, gesture and sensitivity, speech on or off, rest reminder | none | Session record |
| Tiredness and eye discomfort, each 0 (none) to 10 (worst imaginable), at the start, at each break and at the end | none | Asked by the investigator; answered by the participant's own method |
| Stops, their reasons, and incidents | none | Session record; Appendix B |

The tiredness and eye-discomfort ratings are simple numeric ratings used for monitoring (§11) and description. They are not validated instruments, and they are reported as such.

EyeAccess **stores none of these numbers and exports nothing** (ADR-015). The investigator transcribes them from the screen before leaving it.

### 10.2 Questionnaires

- **System Usability Scale (SUS)** (Brooke, 1996), for EyeAccess as the participant used it, with the method they used most. Ten items, each rated from 1 (strongly disagree) to 5 (strongly agree), scored 0 to 100. The Greek version is that of Katsanos, Tselios and Xenos (2012). Bangor, Kortum and Miller (2009) give adjective ratings for interpreting scores; with few participants and an adapted administration, they are used only as context.
- **Raw NASA-TLX (optional):** the six workload ratings without the pairwise comparisons of the subscales (Hart, 2006), for the typing task. It is used only if the clinical partner and the participant judge that the ratings are not too demanding.
- **Administration through AAC:**
  - The investigator reads each item aloud and shows it in large print, with the response options on a card.
  - The participant answers by their own method: pointing, eye-pointing at the card, or partner-assisted scanning, in which the investigator points to each option in turn and the participant signals at the one they mean.
  - The investigator never suggests an answer, and records the method of administration.
  - A participant may answer over more than one sitting.
- **Limitations:** the SUS and the NASA-TLX were not developed for administration through AAC, and the Greek SUS was validated with university students rating learning management systems (Katsanos, Tselios and Xenos, 2012), not with people with motor impairments. Scores are reported with these limitations.

### 10.3 Interview

- **Topics:** what worked and what did not; which method the participant preferred and why; tiredness and comfort; set-up and positioning; whether and how they would use EyeAccess in daily life, and what it would need; anything else they want to say.
- **Adaptations** (Wilson and Turner, 2024):
  - The participant answers by their own method, with time to compose answers.
  - The interview may be split across sittings, or answered in writing in the participant's own time and passed to the investigator through the clinical partner.
  - A joint interview with the participant's helper is possible if the participant wishes; the notes mark which words are the participant's and which are the helper's.
- **Recording:** no audio or video recording. The investigator writes notes during the interview and reads them back to the participant, who confirms or corrects them. Written answers are kept under the pseudonymous ID with identifying details removed.

---

## 11. Fatigue monitoring and stop rules

### 11.1 Before the first session

The clinical partner and the participant agree:

- the maximum active time per session (§9.1), and shorter limits if needed;
- the signs of tiredness or distress that this participant shows, and how the participant will signal them;
- whether the EyeAccess rest reminder is turned on (*Control methods*, *Rest reminders*). It is the participant's choice and is off by default (ADR-039); the study's breaks do not depend on it.

In 30 young adults reading on a tablet, 20-second breaks every 5, 10 or 20 minutes did not reduce symptoms compared with no break (Johnson and Rosenfield, 2022). The breaks of §9.1 therefore serve monitoring and the participant's comfort, not prevention; the 10-minute rule is a minimum, not a target.

### 11.2 Stop the session at once if

1. the participant gives the stop signal or otherwise asks to stop;
2. the participant shows signs of distress, pain, eye strain, headache or fatigue, or rates tiredness or eye discomfort 7 or more out of 10, or 3 or more points higher than at the start of the session;
3. the clinical partner has any medical concern, for example about breathing, swallowing or posture;
4. the participant's own communication aid stops working or cannot be reached;
5. the mount or other equipment becomes unsafe.

After a stop, the clinical partner checks the participant. The investigator records the reason (Appendix A) and offers to continue another day. A session stopped under rule 2 or 3 is reported as an adverse event (§12).

### 11.3 End a participant's involvement if

1. the participant withdraws (§7.5);
2. the clinical partner judges that continuing may harm the participant;
3. the participant no longer has capacity to consent (§5.4);
4. two sessions in a row stop under rule 2 or 3 of §11.2, unless the participant and the clinical partner agree to continue with shorter sessions.

---

## 12. Safety and incident reporting

### 12.1 Foreseeable risks

| Risk | Mitigation |
|---|---|
| Tiredness and eye strain | Short sessions; breaks; ratings; stop rules (§11) |
| Neck strain with head control | Head turn chosen with the occupational therapist; small ranges allowed; breaks |
| Frustration or distress when a method fails | Clear explanation that the app, not the participant, is being tested; the participant chooses what to try; stop rules |
| Communication breakdown | Own communication aid kept available (§7.4); stop signal independent of EyeAccess |
| Equipment falling or pressing | Mount chosen and checked by the occupational therapist (§8.2) |
| Unintended selections | Dwell is the default, not blinking (ADR-007); pause is always available; the browser opens only https pages and never another app (ADR-030) |
| Mistaking Quick answers' Help for a call for help | Explained before use; Help calls no one (§9.5) |
| Privacy | No images, recordings or typed text kept (§13); browsing data cleared after each session |

### 12.2 Definitions used in this study

These working definitions are proposals. If the study is a clinical investigation under the MDR or national law (§1, item 3), the definitions and reporting rules that apply there replace them.

- **Adverse event:** any unfavourable medical occurrence in a participant during a session or within 24 hours after it, whether or not related to EyeAccess or the study.
- **Serious adverse event:** an adverse event that leads to death, is life-threatening, leads to hospital admission or a longer stay, or causes lasting disability; or any other event that the ethics committee defines as serious.
- **Device deficiency:** a failure of EyeAccess or the study equipment, for example a selection the participant did not intend that had an effect that mattered to them, the app not responding, the camera failing during a task, or a mount slipping.
- **Communication incident:** the participant could not communicate something important during a session, including a stop signal that was missed or not understood.
- **Privacy incident:** any recording, storage or disclosure of information beyond what §13 allows, such as a photograph of the screen or of the participant.

### 12.3 Reporting

1. The investigator records every adverse event, device deficiency, communication incident and privacy incident on the form in Appendix B on the day it happens, including expected ones such as tiredness.
2. Serious adverse events, communication incidents and privacy incidents are reported to the chief investigator within 24 hours. The chief investigator reports serious adverse events to the ethics committee within the time the committee sets, and privacy incidents to the data protection officer at once.
3. The clinical partner manages the participant's care; the study never delays it.
4. **Pause rule:** after any serious adverse event that is possibly related to EyeAccess or the study, or any communication incident, all sessions stop until the chief investigator, the clinical partners and, if it requires, the ethics committee have reviewed it.
5. Device deficiencies are also recorded as issues for the development team, without any participant details.

### 12.4 Safety incidents for Gate G6

For Gate G6, a **safety incident** is any serious adverse event, any adverse event judged at least possibly related to EyeAccess or to the study's procedures, any communication incident or any privacy incident. Expected, mild effects listed in §12.1 that resolve with rest within the session (such as tiredness or eye discomfort) are recorded and reported as adverse events, but they count as safety incidents only if they end a participant's involvement (§11.3) or last more than 24 hours. This reading of the gate's "no safety incident" is a proposal for the owner and the committee to confirm before the study.

---

## 13. Data management and privacy

### 13.1 What is recorded

- The numbers of §10.1, transcribed from the app's screens; the session records (Appendix A); the incident forms (Appendix B).
- Questionnaire answers (§10.2).
- Interview notes and written answers, with identifying details removed (§10.3).
- The few participant details of §9.2 (age band, diagnosis group, usual access method and communication aid, glasses, language).
- Consent forms and the key that links names to pseudonymous IDs (for example S01 to S12).

### 13.2 What is never recorded

- **No camera images, video or audio** of participants. No photographs of the screen.
- **No landmark traces** from participants. Traces for the replay tests come only from consenting team members (test plan §8.1).
- **Nothing the participant types or visits in EyeAccess.** The typing test's phrases are set by the study; the results screen shows only rates. Words typed in practice or free use, pages visited and bookmarks are not written down, and browsing data is cleared after each session.
- EyeAccess itself stores no camera image, typed text or browsing activity, logs none and sends none anywhere (ADR-015). It keeps only its settings and calibration on the study phone, and these are deleted at the end of each participant's sessions (§8.1).

### 13.3 Storage and access

- Paper records are kept in a locked cabinet, and electronic records on encrypted storage that the sponsor controls. No cloud service is used unless the data protection officer approves it.
- Consent forms and the key are kept apart from all other records.
- Only the named research team has access. Data are not passed to anyone outside the sponsor.

### 13.4 Retention

- The key and the consent forms are kept until the end of the retention period the sponsor and the committee set, then destroyed. If they set none, the key is destroyed when the analysis is published, as in the pilot protocol §1.
- Pseudonymous research data are kept for the period the sponsor's policy sets.

### 13.5 Data protection (to be confirmed)

Health information about participants is a special category of personal data under the EU General Data Protection Regulation (Regulation (EU) 2016/679). Before the study, the data protection officer confirms in writing:

- the lawful basis for processing and the condition for processing special-category data;
- whether a data protection impact assessment is needed;
- the information given to participants about their rights and how to use them;
- the retention periods of §13.4.

This section was not checked against the Regulation's text, which could not be reached from the build environment.

---

## 14. Analysis

### 14.1 Quantitative

- Each participant's results are reported individually, as a case series: methods used, accuracy, core tasks, typing, browsing, SUS, Raw TLX if used, and ratings.
- Across participants: medians and ranges, and counts (for example, "5 of 9 participants completed CT3 with scanning"). No statistical tests, no imputation of missing data, and no generalisation to people with these conditions.
- SUS scores are reported for each participant, with the median and range, against the design target of 70.

### 14.2 Qualitative

Interview notes, written answers and the investigator's observations are analysed thematically (Braun and Clarke, 2006): becoming familiar with the data, generating codes, searching for themes, reviewing them, defining and naming them, and writing up. A second researcher reviews the codes and themes, and disagreements are discussed and recorded.

### 14.3 Integration

A joint table brings together, for each participant and method, the measures and the themes, so that, for example, a low SUS score can be read alongside what the participant said about it.

### 14.4 Gate G6

The study's results are set against Gate G6 (project plan §4):

1. completed under ethics approval: yes or no;
2. SUS reported, with the median and range against the design target of 70;
3. safety incidents as defined in §12.4: number and description;
4. among participants who did not reach G3-level accuracy (§9.3), the number who completed all four core tasks through scanning or head control.

The outcome is recorded in the project plan §8 and the test plan §3. If G6 fails, Phase 6 continues and there is no release (project plan §4).

### 14.5 Locking the analysis

The analysis is locked when all participants have finished. After that, the key is no longer used and withdrawals cannot remove data (§7.5); participants are told this at consent.

---

## 15. Reporting and dissemination

- Results are reported in aggregate and as pseudonymous cases, without names, places, dates of sessions or combinations of details (such as a rare diagnosis with an age band) that could identify someone.
- Quotations are used only with the participant's permission, given at consent, and without identifying details.
- Every participant is reported, including those who stopped early, with the reasons.
- Results that show EyeAccess failing are reported as fully as those that show it working.
- Participants receive a plain-language summary of the results in their chosen format.
- No report may describe EyeAccess as ready for people with disabilities on the basis of this study alone; the report states the study's size and limits.

---

## 16. Risks, burdens and benefits

- **Benefits:** no direct benefit is expected. Participants may learn about access methods, and their experience will shape whether and how EyeAccess develops.
- **Burdens:** up to five visits of up to an hour each, with breaks; the effort of using an unfamiliar method; questionnaires and an interview.
- **Risks:** as in §12.1, mitigated as described there.
- **Balance:** the risks are those of short, supervised use of a phone screen, with the participant's own communication aid always available and the right to stop at any time. The committee judges the balance.

---

## 17. Deviations and amendments

- Any departure from this protocol is recorded in the session record, with the reason, and reviewed by the chief investigator.
- Changes to the protocol or the participant materials are made only as amendments approved by the committee before they are used, except changes needed at once to protect a participant, which are reported to the committee as it requires.
- The chief investigator reviews each session's records within a week.

---

## 18. Open points for the sponsor and the committee

1. The sponsor, chief investigator, clinical partners, committee and data protection officer (front table; owner decision D5).
2. The regulatory status (§1, item 3), and whether the definitions of §12.2 must be replaced.
3. The acceptable forms of recording consent (§7.3).
4. The session limits (§9.1) and the target sample (§5.1).
5. The reading of "no safety incident" for Gate G6 (§12.4).
6. The data protection points of §13.5 and the retention periods of §13.4.
7. Whether the study is registered in a public registry.
8. Which build of EyeAccess the study uses (§1, item 8), and whether head-control accuracy should be measured, for example with the selection test, before typing (ADR-037: key sizes do not yet follow head-control accuracy).

---

## Appendix A: Session record sheet

One sheet per session, pseudonymous ID only.

| Field | Entry |
|---|---|
| Participant ID / session number / date | |
| Investigator / clinical partner present | |
| Ongoing consent confirmed (yes / no) | |
| Phone, Android version, EyeAccess version | |
| Setting (home, care setting, clinic) | |
| Session limits used (total and active minutes) | |
| Pointer method; selection method; select input | |
| Settings: dwell time, scanning step, head turn, gesture and sensitivity, speech, rest reminder | |
| Calibration report or accuracy checks (start, end) | |
| Selection test results | |
| Core tasks CT1 to CT4: completed (yes / no), time, hints, touches | |
| Typing results (per phrase) | |
| Tiredness and eye discomfort (start / each break / end) | |
| Breaks taken (times) | |
| Stops: time, rule (§11.2), what happened | |
| Incidents (form numbers, Appendix B) | |
| Deviations from the protocol | |
| Notes, without identifying details | |

## Appendix B: Stop and incident form

| Field | Entry |
|---|---|
| Form number / participant ID / session / date and time | |
| Type: adverse event, serious adverse event, device deficiency, communication incident, privacy incident | |
| What happened, in order, without identifying details | |
| What was done, and by whom | |
| Outcome (resolved during the session, resolved later, continuing) | |
| Relation to EyeAccess or the study (not related, unlikely, possibly, probably, certainly), judged by the clinical partner | |
| Expected (listed in §12.1)? | |
| Reported to (chief investigator, committee, data protection officer), when | |
| Safety incident for Gate G6 (§12.4)? | |

## Appendix C: Consent checklist

| Step | Done |
|---|---|
| Information given at least 48 hours before, in the format chosen with the speech and language therapist | |
| Participant's own communication method used; EyeAccess not used | |
| Helper present if the participant wished, and their role explained | |
| Capacity for this decision assessed by the clinical team | |
| Understanding checked: voluntary; may stop at any time by the stop signal; no effect on care; what the sessions involve; no pictures, recordings or typed text kept; what is written down; risks (tiredness, eye strain); Quick answers' Help calls no one; what happens to data on withdrawal | |
| Decision given by the participant | |
| Consent recorded by signature, mark or witnessed (§7.3); method written on the form | |
| Permission for quotations: yes / no | |
| Stop signal agreed and tested | |
| Copy given in the chosen format | |

## Appendix D: Key points for the information sheet

The final wording is written with the speech and language therapist and approved by the committee. It covers:

1. What EyeAccess is: an app being developed that lets a phone be used with the eyes, the head or a switch. It is experimental and has not been tested with people like the reader before.
2. Why the person is invited, and that they do not have to take part.
3. What taking part involves: the number, length and place of sessions; breaks; questionnaires; an interview.
4. That their own communication aid stays with them, and that they can stop at any time with a signal they choose.
5. What the camera does: it looks at the face to move the pointer; pictures are analysed on the phone and never recorded, saved or sent.
6. What is written down, who sees it, how it is kept and for how long; what is never recorded.
7. Possible discomforts (tiredness, eye strain) and how they are managed.
8. That Quick answers' Help does not call anyone.
9. That there is no direct benefit.
10. What happens if they withdraw, and what happens to their data.
11. Who to contact with questions or complaints, including someone outside the research team.

---

## References

Bangor, A., Kortum, P. and Miller, J. (2009) 'Determining what individual SUS scores mean: adding an adjective rating scale', *Journal of Usability Studies*. Available at: https://scispace.com/papers/determining-what-individual-sus-scores-mean-adding-an-251iu29hod. *(Volume and pages not verified.)*

Braun, V. and Clarke, V. (2006) 'Using thematic analysis in psychology', *Qualitative Research in Psychology*, 3(2), pp. 77–101. doi: 10.1191/1478088706qp063oa.

Brooke, J. (1996) 'SUS: a "quick and dirty" usability scale', in Jordan, P.W. et al. (eds) *Usability evaluation in industry*. CRC Press. doi: 10.1201/9781498710411-35.

Caligari, M., Godi, M., Guglielmetti, S., Franchignoni, F. and Nardone, A. (2013) 'Eye tracking communication devices in amyotrophic lateral sclerosis: impact on disability and quality of life', *Amyotrophic Lateral Sclerosis and Frontotemporal Degeneration*. doi: 10.3109/21678421.2013.803576.

Cameron, L. and Murphy, J. (2007) 'Obtaining consent to participate in research: the issues involved in including people with a range of learning and communication disabilities', *British Journal of Learning Disabilities*. doi: 10.1111/j.1468-3156.2006.00404.x.

Desteghe, L., Önder, R., van Deutekom, C., Maas-Soer, E.L., Van Gelder, I.C., Rienstra, M. and Heidbüchel, H. (2026) 'One medical device regulation, many country interpretations: lessons learned from EHRA-PATHS software tool use in a clinical trial', *Europace* (conference abstract). doi: 10.1093/europace/euag105.1259.

Hart, S.G. (2006) 'NASA-Task Load Index (NASA-TLX); 20 years later'. SAGE Publications. doi: 10.1177/154193120605000909.

Istance, H., Vickers, S. and Hyrskykari, A. (2012) 'The validity of using non-representative users in gaze communication research', in *Proceedings of the Symposium on Eye Tracking Research and Applications (ETRA '12)*. New York: ACM. doi: 10.1145/2168556.2168603.

Jayes, M. and Palmer, R. (2014) 'Initial evaluation of the Consent Support Tool: a structured procedure to facilitate the inclusion and engagement of people with aphasia in the informed consent process', *International Journal of Speech-Language Pathology*. doi: 10.3109/17549507.2013.795999.

Johnson, S.E. and Rosenfield, M. (2022) '20-20-20 rule: are these numbers justified?', *Optometry and Vision Science*. doi: 10.1097/OPX.0000000000001971.

Katsanos, C., Tselios, N. and Xenos, M. (2012) 'Perceived usability evaluation of learning management systems: a first step towards standardization of the System Usability Scale in Greek', in *16th Panhellenic Conference on Informatics (PCI 2012)*. IEEE Computer Society. doi: 10.1109/PCI.2012.38.

Keutzer, L. and Simonsson, U.S.H. (2020) 'Medical device apps: an introduction to regulatory affairs for developers', *JMIR mHealth and uHealth*, 8(4). doi: 10.2196/17567.

Pasqualotto, E., Matuz, T., Federici, S., Ruf, C.A., Bartl, M., Olivetti Belardinelli, M., Birbaumer, N. and Halder, S. (2015) 'Usability and workload of access technology for people with severe motor impairment: a comparison of brain-computer interfacing and eye tracking', *Neurorehabilitation and Neural Repair*. doi: 10.1177/1545968315575611.

Sheppard, A.L. and Wolffsohn, J.S. (2018) 'Digital eye strain: prevalence, measurement and amelioration', *BMJ Open Ophthalmology*, 3(1), e000146. doi: 10.1136/bmjophth-2018-000146.

Spataro, R., Ciriacono, M., Manno, C. and La Bella, V. (2014) 'The eye-tracking computer device for communication in amyotrophic lateral sclerosis', *Acta Neurologica Scandinavica*. doi: 10.1111/ane.12214.

Stein, J. and Brady Wagner, L.C. (2006) 'Is informed consent a "yes or no" response? Enhancing the shared decision-making process for persons with aphasia', *Topics in Stroke Rehabilitation*. doi: 10.1310/TSR1304-42.

Taylor, S. and Balandin, S. (2020) 'The ethics of inclusion in AAC research of participants with complex communication needs', *Scandinavian Journal of Disability Research*. doi: 10.16993/sjdr.637.

Wilson, E. and Turner, N. (2024) 'Expanding qualitative interviewing for studies involving adults with different communication needs: reflections on research with people living with motor neurone disease', *International Journal of Qualitative Methods*. doi: 10.1177/16094069241251537.

World Medical Association (2024) 'World Medical Association Declaration of Helsinki', *JAMA*. doi: 10.1001/jama.2024.21972.

### Verification notes

- Every reference above was found in a scholarly database record (SciSpace) in December 2026, and its abstract was read; the claims cited are those the abstracts make. Volume and page numbers are given only where a record showed them.
- Not consulted: the text of Regulation (EU) 2017/745 and of Regulation (EU) 2016/679, and the paragraphs of the Declaration of Helsinki. Their official sites could not be reached from the build environment. §1, §12.2 and §13.5 are therefore marked for confirmation by the sponsor's advisers.
- The Greek SUS (Katsanos, Tselios and Xenos, 2012) is cited from its database record; the Greek item wording must be taken from the publication itself before use.
