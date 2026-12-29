# LookPilot: Device test procedures

**Status:** D-1 to D-7 written in Phase 2 (9 December 2026); D-8 to D-10 added in Phase 5 (11 December 2026); D-11 to D-13 added in Phase 6 (18 December 2026; D-13 step 2.6 added on 20 December); D-14 added in Phase 7 (21 December 2026); D-15 added in Phase 8 (23 December 2026; the screen check in step 3 on 24 December, step 9 on 25 December), when D-11 and D-12 also gained the new screens. On 25 December D-5 was turned round, because the app now starts on the CPU. On 27 December step 3 of D-15 gained the pause and the browser, and all procedures were set to version 0.8.2. **None has been run yet**, so no device results exist.
**Related:** [Test plan](../TEST_PLAN.md) §3.2, §4.3 and §7 · [Project plan](../PROJECT_PLAN.md) Gates G2 and G5 · [Architecture](../ARCHITECTURE.md) §3.4, §11, §13.2 and §18 · [Decisions](../DECISIONS.md) ADR-032, ADR-033, ADR-036 to ADR-042 and ADR-045 to ADR-047 · [Study protocol](STUDY_PROTOCOL.md), which needs D-1 to D-3, D-11 to D-13 and step 3 of D-15 first

> These procedures are for the development team's own checks of the camera pipeline on real devices. They are not a study with participants. LookPilot has **not** been tested with people with disabilities and must not be described as ready for them.

---

## 1. What you need

- **Devices.** Android 9 (API 28) or later, with a front camera. Gate G2 asks for three devices from the matrix in TEST_PLAN §9: a low-end device, a mid-range **reference device** and a flagship. The G2 thresholds apply to the reference device; the others are recorded.
- **A stand or mount** that holds the device upright with the front camera at about eye level, and a tape measure.
- **For D-6 (memory readings), D-7 and D-9:** a computer with the Android platform tools (`adb`) and USB debugging turned on in the device's developer options.
- **For D-8:** a computer with the Android emulator and Wireshark's command-line tool `tshark`.
- **The debug build**, from a CI run that passed (§3), in **version `0.8.2-phase8` or later for every procedure. Do not use an earlier build:** before 0.8.1 no calibration could finish (PROJECT_PLAN §8.9, item 24), before 0.8.2 nobody could end a pause with their eyes (item 27), and no release build before Phase 8 could start the face model (ADR-049). D-14 uses the `spike` build (`0.8.2-phase8-spike` or later) and the spikes' own builds instead. The About screen shows the version and, from Phase 5, the version of Android System WebView, which shows the web pages; record both.

## 2. Privacy rules for testers

- LookPilot saves no pictures. **Do not take screenshots or screen recordings of the Camera setup screen**: they would capture the camera picture. Copy the numbers by hand into the template (§6).
- Record numbers and short notes only. Use a tester code, not a name.
- Run the procedures on yourself, or on a colleague who has agreed to take part.

## 3. Installing the build

**From a CI run.** Open the workflow run for the commit you are testing, download the `eyeaccess-build-reports` artifact and unzip it. The app is `eyeaccess/app/build/outputs/apk/debug/app-debug.apk`. Install it with:

```bash
adb install -r app-debug.apk
```

Or copy the file to the device and open it there; Android asks you to allow installs from that source.

**The release build** (for D-15; from version `0.8.2-phase8` on). On the phone itself, without a computer:

1. In the phone's browser, sign in to GitHub and open the page of the CI run. Runs are listed on the repository's *Actions* page, and the reports name the run to use.
2. Under *Artifacts*, download `eyeaccess-release-test-apk`. GitHub keeps it for 90 days.
3. Open the downloaded zip file in the phone's file manager, extract `eyeaccess-release-test.apk` and open it. Allow installs from that source when Android asks, and turn that permission off again afterwards.
4. Google Play Protect may warn that it does not know the app, and "may ask you to send unknown apps to Google" (Google Play Help, n.d.). The tests do not need that; you can say no.

Every CI run signs with a new key, so remove an older LookPilot before you install another one. That deletes its data.

**Or build it yourself** (JDK 17 and the Android SDK; the build downloads the face model and checks its SHA-256):

```bash
cd eyeaccess
```

```bash
./gradlew :app:installDebug
```

The application ID is `io.github.xman70.browser` (decision D2). Older builds are called EyeAccess on the phone and have the ID `com.example.eyeaccess`. Android treats them as another app and installs both side by side, so remove the old one first. Open LookPilot, finish onboarding and choose **Camera setup** on the home screen.

**In these procedures, *Home* is the screen with the title *LookPilot*.** It opens after the welcome screen's *Continue*, and later whenever the app starts.

## 4. Before each measurement session

1. Charge the device to at least 80 %. For the soak test (D-6), unplug the charger.
2. Close other apps and turn off battery saver.
3. Turn off adaptive brightness and set a fixed brightness. Note the level.
4. Note the room temperature if you can, and the light: bright office, dim room, or a window behind you.
5. Put the device in the mount, upright (portrait), with the front camera at about eye level and **35 cm** from your eyes.

The Camera setup screen keeps the display on while it is open.

---

## 5. Procedures

### D-1 Camera permission (TP-INST-04, manual cases)

Start from a fresh installation: uninstall LookPilot and install it again.

| Step | Do this | Expected |
|---|---|---|
| 1 | Home, then **Camera setup** | "LookPilot needs the camera", an **Allow camera access** button and a "For helpers" card. The camera is off: on Android 12 and later, no camera indicator appears in the status bar. |
| 2 | **Allow camera access**; in Android's window choose **Don't allow** | "Camera access was not allowed", with **Ask again** |
| 3 | **Ask again**; choose **Don't allow** again | On Android 11 and later, Android stops showing its window after a second refusal. "Camera access is still off", with **Open app settings** and **Ask again** |
| 4 | **Ask again** | Usually no window appears, because Android remembers the refusal. The screen stays as in step 3. |
| 5 | **Open app settings**, then Permissions, Camera, **Allow only while using the app**; return to LookPilot | The picture appears. The status changes from "Starting the camera and the face model…" to "Face found" or "Face not found". |
| 6 | While the camera runs, open Android Settings, then Apps, LookPilot, Permissions, Camera, **Don't allow**; return to LookPilot | Android normally ends an app's process when one of its permissions is revoked. No crash message. Camera setup asks for the camera again. |
| 7 | Allow the camera again. On Android 12 or later, turn off **Camera access** in Quick Settings while Camera setup is open | The picture goes blank. The advice says "It is too dark" and adds "If the picture stays black, check that camera access is on in Quick Settings". Android may also show its own window offering to unblock the camera. When camera access is back on, the picture returns. |
| 8 | Start another app that uses the camera, such as a video call, then open Camera setup (or use split screen) | Either LookPilot gets the camera, or it shows "The camera is in use". When the other app releases the camera, LookPilot should start again without help. Record which happened. |

**Pass:** each step as expected, and no crash in any step.

### D-2 Camera only while the screen is visible (TP-INST-05, manual)

Android 12 and later shows an indicator in the status bar while any app uses the camera. Do this before the first calibration, or with *Use eye control* off in LookPilot's settings: with a calibration the camera also runs on every other screen of LookPilot (ADR-022).

1. Open Camera setup. The camera indicator appears.
2. Press Home. The indicator disappears shortly afterwards.
3. Return to LookPilot. The camera starts again.
4. Go back to the LookPilot home screen. The indicator disappears.
5. Optional: Android Settings, then Security and privacy (or Privacy), **Privacy dashboard**, Camera. LookPilot's camera use should match the times Camera setup was open.

**Pass:** the camera is never in use while Camera setup is not on screen.

### D-3 Positioning advice

From the good position (35 cm, centred, upright, light in front), change one thing at a time and read the advice:

| Change | Expected advice |
|---|---|
| Good position | "Face found. Your position is good." and four lines marked OK |
| Move to about 20 cm | "Move a little further from the screen." |
| Move to about 60 cm | "Move a little closer to the screen." |
| Move towards each edge of the picture | The matching "near the … edge" or "near the top/bottom" line |
| Tilt your head sideways by about 15° | "Your head is tilted. …" |
| Dim the room | "It is too dark. …" |
| Sit with a bright window behind you | "There is bright light behind you. …" |

The thresholds are initial values (ARCHITECTURE §3.4). Advice that comes too early or too late is a finding for Phase 3, not a Gate G2 failure. Record what you saw.

### D-4 Landmark checks (ARCHITECTURE §18)

Turn on **Tester measurements**. The landmarks are drawn on the picture.

1. Blue dots should sit on **your own left eye**, which appears on the right side of the mirrored picture. Orange dots should sit on your right eye.
2. "Left and right check" should read: "landmark 263 is to the right of 33 in the camera image, as expected if left means your left".
3. Look at the screen from 35 cm and copy the two "Iris centre check" values. Repeat twice more, a few seconds apart.

**Pass:** items 1 and 2 as described. Item 3 is recorded only: Phase 3 chooses between the documented iris centre points and the ring means.

### D-5 Benchmark (TP-PERF-01) and processor comparison (TP-PERF-05)

1. Good light, 35 cm, portrait. If you wear glasses, run the benchmark once with them and once without, and record both.
2. Open Camera setup and wait for "Face found. Your position is good."
3. Turn on **Tester measurements**. It should read "Processor: main processor (CPU)", the default since Phase 8 (ADR-006).
4. Press **Reset measurements**. Look at the screen normally for **5 minutes**: read the text, blink as usual, keep your head roughly still. "Measuring for" shows the time.
5. At 5:00, copy every value in the panel into the template (the CPU column).
6. Press **Use the GPU**. No emulator could use it, so this is the first time that it runs. If the panel says the GPU failed, copy the reason; the app goes on with the CPU. If the app closes, or no longer finds your face, write that down and start the app again: it is back on the CPU. Otherwise, when a face is found again, press **Reset measurements**, measure for 5 minutes and copy the values (the GPU column).
7. Press **Use the CPU** to return to the default.

**What latency means here:** the time from the app receiving a camera frame to the face result being ready. It does not include the camera's own delay or the display (TP-PERF-02).

**Pass (Gate G2, reference device, default processor):** processed frames per second, median **≥ 20**; latency median **≤ 70 ms** and 95th percentile **≤ 120 ms**; face found in **≥ 95 %** of processed frames. For TP-PERF-05, the faster processor that ran without errors should be the default; today the default is the CPU. The GPU becomes the default only if it was faster and ran without errors on every phone you tested.

### D-6 30-minute soak (TP-PERF-03)

1. Charge to at least 80 % and unplug. Fixed brightness. Note the room temperature.
2. Memory readings need `adb`. A USB cable charges the device, which spoils the battery figure. Either use wireless debugging (Android 11 and later) or accept that the battery drop of that run is not meaningful. Without a computer, skip the memory column.
3. Open Camera setup, turn on **Tester measurements**, press **Reset measurements** and start a timer.
4. Stay in front of the device for **30 minutes**. Short absences are fine (the status shows "Face not found"), but do not leave the screen.
5. At 0, 5, 10, 15, 20, 25 and 30 minutes, record: processed frames per second, latency 95th percentile, the temperature status (now and highest), the frame-rate limit and the battery level. With `adb`, also record memory: run

   ```bash
   adb shell dumpsys meminfo io.github.xman70.browser
   ```

   and copy the number that follows the first `TOTAL` in the output (the total PSS, in kB).
6. At 30:00, copy the whole panel as well.

**Pass:** no crash or "has stopped" message; memory shows no upward trend, which we define as the 20-, 25- and 30-minute readings each within 10 % of the 10-minute reading; the temperature timeline and the battery drop are recorded. Note whether the frame-rate limit ever engaged.

### D-7 Storage check, 10-minute version (TP-PRIV-03; needs a computer)

The automated test runs the camera for a set time, then searches the app's storage for image files and for files the size of a camera frame. CI runs a 20-second version on emulators. To run the 10-minute version on a connected device:

```bash
cd eyeaccess
```

```bash
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=eyeaccess.app.CameraSetupTest -Pandroid.testInstrumentationRunnerArguments.eyeaccessSessionSeconds=600
```

Sit in front of the device while it runs (about 11 minutes). The test deletes LookPilot's settings before it starts. Gradle installs the app and its tests for the run.

**Pass:** `BUILD SUCCESSFUL`, with no failed test. The first test (`step1…`) is skipped when the camera permission was already granted at installation; that is expected.

### D-8 Network audit (TP-PRIV-04; needs a computer with the emulator and `tshark`)

**What it shows.** That LookPilot makes no network connection while its browser is not used, and that while browsing it connects only to the sites opened, the hosts their pages load and services of WebView itself. The emulator's `-tcpdump` option "captures network packets and stores them in a file", every packet of the virtual device, for Wireshark to read (Android emulator command-line guide). Other apps' traffic is in the file too, so a baseline recording without LookPilot is made first, and each recording starts from a wiped device so that the three begin alike.

**Set-up.** An emulator (AVD) made from the API 36 Google APIs x86_64 image, as in CI, for example named `EyeAccess_API36`, and the debug build `app-debug.apk`.

1. **Baseline, 10 minutes.** Start the emulator:

   ```bash
   emulator @EyeAccess_API36 -wipe-data -no-snapshot -tcpdump baseline.cap
   ```

   When the home screen shows, install LookPilot but do not open it:

   ```bash
   adb install -r app-debug.apk
   ```

   Wait 10 minutes, then close the emulator.
2. **(a) LookPilot without the browser, 10 minutes.** Start the emulator again with `-tcpdump no-browsing.cap` and the same other options, and install the app. Open LookPilot, finish onboarding, open Settings, Privacy and About, Camera setup (the emulator's camera) and *Try the keyboard*, and type a few words. Keep using these screens for 10 minutes, then close the emulator.
3. **(b) Browsing.** Start the emulator with `-tcpdump browsing.cap` and install the app. Open LookPilot, finish onboarding and open the browser. Type these addresses one after the other, and on each page choose *Links* once and wait one minute: `en.wikipedia.org`, `www.gov.uk`. Then choose *Menu*, *Clear browsing data*, *Clear*, which closes every tab; **note the time**; go to Home and wait 5 minutes. Close the emulator.
4. **List the host names** that each recording asked the DNS server for, and the server names of its TLS connections:

   ```bash
   for f in baseline no-browsing browsing; do tshark -r "$f.cap" -Y "dns.flags.response == 0" -T fields -e dns.qry.name | sort -u > "$f-names.txt"; tshark -r "$f.cap" -Y "tls.handshake.type == 1" -T fields -e tls.handshake.extensions_server_name | sort -u >> "$f-names.txt"; done
   ```

   Then the names that are not in the baseline, for (a) and for (b):

   ```bash
   comm -13 <(sort -u baseline-names.txt) <(sort -u no-browsing-names.txt)
   ```

   ```bash
   comm -13 <(sort -u baseline-names.txt) <(sort -u browsing-names.txt)
   ```

   If `tshark` reports an unknown field, look up the field's current name in Wireshark's display filter reference.
5. **Optional, per app.** Before closing the emulator in (a) and (b), save the network statistics. The Android dumpsys guide shows per-UID statistics with `adb shell dumpsys netstats detail`, and finding the app's UID with `adb shell dumpsys package <package> | grep userId`:

   ```bash
   adb shell dumpsys package io.github.xman70.browser | grep userId
   ```

   ```bash
   adb shell dumpsys netstats detail > netstats.txt
   ```

   The entries marked `uid=` with that number give LookPilot's received and sent bytes. The guide's sample output includes "Pending bytes", so the most recent traffic may not be counted yet; the recordings are the main evidence.

**Pass:**

- **(a)** No name beyond the baseline. If one appears, repeat (a) once; a name that appears again is investigated, and the per-app statistics show whether LookPilot made the connection. LookPilot has no network code outside the browser (the source audit, TP-PRIV-05, checks).
- **(b)** Every name beyond the baseline is one of the three sites, a host that their pages load (compare with the same pages in a desktop browser's developer tools, *Network* tab), or a WebView or system service, named in the results with what it does. Safe Browsing is off by default (ADR-032): no name containing `safebrowsing` beyond the baseline. After the noted time, with every tab closed, no new connection to the three sites or the hosts their pages load (Wireshark, packets after that time).

### D-9 Transfer check (TP-PRIV-07; needs a computer)

**What it shows.** That LookPilot's data, including its bookmarks and WebView's cookies and site storage, is not copied to a new device. LookPilot excludes every domain from device-to-device transfer (ARCHITECTURE §13.2). The Android guide *Test cloud backup and device-to-device transfer* simulates a transfer on one device with a script, `test_d2d.sh`: it backs the app up with the transfer service of Google Play services, uninstalls the app, then installs it again, which restores the transferred data.

**Set-up.** A device with Android 12 or later and Google Play services, with the debug build installed by `adb install` (§3). Copy the script from the guide, unchanged, into a file `test_d2d.sh` and make it executable.

1. Open LookPilot, finish onboarding and change two settings: note them. In the browser, open `www.gov.uk`, then *Menu*, *Bookmark this page*. If the device has a front camera, calibrate eye control too.
2. Run the script:

   ```bash
   ./test_d2d.sh io.github.xman70.browser
   ```

3. If the script stops with `Backup failed`, look for the guide's "no data" message:

   ```bash
   adb logcat -d | grep -F "doesn't have any backup data"
   ```

4. If the script ends with `Done`, open LookPilot.
5. **Transfer to an iPhone (Android 16 QPR2 and later), where the device offers it.** LookPilot declares no counterpart iOS app, and the guide does not say what then happens to its data (ARCHITECTURE §13.2). Start the transfer on a test device, check whether LookPilot is listed among the apps whose data would be moved, and record what the screens say. Do not continue with your own data.

**Pass:** either step 3 finds the message for `io.github.xman70.browser`, or in step 4 LookPilot starts with onboarding, the default settings, no bookmarks and no calibration. In step 5, LookPilot is not listed. If any LookPilot data arrives, record it: a rule or a `BackupAgent` that refuses the transfer is then added, and the check repeated.

### D-10 Recents screenshot (ADR-033)

**What it shows.** From Android 13 (API 33), LookPilot asks the system not to keep a screenshot of its screen for the recents screen (`Activity.setRecentsScreenshotEnabled(false)`); the reference says the system may show the theme's window background instead. It does not stop screenshots that the user takes, and Android 9 to 12 are not covered.

1. On Android 13 or later: open a web page in the LookPilot browser, then open the recents screen (the system's overview of open apps).
2. Repeat on Android 9 to 12 if a device is available.
3. On any version: open *Try the keyboard*, choose the password field, and open the recents screen while the password keyboard is shown.

**Pass:** on Android 13 or later, the LookPilot entry does not show the page (step 1). Step 2 is recorded, not judged: there the entry is expected to show the last screen. In step 3 the entry shows no keys or text on every version (`FLAG_SECURE`, ADR-027). Do not photograph the screen; describe what it shows.

### D-11 Accessibility Scanner, TalkBack and large text (TP-A11Y-01, manual part)

**What it shows.** CI checks most screens with the Accessibility Test Framework on the API 36 emulators (TEST_PLAN TP-A11Y-01, automated part), but it cannot reach screens that need a camera, a typed text field or an open web page, and it cannot judge spoken feedback or large text. Accessibility Scanner uses the same framework on a device and suggests fixes for content labels, clickable items, contrast and more (Android Developers, 2026r). Android's targets: text contrast of at least 4.5:1 for text smaller than 18sp (14sp bold), otherwise at least 3:1; touch targets of at least 48dp × 48dp (Android Developers, 2026t). Android 14 and later scale fonts up to 200%, non-linearly (Android Developers, 2026u).

**Set-up.** Install Accessibility Scanner from Google Play and follow its own instructions to turn it on (its help is on Google's support site). Run the steps in English, then repeat steps 1 and 3 in Greek (*Settings*, *Language*, *Ελληνικά* on Android 13 or later; the phone's language on Android 9 to 12).

1. **Scanner on the screens CI cannot reach.** With the camera allowed and a face in view, run a Scanner check on each of:
   - *Camera setup* with the camera picture shown (do not photograph it; the Scanner's own report may include a screenshot, so delete each Scanner result after copying its findings);
   - *Calibrate eye control*: a calibration point, then the report;
   - *Check eye-control accuracy*: the report;
   - *Selection test (pilot)*: the 3 × 6 grid while running, then its results;
   - *Head control* while setting the centre;
   - *Facial gesture switch* with the live strength shown;
   - *Quick answers* (turn it on under *Control methods*);
   - the keyboard: *Try the keyboard*, a text field, then the password field (letters, then *More*);
   - *Typing test (pilot)*: a practice phrase, then the results;
   - the browser with `www.gov.uk` open: the toolbar, *Links*, *Area*, *Menu*, *Tabs*, *Bookmarks*;
   - the scanning **Select** bar and the paused bar (*Control methods*, *Scanning*).
   For each finding, record the screen, the control, the type (content label, touch target, contrast, other) and the suggestion. Findings on the web page's own content belong to the site; record them separately.
2. **TalkBack.** Turn on TalkBack (*Settings*, *Accessibility*, *TalkBack*). Turn eye control off first (*Settings*, *Use eye control*) so that only TalkBack acts. Then:
   - swipe through every screen of step 1 (except those that need the camera) and *Home*, *Settings*, *Control methods*, *Privacy policy*, *About*, *Licences and notices* and one licence text: every control is reached by swiping, in a sensible order, and its spoken label says what it does, briefly;
   - complete these workflows: onboarding to *Home* (after *Delete all data*); change the dwell time; open *Settings*, *Privacy policy*, read it to the end and go back, then choose *Delete all data* and cancel; type `hello` on *Try the keyboard* and select *Done*; in the browser, type `www.gov.uk`, open *Links* (if it finds nothing, choose *Down* and open it again), follow a link, go *Back*; choose a text field from *Links* and type into it (a double tap on the field itself opens no keyboard, ADR-054);
   - check that notices are read aloud: the confirmation of *Delete all data*, and the rest reminder (set *Rest reminders* to 10 minutes and keep eye control on for 10 minutes, with TalkBack on, in a separate run).
3. **Largest text.** On Android 14 or later: *Settings*, *Accessibility*, *Display size and text*, *Font size*, to the largest. Open every screen of steps 1 and 2. Text is not cut off or overlapped, every control can still be reached (by scrolling if needed), and the keyboard's keys still show their letters.
4. **Contrast in use.** With eye control on, look at the gaze pointer, the dwell progress ring and the scanning highlight on light and dark parts of the screens, and on a web page with a white ground and one with photographs. Do it once in the phone's light mode and once in its dark mode, each with *High contrast* on and off. Note any place where they are hard to see.

**Pass:** no Scanner finding of type content label, touch target or contrast on an LookPilot control remains without either a fix or a recorded reason; every TalkBack workflow is completed and every control is reached and named; no text is cut off at the largest font size. Record every finding even when it passes.

### D-12 Switch Access and Voice Access (TP-A11Y-02)

**What it shows.** Every LookPilot control is a standard control, so Android's own switch and voice tools should be able to use the whole app, including the first-run route, without LookPilot's gaze control. The Android guide describes testing with Switch Access using two switches: the volume-down key as *Next* and the volume-up key as *Select*, with auto-scan and TalkBack off, and asks whether only actionable items are highlighted, whether each is highlighted once, whether every touch gesture is available as a selectable control, whether text can be entered, and, with group selection, whether the groups are sensible (Android Developers, 2026r). Voice Access is available from Android 5.0; its set-up is in Google's help.

**Set-up.** Turn eye control off (*Settings*, *Use eye control*). Turn on Switch Access (*Settings*, *Accessibility*, *Switch Access*), assign volume down to *Next* and volume up to *Select*, and turn auto-scan off. Keep TalkBack off.

**Flows.** Run each flow with Switch Access, then with Voice Access:

| Flow | Steps | End |
|---|---|---|
| F1 First run | *Delete all data* (by touch), restart LookPilot, go through onboarding | *Home* |
| F2 Settings | Open *Settings*; change the dwell time; turn on *Reduced motion*; back | *Home* |
| F3 Camera permission | Open *Camera setup*; allow the camera in Android's dialog; back | *Home* |
| F4 Calibration route | Open *Calibrate eye control*; start; leave with *Back* | *Home* |
| F5 Typing | *Try the keyboard*: type `hi` in English, then switch to Greek and type `γεια`; delete one letter; *Done* | Text shown on the practice screen |
| F6 Browser | *Web browser (experimental)*: type `www.gov.uk`; *Links*; follow a link; *Back*; *Menu*, *Clear browsing data*, *Clear* | The cleared browser |
| F7 Control methods | *Settings*, *Control methods*: set *Rest reminders* to 10 minutes and back to *Off*; open *Head control* and close it with *Done* | *Control methods* |
| F8 Privacy | *Settings*, *Privacy policy*, back; *Delete all data*; cancel | *Settings* |
| F9 Licences | *About*, *Licences and notices*; open one licence text; back twice | *About* |

1. **Switch Access, item by item.** Run F1 to F9. At each screen, count the highlights: only actionable items, each once. Note any action that needs a touch gesture not offered as a control.
2. **Switch Access, group selection** (if the device offers it in Switch Access's settings): repeat F2 and F5. Note whether the groups are sensible, and whether the keyboard's keys can be reached in a reasonable number of steps.
3. **Coexistence.** Turn eye control on (with a calibration or head control) and repeat F2 with Switch Access. Both work, and one selection never selects twice.
4. **Voice Access.** Turn on Voice Access as Google's help describes. Run F1, F2, F5 and F6 by voice, using the names or numbers that Voice Access shows. Repeat F2 with LookPilot in Greek; record whether Voice Access understood the Greek labels, and which language Voice Access was set to.

**Pass:** F1 to F9 are completed with Switch Access with no touch; only actionable items are highlighted, each once; every control can be selected by voice by its name or number in English. The Greek results of step 4 are recorded, not judged: Voice Access's support for Greek was not confirmed when this procedure was written.

### D-13 Phase 6 control methods (ADR-036 to ADR-042)

**What it shows.** The Phase 6 modes work on a real device with a real face, as the emulator tests cannot show: ScanningOnDeviceTest and ControlMethodsTest drive the screens without camera frames, and HeadControlTest (Phase 8) moves the head pointer with a still portrait. This is a team check, not a study with participants.

**Set-up.** The mount at 35 cm (§4); a calibration made for this orientation. For step 1 you also need a Bluetooth or USB keyboard, or a switch interface that sends the Space or Enter key.

1. **Scanning** (ADR-036). *Settings*, *Control methods*, *Scanning*.
   1. Rows are highlighted in reading order, then the items of the chosen row; each stays for the scanning step (1.5 s by default). Change the step to 3.0 s and back.
   2. Select with each input: look at the **Select** bar; press Space; press Enter.
   3. While scanning, look at an ordinary control: it is not selected by dwell. Only the **Select** bar and the pause control respond.
   4. Pause control: the bar reads *Paused* and nothing is highlighted or selected until you resume.
   5. Open *Settings*, *Control methods* and turn scanning off with scanning itself.
2. **Head control** (ADR-037). *Control methods*, *Set up head control*.
   1. The screen says head control is not eye tracking. *Set the centre*; move your head during the capture once: it asks you to keep still.
   2. With a 15-degree range, reach each corner of the screen and select a control there by dwell.
   3. Change the range to 10 and 30 degrees; note how the pointer feels.
   4. After the centre is set, head control is on and *Keep head control?* asks you to select *Keep head control* within 20 seconds (in scanning mode, within 12 scanning steps if that is longer). Do nothing: LookPilot goes back to eye gaze. Set the centre again and select *Keep head control*.
   5. *Home* shows *Head control is on*. The button at the top right reads *Pause*, and a screen reader reads it as *Pause head control*.
   6. With head control on and the calibration of the set-up still saved: the *Selection test (pilot)* offers the 3 × 6 and 2 × 4 grids but not the grid sized from a calibration, and the *Typing test (pilot)* and *Try the keyboard* say that their keys use the smallest size, 1.2 cm, because the eye-gaze calibration does not apply to head control.
   7. Choose *Eye gaze* again and turn *Use eye control* off in *Settings*: the question before it says that head control and scanning stop too, and *Control methods* then says that eye control is off. Set the centre again: the pointer and the pause button appear. Do not keep head control: after 20 seconds eye control is off again (ADR-022).
3. **Facial gesture switch** (ADR-040). Scanning on; *Control methods*, the gesture switch.
   1. For each gesture (open the mouth, raise the eyebrows, smile, close both eyes for 0.8 s): *Try it* shows the strength and counts each deliberate gesture.
   2. Choose *Close both eyes*. Blink naturally for 60 seconds while watching the screen: record the count, which should stay at 0.
   3. Leave the screen; in scanning mode, the chosen gesture selects the highlighted row or item.
4. **Quick answers** (ADR-040). *Control methods*, *Show Quick answers on the home screen*; open *Quick answers*.
   1. Follow *Yes* with your eyes as it moves: it is selected and shown in large letters. Repeat for *No* and *Help*: *Help* shows the word (and speaks it if speech is on, step 6) and calls no one.
   2. Select *Recalibrate*: the calibration opens.
   3. Turn on *Reduced motion*: the answers stand still and work by dwell and touch.
5. **Rest reminders** (ADR-039). Set 10 minutes. Use eye control for 10 minutes: the banner appears at the top, blocks nothing and disappears after 20 seconds. Then pause for a minute and resume: the count starts again.
6. **Speech** (ADR-041). Turn up the phone's media volume, which Android uses for speech. *Settings*, *Speak text aloud*.
   1. With an offline voice installed for English and for Greek (in the phone's text-to-speech settings), *Speak* in the keyboard and in the browser's *Links* list speaks in the language of the text, and so does choosing *Yes*, *No* or *Help* in *Quick answers*.
   2. Put the phone in airplane mode and repeat: speech still works.
   3. Remove or disable the offline voice of one language: on the keyboard, *No voice for* and the language stand in the place of *Speak* when you type in that language; *Settings* says below the speech switch what can be done; nothing is spoken in that language.
   4. The password field shows no *Speak* button.
   5. Leave LookPilot without closing it, install that voice again, and come back: *Speak* works at once.
   6. Leave LookPilot again. In the phone's settings, under *Apps*, force the speech engine to stop (often *Speech Services by Google*). Come back: *Speak* still works.
7. **Language** (ADR-042). On Android 13 or later: *Settings*, *Language*, *Ελληνικά*: LookPilot shows itself again in Greek; the phone's *App languages* page for LookPilot shows Greek. Then *Delete all data*: LookPilot returns to the phone's language. On Android 9 to 12: the *Language* section says that LookPilot follows the phone's language.
8. **Drift correction** (ADR-038). Turn on *Correct drift from my selections*. Use eye gaze for 5 minutes: selection still works. Switch to head control: the setting has no effect (it is for eye gaze only).
9. **Storage after Phase 6.** Run D-7 again with these settings on: no new file holds camera images, typed text or browsing activity.

**Pass:** every step behaves as written. For step 3.2, record the count; any natural blink counted is a finding for ADR-040. Record every step that does not behave as written, with what happened.


### D-14 Phase 7 spikes on a test phone (ADR-045 to ADR-047)

**What it shows.** What the emulators cannot: whether the system pointer (Spike A) runs the front camera and taps in other apps with a real face, whether Android's camera indicator shows while it runs, and whether the keyboard spike (Spike B) types into other apps and keeps password fields private. The camera probe (TEST_PLAN TP-SPIKE-04) also asks the camera question of the phone maker's own Android build. This is a team check on a test phone, never on a participant's phone, and not a study. Neither spike is ready for users.

**Set-up.**

- A test phone with Android 16 or 17 (API 36 or 37), without personal accounts or data, with a PIN screen lock and with USB debugging on.
- A computer with this repository and the Android SDK's `adb`, and the three builds: `./gradlew :app:assembleSpike :spike:keyboard:assembleDebug :spike:cameraprobe:assembleDebug`.
- The mount at 35 cm (§4).

1. **Camera probe** (TP-SPIKE-04, ADR-045). Connect and unlock the phone, then run:
   `python3 -I scripts/camera_probe.py --sdk "$ANDROID_HOME" --label "<model>, Android <version>" --serial <serial> --probe-apk spike/cameraprobe/build/outputs/apk/debug --keyboard-apk spike/keyboard/build/outputs/apk/debug`.
   Keep the screen on and unlocked for the 2 minutes or so that it runs, and do not touch the phone. Record the table it prints. Afterwards check that *Settings*, *Accessibility* lists the probe's service as off and that the keyboard is the one used before (the script puts both back). Then uninstall the probe: `adb uninstall com.example.eyeaccess.spike.cameraprobe`.
2. **Spike A, the system pointer** (ADR-046).
   1. Install the spike build (`adb install app/build/outputs/apk/spike/app-spike.apk`). Open LookPilot, allow the camera and calibrate.
   2. In Android's *Settings*, *Accessibility*, open *LookPilot system pointer (experimental)* and turn it on without having agreed: the explanation screen opens and the service turns itself off.
   3. Read every section of the explanation screen. Choose *I agree*, then *Open accessibility settings*, and turn the pointer on.
   4. Open another app, for example the phone's Calculator: the pointer ring and the bar appear. Record whether **Android's camera indicator** shows in the status bar.
   5. Look at a large control in the other app for the dwell time: it is tapped once. Keep looking at it: it is not tapped again until you look away and back. Use each bar target: Back, Home, Recent apps, Notifications, Scroll up and Scroll down.
   6. Look at *Pause*: nothing is tapped while it is paused. The camera indicator stays on, as the explanation screen says, because *Resume* is selected by looking at it. *Resume* needs 1.5 times the dwell time. The bar's buttons do not move when the message below them appears and disappears.
   7. Open LookPilot: the pointer hides and the app's own gaze control works; leave LookPilot: the pointer returns. Turn eye control off in LookPilot's settings: the camera indicator goes off and the bar says that eye control is off.
   8. Lock the phone and turn the screen on without unlocking it. Record whether the pointer shows and whether it can tap on the lock screen (the spike does not check for the lock screen; ADR-046).
   9. Turn the screen off: the camera indicator goes off. Turn the screen on and unlock the phone.
   10. Look at *Turn off* (1.5 times the dwell time): the service turns itself off and the camera indicator goes off.
   11. Turn the pointer on again in Android's settings, open its explanation screen and choose *Withdraw consent*: the service turns off.
3. **Spike B, the keyboard spike** (ADR-047).
   1. Install `spike/keyboard/build/outputs/apk/debug/keyboard-debug.apk` and open *LookPilot keyboard test*. Check *Settings*, *Apps*, *LookPilot keyboard test*, *Permissions*: none.
   2. *Open keyboard settings*, turn on *LookPilot gaze keyboard (experimental)* and read Android's warning; then *Choose keyboard* and choose it.
   3. Tap *Practice text*: the keyboard opens empty, with all its keys on one page (no *More* key) and part of the app above it. Record how much of the screen it takes. Turn the phone on its side: record how many keys are on the first page. Type a word by touch and choose *Done*: the word appears in the field. Open the keyboard on the same field again: it starts empty and does not show the word.
   4. Type something and go back, once with Android's Back gesture from the screen's edge and once with the navigation bar's button, if the phone has one: the keyboard asks each time before dropping the text. Do the same with *Hide keyboard* and, if the bar has it, *Next keyboard*. Then try *Enter in field*, *Delete in field* and, if the bar has it, *Choose keyboard*. The keys do not move while the text grows.
   5. Tap *Practice password*: the typed text is masked and no word suggestions appear. Take a screenshot while the keyboard is shown: the keyboard is missing or black in it, or Android refuses the screenshot.
   6. In another app's text field, type a word with the keyboard and choose *Done*: the word appears there.
   7. With Spike A on (step 2.3), type a short word into another app's field by gaze alone. Record the time taken and the number of taps in the wrong place.
   8. Choose the phone's usual keyboard again and turn the spike keyboard off.
4. **Afterwards.** Uninstall both spikes (`adb uninstall io.github.xman70.browser.spike` and `adb uninstall com.example.eyeaccess.spike.keyboard`).

**Pass:** every step behaves as written. Record the probe's table (step 1), whether the camera indicator showed (2.4), what the pointer did on the lock screen (2.8) and the times and wrong taps of step 3.7, with every step that did not behave as written. Passing D-14 is one of the conditions Gate G7 sets for developing the system pointer further (PROJECT_PLAN §8.8).

### D-15 The release build on a phone (TP-REL-02, TP-REL-03, TP-REL-06)

**What it shows.** CI tests the release build itself on emulators (ADR-049): every screen, typing, the browser, the camera path with a synthetic picture, storage, logs and network. It cannot show the app on a real phone, with a real face, with TalkBack or Switch Access in a person's hands, or as Google Play delivers it. **This is the last check before testers get the app.** Run it once on a phone of each class you have, and again on the version installed from the internal test.

**Set-up.** Use one of these builds. Remove a debug build of LookPilot first: it has the same application ID but another signature, so Android refuses to replace it. Removing it deletes its data.

- **Best:** the version from Google Play's internal test ([RELEASE_GUIDE.md](RELEASE_GUIDE.md) §10).
- **Before you have a developer account or a key:** the release build that CI signs for tests (§3, "The release build"). It needs no computer. It is the same code as the release, but it is signed with a key that CI makes and throws away, so step 7 cannot be done with it.
- **With your own upload key:** in Android Studio, *Build*, *Generate Signed Bundle/APK*, *APK*, your key, *release*; then `adb install app-release.apk`.

1. **First start without internet.** Turn on airplane mode and open the app. Read the welcome screen and choose *Continue*. Further down on *Home*, open *Privacy policy* and read it. Go back and open *About*, *Licences and notices* and there *Read the notice: MediaPipe Tasks*. All of it opens without the internet. On the version from Google Play, the privacy policy names the developer and a contact. On the build that CI signs it says "This is a test version that has not been published", which is right there.
2. **Language and typing.** On Android 13 or later: *Settings*, *Language*, *Ελληνικά*. Every screen is in Greek even when the phone is set to English. This shows that Google Play delivered both languages. Then open *Try the keyboard*, type a few letters, turn the phone sideways and back: the letters are still there, and in both positions no word is broken and no key is cut. Do the same with *Settings* and with a web page open: sideways the buttons stand beside the content, the content has most of the height, and the page is still open.
3. **Camera and eye control.** Run D-1 (permission), D-2 (camera only while visible) and D-5 (speed). Then, with the phone in the mount:
   1. **Calibrate:** nine targets, then twelve. **Nobody has done this with their eyes before.** After the last target the report must come within a few seconds; if the screen stays on *Working…*, write that down and stop here. If the report begins with *The pointer hardly follows your eyes*, copy its numbers, check the light and your position, and calibrate again. Save the calibration.
   2. **Select.** Look at five buttons on *Home* one after another and write down how many were selected as you meant. This is a check that it works, not a measurement (that is TP-ACC-01).
   3. **Pause and go on** (ADR-023). Look at *Pause* until it reads *Resume*, and keep looking at it for five more seconds: it must not change back. Look somewhere else, then at *Resume* again: after one and a half times the dwell time it reads *Pause*, and the buttons answer again. **If it does not, write that down and give this version to nobody who cannot touch the phone.**
   4. **Browse** (ADR-054). Open `www.gov.uk` and choose a button from *Links*, for example the page's own menu. Then choose a text field from *Links*, for example the site's search, type a word and choose *Done*. The phone's own keyboard must not appear at any time. Then touch a text field with a finger: LookPilot's keyboard opens, and not the phone's.
   5. **The screen stays on** (TP-INST-14). In the phone's own display settings, set the screen timeout to its shortest value. With LookPilot open and the calibration saved, touch nothing for two minutes: the screen stays on. Select *Pause* and wait two minutes again: it stays on. Turn *Use eye control* off in LookPilot's settings and wait: the screen goes dark after the time you set. Afterwards turn eye control on again and put the phone's timeout back.
4. **Accessibility.** Run D-11 (Accessibility Scanner, TalkBack, largest text) and D-12 (Switch Access, Voice Access) on this build.
5. **Network.** Run D-8 (a) if you can. Without a computer: *Settings*, *Apps*, *LookPilot*, *Mobile data & Wi-Fi* (the name differs between phones) shows how much data the app used. Use everything except the browser for 10 minutes. The figure stays at 0 B.
6. **16 KB pages (TP-REL-02).** On a phone with the developer option *Boot with 16KB page size* (Pixel 8, 8 Pro, 8a, 9, 9 Pro, 9 Pro XL and 9a, with the updates named in Android's page-size guide): turn it on, let the phone restart, and check that `adb shell getconf PAGE_SIZE` prints `16384`. Then run steps 1 and 3 and open a page in the browser. Turn the option off again afterwards. The guide does not say whether the option erases the phone, so **read what the phone says before you agree, and use a phone without personal data.**
7. **Update.** Install a newer version over this one, as Google Play would. Settings, bookmarks and the calibration are still there.
8. **Removal.** Remove the app and install it again. It starts with the welcome screen and has no settings, bookmarks or calibration.
9. **A phone flipped over** (ADR-006, TP-INST-17). Only if the phone turns its screen to both landscape sides; turn Android's rotation lock off for this step. Hold the phone on its side and open *Camera setup*: the picture is upright and your face is found. Then turn the phone half round in one quick movement, so that the screen goes straight to the other landscape side: the picture is upright again, and your face is still found. Calibrate on this side and save. Turn the phone half round again: *Home* offers *Calibrate eye control*, but not *Quick recalibration*. Turn it back: *Quick recalibration* is there again. If the screen stops at the upright position on the way, the step has not tested what it should: try again, faster.

**Pass:** steps 1, 2, 5 and 7 to 9 behave as written; in step 3 a calibration finishes and is saved; D-1, D-2, D-11 and D-12 pass; in step 6 the app runs without a crash or a compatibility message. Record D-5 and the count of step 3. A step you could not run is "not run", never "pass".

---

## 6. Results template

Copy this block once per device, fill it in and send it back. Leave a field empty rather than guess.

```text
DEVICE
  Model, Android version, RAM:
  Class (low-end / reference / flagship):
  App version and commit (About screen; CI run):
  Date, tester code:
  Room temperature, light, distance, glasses:

D-1 PERMISSION  (yes / no + note for each step)
  1:   2:   3:   4:   5:   6:   7:   8:

D-2 CAMERA ONLY WHILE VISIBLE  (yes / no + note)

D-3 POSITIONING  (advice seen for each change)
  good:   20 cm:   60 cm:   edges:   tilt:   dim:   backlit:

D-4 LANDMARKS
  Blue on my left eye (yes / no):
  Left and right check text:
  Iris centre check, left / right (px):  1:      2:      3:

D-5 BENCHMARK                      CPU          GPU
  Processor shown:
  GPU failure reason, if any; app closed or face no longer found (yes / no):
  Analysed image size:
  Camera fps (median):
  Processed fps (median):
  Latency median / p95 / highest (ms):
  Frames received / skipped / submitted / processed / dropped:
  Dropped (%):
  Face found (% of processed frames):
  Temperature status now / highest:
  Frame-rate limit:
  Battery at start / now:

D-6 SOAK
  min  processed fps  latency p95  temp now/highest  limit  battery  memory TOTAL PSS (kB)
   0
   5
  10
  15
  20
  25
  30
  Crash or "has stopped" message (yes / no):

D-7 STORAGE CHECK, 10 MINUTES
  Result (BUILD SUCCESSFUL / FAILED); tests passed / failed / skipped:

D-8 NETWORK AUDIT  (emulator image and WebView version from About)
  Names in (a) beyond the baseline (each with its explanation):
  Names in (b) beyond the baseline (each: visited site / loaded by a site / WebView or system service, what it does):
  Any name containing "safebrowsing" beyond the baseline (yes / no):
  New connections to the sites after all tabs were closed (yes / no):
  LookPilot UID; bytes in (a) and (b), if recorded:

D-9 TRANSFER CHECK  (Android version; Google Play services version)
  Script result (Backup failed + "no data" message / Done):
  After Done: onboarding shown / settings / bookmarks / calibration restored (each yes / no):
  Transfer to iPhone offered (yes / no); LookPilot listed (yes / no); what the screens said:

D-10 RECENTS SCREENSHOT
  Android 13+: page shown in the recents entry (yes / no); what it showed instead:
  Android 9-12 (if tested): what the entry showed:
  Password keyboard: keys or text shown in the entry (yes / no):

D-11 SCANNER, TALKBACK, LARGE TEXT  (language: English / Greek)
  Scanner findings (screen; control; type; suggestion; fixed or reason):
  TalkBack: controls not reached or not named (screen; control):
  TalkBack workflows completed (onboarding / dwell time / delete-cancel / keyboard / browser):
  Notices read aloud (delete confirmation / rest reminder) (yes / no):
  Largest font: text cut off or overlapped (screen; where):
  Pointer, dwell ring or scanning highlight hard to see (where):

D-12 SWITCH ACCESS AND VOICE ACCESS
  Switch Access, flows completed without touch (F1 to F9, each yes / no + note):
  Non-actionable items highlighted, or items highlighted twice (screen; item):
  Gestures not offered as controls (screen; what):
  Group selection: groups sensible (yes / no + note); steps to reach a keyboard key:
  Eye control on at the same time: double selections (yes / no):
  Voice Access, flows completed (F1 / F2 / F5 / F6) and controls it could not select:
  Voice Access language; Greek labels understood (yes / no / partly):

D-13 PHASE 6 CONTROL METHODS  (step: as written yes / no + note)
  1 Scanning:  1.1:  1.2 bar / Space / Enter:  1.3:  1.4:  1.5:
  2 Head control:  2.1:  2.2 corners reached:  2.3 note:  2.4:  2.5:  2.6 grids / typing note:
  3 Gesture switch:  3.1 each gesture:  3.2 natural blinks counted in 60 s:  3.3:
  4 Quick answers:  4.1 Yes / No / Help by following:  4.2:  4.3:
  5 Rest reminder:
  6 Speech:  6.1 English / Greek:  6.2 airplane mode:  6.3 message:  6.4:  6.5 voice installed meanwhile:  6.6 engine stopped:
  7 Language:
  8 Drift correction:
  9 Storage check result:

D-15 RELEASE BUILD ON A PHONE  (from Google Play / own signed APK; version code)
  1 Without internet: all texts opened (yes / no); developer and contact named (yes / no):
  2 Greek on a phone set to English (yes / no):
  3 D-1:  D-2:  D-5 above
    Calibration: report came (yes / no):  "hardly follows" (yes / no):  distance (cm):  steadiness (cm):
    Buttons selected as meant (of 5):
    Paused with the eyes (yes / no); did not change back by itself (yes / no); resumed with the eyes (yes / no):
    Browser with the eyes: phone's own keyboard appeared (yes / no):  touched field opened LookPilot's keyboard (yes / no):
    Screen stayed on for 2 minutes: following (yes / no), paused (yes / no); went dark with eye control off (yes / no):
  4 D-11 and D-12: see above
  5 Data used in 10 minutes without the browser:
  6 16 KB: PAGE_SIZE printed:  app ran (yes / no / not run):  message or crash:
  7 Update kept settings / bookmarks / calibration (each yes / no):
  8 After removal: starts empty (yes / no):
  9 Flipped over: picture upright (yes / no):  calibration used on its own side only (yes / no / not possible on this phone):

ANYTHING UNEXPECTED
```
