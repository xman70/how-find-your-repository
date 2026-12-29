# LookPilot: Release guide for the owner

**Status:** written in Phase 8 (23 December 2026) for version `0.8.2-phase8`. **Nothing has been signed with a release key, sent to Google Play or published there.** This guide lists what only you, the app's owner, can do.
**Related:** [Test plan](../TEST_PLAN.md) §10 (the checklist of Gate G8) · [Draft declarations](PLAY_DECLARATIONS.md) · [Store listing](store-listing/README.md) · [Device procedures](DEVICE_TESTS.md) · [Decisions](../DECISIONS.md) ADR-018, ADR-044, ADR-049 and ADR-051

> **Keep your signing key and its passwords to yourself.** Never put them in this repository, in a chat, in an e-mail or in a screenshot. Nobody who helps with the code needs them.
>
> **A closed test is not a release for people with disabilities.** Gates G2 to G6 have not been assessed: no accuracy, typing or browsing result exists with real users. Until they are, LookPilot stays on Google Play's testing tracks only (TP-REL-09).

---

## 1. Order of work

| Step | What | Needed before |
|---|---|---|
| 1 | Make the open decisions (§2) | Steps 3 to 10 |
| 2 | Run the phone checks on the release build (§3). CI offers one that is signed for tests, so this needs only the phone and your GitHub sign-in: no developer account, no key and no computer. **You can do it now, before step 1** | The closed test |
| 3 | Open a developer account (§4) | The first upload |
| 4 | Make your upload key (§5) | The first upload |
| 5 | Put the decisions into the project (§6) | The build you upload |
| 6 | Publish the privacy policy (§7) | The closed test |
| 7 | Build and sign the App Bundle (§8) | The first upload |
| 8 | Create the app and fill in the forms (§9) | The closed test |
| 9 | Internal test (§10) | The closed test |
| 10 | Closed test (§11) | Any later step |

## 2. Decisions to make first

| Decision | What to decide | Notes |
|---|---|---|
| **D2: application ID** | **Decided on 29 December 2026:** `io.github.xman70.browser`. It can still change until the first upload | **It can never be changed or used again.** "Package names for app files are unique and permanent, so name them carefully" (Google Play Console Help, n.d.o). It is fixed by the first upload, even to the internal test. **Every website you visit with the browser can see it**, because Android's browser component sends it with each request (ADR-051). Choose one that says nothing about eyes, disability or health. Use a domain name that you own, written backwards. |
| **D2: name** | The name on Google Play and on the phone | **Chosen on 29 December 2026:** `LookPilot` (before that, the working name was EyeAccess). Before the first upload, check on Google Play and in a trademark register that nobody else uses it. A web search found no app with this exact name; that is not a trademark check. Unlike the ID, the name can be changed later. |
| **D2: licence** | Which licence your own code gets | The repository is public but has no licence for LookPilot. Add a `LICENSE` file in `eyeaccess/`. |
| **D3: word lists** | Confirm that the word lists' licence (CC BY-SA 4.0) suits you | [LEXICON_LICENCES.md](LEXICON_LICENCES.md) |
| **D5: ethics** | Ethics approval and clinical partners | Needed before anyone with a disability takes part in a **study**. See §11 for what a closed test may and may not be. |
| **D7: regulation and law** | Ask an adviser: Is LookPilot a medical device where you want to offer it? Is the privacy policy enough under the law that applies to you, such as the GDPR? | If it is a medical device, stop: the disclaimer in the listing would be wrong, and Google asks for registration data (declarations, §4). |
| **D8: publisher** | The developer name; a contact address; who keeps the signing key; the policy's web address; the testers | The name and address are shown publicly. Consider an address made for this purpose. |

## 3. Checks on phones before the closed test

There is no result from a phone yet. Do these on the **release build**, on at least one phone. How to install it: [DEVICE_TESTS.md](DEVICE_TESTS.md) §3, "The release build".

1. **D-15** in [DEVICE_TESTS.md](DEVICE_TESTS.md): the release build on a phone. It includes the TalkBack, Switch Access and Accessibility Scanner checks (D-11 and D-12) and the 16 KB check.
2. **D-1, D-2 and D-5**: camera permission, camera only while the app is visible, and speed.
3. **D-8 (a)**: 10 minutes of use without the browser; the app must send nothing.

Write down what fails. A failure in D-1, D-2 or D-8 stops the closed test.

## 4. Developer account

1. Create a Google Play developer account and verify your identity, as Play Console asks. There is a registration fee.
2. Turn on 2-Step Verification for that Google account. Whoever controls the account controls the app.
3. **A personal account created after 13 November 2023** must run a closed test "with a minimum of 12 testers who have been opted in continuously for at least 14 days" before the app can go public (n.d.m).
4. Google registers the application ID of each Play app to its developer. Play Console shows the state on the page *Android developer verification* (n.d.n).

## 5. Your upload key

You sign what you upload with your **upload key**. Google keeps a second key, the app signing key, and signs what users install (Play App Signing). If you lose the upload key, Google can replace it. Do these steps in Android Studio on your own computer (Android Developers, 2026au).

**First get the code.** It is on the branch `claude/wonderful-rubin-h1p3bi`. The repository's default branch holds another project and has no `eyeaccess` folder. This command, which needs Git, puts the right branch into a new folder `how-find-your-repository`:

```bash
git clone --branch claude/wonderful-rubin-h1p3bi https://github.com/xman70/how-find-your-repository.git
```

You need Android Studio Rabbit 2 (2026.2.2) or newer; older versions cannot open this project (Android Developers, 2026bf). Then:

1. Open the folder `how-find-your-repository/eyeaccess` in Android Studio. The first time, it downloads what the project needs, which takes a while.
2. Choose *Build* → *Generate Signed Bundle/APK* → *Android App Bundle* → *Next*.
3. Below *Key store path*, choose *Create new*.
4. Save the file, for example `eyeaccess-upload.jks`, **outside the project folder**.
5. Choose a strong password. Use the same one for the key store and the key, as the guide advises.
6. Set *Validity* to at least 25 years. Fill in the certificate fields; anyone who has the app can read them, so use the name you publish under.
7. Choose *OK*, then *Cancel*: the bundle comes later.
8. Keep a copy of the file and the password in two safe places, for example a password manager and an encrypted drive.

## 6. Put your decisions into the project

Whoever helps you with the code can do all of this for you. They need your decisions, the texts of step 5 and nothing else: never the key or a password. To do it yourself, you need Git and Python 3 on your computer.

1. Edit `config/publisher.json`:

   ```json
   {
     "applicationId": "the permanent application ID",
     "developerName": "the developer name shown on Google Play",
     "privacyContact": "an e-mail address or an https address",
     "privacyPolicyAddress": "the https address of the policy page"
   }
   ```

2. Add your `LICENSE` file in `eyeaccess/`.
3. If the name changes, change `app_name` in `app/src/main/res/values/strings.xml` and `values-el/strings.xml`, the listing's `title.txt` files, and the name inside the other texts. This is the part most easily left incomplete, so ask for help with it.
4. Set the version in `app/build.gradle.kts`: `versionName` as you want testers to see it, and a `versionCode` that is higher than in every earlier upload.
5. Update the listing's full description with what the phone checks showed.
6. Make the policy pages and check everything:

   ```bash
   python3 -I scripts/privacy_policy.py
   ```

   ```bash
   python3 -I scripts/release_readiness.py --strict
   ```

   The second command must end without an error.
7. Push the change and wait until every required CI job has passed. CI then tests exactly the build that you will sign, under its new ID.

## 7. Publish the privacy policy

1. Upload `docs/privacy-policy/en.html` and `el.html` to a website that you control, in the same folder.
2. Google requires a public address with a valid certificate, without a sign-in or limits by country, and "a standard, non-editable webpage (not a PDF or downloadable file)" (n.d.s).
3. Open the address in a private browser window. The red "Draft" box must be gone, and your name and contact must be there.
4. Whenever the app's policy text changes, upload the pages again.

## 8. Build and sign

In Android Studio: *Build* → *Generate Signed Bundle/APK* → *Android App Bundle* → module `app` → your key → *release* → *Create*.

Or with commands, from the folder `eyeaccess`. `jarsigner` asks for the password itself, so it does not appear in the command:

```bash
./gradlew :app:bundleRelease
```

```bash
jarsigner -keystore /path/to/eyeaccess-upload.jks app/build/outputs/bundle/release/app-release.aab YOUR_KEY_ALIAS
```

Then check that the bundle is signed:

```bash
jarsigner -verify app/build/outputs/bundle/release/app-release.aab
```

## 9. Create the app in Play Console

1. **Create app:** the name, the package name (your application ID), the default language, *App*, free or paid, a contact e-mail address; accept the declarations and the Play App Signing terms (n.d.o).
2. **Store listing** (*Grow users* → *Store presence* → *Store listings*): copy the texts from `docs/store-listing/en-GB` and `el-GR`, and upload the icon, the feature graphic and the phone screenshots with their descriptions (`screenshots/alt-text.json`). The four screenshots in each language come from an emulator. **If you replace them with your own, take them from the release build, without your face in them.**
3. **Store settings:** the category *Communications* and the tag *Motor assistance* are suggested (declarations, §6).
4. **App content** (*Monitor and improve* → *Policy and programs* → *App content*): answer every form with [PLAY_DECLARATIONS.md](PLAY_DECLARATIONS.md) beside you.
5. **Leave *Automatic protection* off.** It "can add a Google Play installer check to your app's code" (n.d.ab), and CI has tested the app without it.

## 10. Internal test

1. *Test and release* → *Testing* → *Internal testing* → *Create new release*. Upload the signed bundle.
2. Leave the app signing key to Google unless you have a reason not to.
3. *Testers* tab: create an e-mail list with yourself and people who help you, up to 100. Give a feedback address.
4. Install the app from the link that Play Console shows. This is the first time the app comes from Google Play itself. Repeat D-15 on it.
5. Read the **pre-launch report** (n.d.v). Google runs the app on its own devices after each upload and reports crashes, speed and accessibility findings. Record it in TEST_PLAN §10, TP-REL-01.

## 11. Closed test

**What it may be.** A closed test looks for faults: does the app start, does it crash, are texts clear? Anyone who tests should be an adult who can stop at any time and can also use the phone by touch or has someone beside them.

**What it may not be.** Do not collect measurements about people, and do not invite people *because of* their disability to try whether eye control works for them. That is a study; it needs the protocol in [STUDY_PROTOCOL.md](STUDY_PROTOCOL.md) and ethics approval (decision D5).

1. Go through the checklist in TEST_PLAN §10. Every item must be met, or you must accept the exception in writing. Then sign Gate G8 yourself.
2. *Test and release* → *Testing* → *Closed testing* → *Manage track*. Choose the countries where your testers live.
3. *Testers* tab: add an e-mail list or a Google Group. Give a feedback address: "Testers cannot leave public reviews on Google Play for test versions" (n.d.t).
4. *Create new release*, choose the bundle *from library*, and paste the release notes between the language tags that Play Console shows.
5. Review and roll out. Google reviews the app first. For some developer accounts this takes "up to seven days or longer in exceptional cases" (n.d.ad).
6. Send testers the link and the invitation (§12).
7. If the 14-day rule applies to you, ask for more than 12 testers, because each must stay opted in for 14 days in a row.
8. Someone who joined the internal test must leave it first: "the user must first opt out of the internal test and then opt in to the open or closed test" (n.d.t).
9. During the test, look at *Android vitals*, the crash list and the feedback. If a tester sends private text or pictures, delete them.
10. **Stop the test** (*Pause track*) if a tester reports harm, if the camera runs while the app is not on screen, or if anything private appears where it should not.

After the test, the next step is not a public release. It is the pilots (decision D4) and the study (Gate G6).

## 12. Invitation for testers

Send this text with the link, after replacing the words in square brackets.

**English**

> You are invited to test LookPilot, an experimental Android app: a web browser and a keyboard that can be controlled with the eyes, the head, scanning or touch.
>
> Please know before you start:
> - It is a test version. Eye control may not work well, or not at all, on your phone.
> - It is not for emergencies and must not be your only way to communicate. Keep your usual phone functions at hand.
> - It is not a medical device.
> - It uses the front camera to find your face and eyes. Your phone works on each picture for a moment and then discards it. Pictures are never saved or sent.
> - Stop whenever you want, and rest your eyes often.
>
> How to join: open [link], choose to become a tester, and install the app from Google Play. Please stay in the test for at least 14 days.
>
> Tell us what did not work at [feedback address]: your phone's model, what you did and what happened. Please do not send pictures of your face, text you typed or addresses of pages you visited.
>
> To leave: open the same link and choose to leave the test, then remove the app. That deletes everything it stored. Privacy policy: [address]

**Ελληνικά**

> Σας προσκαλούμε να δοκιμάσετε το LookPilot, μια πειραματική εφαρμογή Android: έναν περιηγητή ιστού και ένα πληκτρολόγιο με χειρισμό με τα μάτια, το κεφάλι, σάρωση ή αφή.
>
> Πριν ξεκινήσετε, να γνωρίζετε ότι:
> - Είναι δοκιμαστική έκδοση. Ο έλεγχος με τα μάτια μπορεί να μη λειτουργεί καλά ή και καθόλου στο τηλέφωνό σας.
> - Δεν είναι για έκτακτες ανάγκες και δεν πρέπει να είναι ο μοναδικός τρόπος επικοινωνίας σας. Να έχετε διαθέσιμες τις συνηθισμένες λειτουργίες του τηλεφώνου σας.
> - Δεν είναι ιατρική συσκευή.
> - Χρησιμοποιεί την μπροστινή κάμερα για να βρίσκει το πρόσωπο και τα μάτια σας. Το τηλέφωνό σας επεξεργάζεται κάθε εικόνα για μια στιγμή και μετά την απορρίπτει. Οι εικόνες ποτέ δεν αποθηκεύονται ούτε αποστέλλονται.
> - Σταματήστε όποτε θέλετε και ξεκουράζετε συχνά τα μάτια σας.
>
> Για να συμμετάσχετε: ανοίξτε τον σύνδεσμο [σύνδεσμος], επιλέξτε να γίνετε δοκιμαστής και εγκαταστήστε την εφαρμογή από το Google Play. Παρακαλούμε μείνετε στη δοκιμή για τουλάχιστον 14 ημέρες.
>
> Πείτε μας τι δεν λειτούργησε, στη διεύθυνση [διεύθυνση για σχόλια]: το μοντέλο του τηλεφώνου σας, τι κάνατε και τι συνέβη. Μη στέλνετε εικόνες του προσώπου σας, κείμενα που γράψατε ή διευθύνσεις σελίδων που επισκεφθήκατε.
>
> Για να αποχωρήσετε: ανοίξτε τον ίδιο σύνδεσμο και επιλέξτε να φύγετε από τη δοκιμή, και μετά καταργήστε την εφαρμογή. Έτσι διαγράφονται όλα όσα αποθήκευσε. Πολιτική απορρήτου: [διεύθυνση]

## 13. Sources

Google Play Console Help (n.d.m, n.d.n, n.d.o, n.d.p, n.d.s, n.d.t, n.d.v, n.d.ab, n.d.ad) and Android Developers (2026au, 2026bf): full references in the [feasibility report](FEASIBILITY_REPORT.md), read on 23 and 24 December 2026. The names of menus are Google's on that day and may change.
