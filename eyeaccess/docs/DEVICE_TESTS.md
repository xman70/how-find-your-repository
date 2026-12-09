# EyeAccess: Device test procedures

**Status:** Phase 2 procedures, written on 9 December 2026. **None has been run yet**, so no device results exist.
**Related:** [Test plan](../TEST_PLAN.md) §3.2 and §4.3 · [Project plan](../PROJECT_PLAN.md) Gate G2 · [Architecture](../ARCHITECTURE.md) §3.4 and §18

> These procedures are for the development team's own checks of the camera pipeline on real devices. They are not a study with participants. EyeAccess has **not** been tested with people with disabilities and must not be described as ready for them.

---

## 1. What you need

- **Devices.** Android 9 (API 28) or later, with a front camera. Gate G2 asks for three devices from the matrix in TEST_PLAN §9: a low-end device, a mid-range **reference device** and a flagship. The G2 thresholds apply to the reference device; the others are recorded.
- **A stand or mount** that holds the device upright with the front camera at about eye level, and a tape measure.
- **For D-6 (memory readings) and D-7 only:** a computer with the Android platform tools (`adb`) and USB debugging turned on in the device's developer options.
- **The debug build**, version `0.3.0-phase3` or later, from a CI run that passed (§2).

## 2. Privacy rules for testers

- EyeAccess saves no pictures. **Do not take screenshots or screen recordings of the Camera setup screen**: they would capture the camera picture. Copy the numbers by hand into the template (§6).
- Record numbers and short notes only. Use a tester code, not a name.
- Run the procedures on yourself, or on a colleague who has agreed to take part.

## 3. Installing the build

**From a CI run.** Open the workflow run for the commit you are testing, download the `eyeaccess-build-reports` artifact and unzip it. The app is `eyeaccess/app/build/outputs/apk/debug/app-debug.apk`. Install it with:

```bash
adb install -r app-debug.apk
```

Or copy the file to the device and open it there; Android asks you to allow installs from that source.

**Or build it yourself** (JDK 17 and the Android SDK; the build downloads the face model and checks its SHA-256):

```bash
cd eyeaccess
```

```bash
./gradlew :app:installDebug
```

The application ID is `com.example.eyeaccess`, a placeholder until the release name is chosen (Phase 8). Open EyeAccess, finish onboarding and choose **Camera setup** on the home screen.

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

Start from a fresh installation: uninstall EyeAccess and install it again.

| Step | Do this | Expected |
|---|---|---|
| 1 | Home, then **Camera setup** | "EyeAccess needs the camera", an **Allow camera access** button and a "For helpers" card. The camera is off: on Android 12 and later, no camera indicator appears in the status bar. |
| 2 | **Allow camera access**; in Android's window choose **Don't allow** | "Camera access was not allowed", with **Ask again** |
| 3 | **Ask again**; choose **Don't allow** again | On Android 11 and later, Android stops showing its window after a second refusal. "Camera access is still off", with **Open app settings** and **Ask again** |
| 4 | **Ask again** | Usually no window appears, because Android remembers the refusal. The screen stays as in step 3. |
| 5 | **Open app settings**, then Permissions, Camera, **Allow only while using the app**; return to EyeAccess | The picture appears. The status changes from "Starting the camera and the face model…" to "Face found" or "Face not found". |
| 6 | While the camera runs, open Android Settings, then Apps, EyeAccess, Permissions, Camera, **Don't allow**; return to EyeAccess | Android normally ends an app's process when one of its permissions is revoked. No crash message. Camera setup asks for the camera again. |
| 7 | Allow the camera again. On Android 12 or later, turn off **Camera access** in Quick Settings while Camera setup is open | The picture goes blank. The advice says "It is too dark" and adds "If the picture stays black, check that camera access is on in Quick Settings". Android may also show its own window offering to unblock the camera. When camera access is back on, the picture returns. |
| 8 | Start another app that uses the camera, such as a video call, then open Camera setup (or use split screen) | Either EyeAccess gets the camera, or it shows "The camera is in use". When the other app releases the camera, EyeAccess should start again without help. Record which happened. |

**Pass:** each step as expected, and no crash in any step.

### D-2 Camera only while the screen is visible (TP-INST-05, manual)

Android 12 and later shows an indicator in the status bar while any app uses the camera.

1. Open Camera setup. The camera indicator appears.
2. Press Home. The indicator disappears shortly afterwards.
3. Return to EyeAccess. The camera starts again.
4. Go back to the EyeAccess home screen. The indicator disappears.
5. Optional: Android Settings, then Security and privacy (or Privacy), **Privacy dashboard**, Camera. EyeAccess's camera use should match the times Camera setup was open.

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
3. Turn on **Tester measurements**. Note the processor. If the panel says the GPU failed, copy the reason.
4. Press **Reset measurements**. Look at the screen normally for **5 minutes**: read the text, blink as usual, keep your head roughly still. "Measuring for" shows the time.
5. At 5:00, copy every value in the panel into the template (the GPU column).
6. Press **Use the CPU**. When a face is found again, press **Reset measurements**, measure for 5 minutes and copy the values (the CPU column).
7. Press **Use the GPU** to return to the default.

**What latency means here:** the time from the app receiving a camera frame to the face result being ready. It does not include the camera's own delay or the display (TP-PERF-02).

**Pass (Gate G2, reference device, default processor):** processed frames per second, median **≥ 20**; latency median **≤ 70 ms** and 95th percentile **≤ 120 ms**; face found in **≥ 95 %** of processed frames. For TP-PERF-05, the faster processor that ran without errors should be the default; today the default is the GPU.

### D-6 30-minute soak (TP-PERF-03)

1. Charge to at least 80 % and unplug. Fixed brightness. Note the room temperature.
2. Memory readings need `adb`. A USB cable charges the device, which spoils the battery figure. Either use wireless debugging (Android 11 and later) or accept that the battery drop of that run is not meaningful. Without a computer, skip the memory column.
3. Open Camera setup, turn on **Tester measurements**, press **Reset measurements** and start a timer.
4. Stay in front of the device for **30 minutes**. Short absences are fine (the status shows "Face not found"), but do not leave the screen.
5. At 0, 5, 10, 15, 20, 25 and 30 minutes, record: processed frames per second, latency 95th percentile, the temperature status (now and highest), the frame-rate limit and the battery level. With `adb`, also record memory: run

   ```bash
   adb shell dumpsys meminfo com.example.eyeaccess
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

Sit in front of the device while it runs (about 11 minutes). The test deletes EyeAccess's settings before it starts. Gradle installs the app and its tests for the run.

**Pass:** `BUILD SUCCESSFUL`, with no failed test. The first test (`step1…`) is skipped when the camera permission was already granted at installation; that is expected.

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

D-5 BENCHMARK                      GPU          CPU
  Processor shown:
  GPU failure reason, if any:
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

ANYTHING UNEXPECTED
```
