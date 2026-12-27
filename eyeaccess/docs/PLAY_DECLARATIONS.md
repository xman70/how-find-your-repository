# EyeAccess: Draft answers for Google Play's declarations

**Status:** written in Phase 8 (23 December 2026) for the release build of version `0.8.2-phase8`. **Nothing has been submitted.** Only the app's owner can submit these answers, and is responsible for them.
**Related:** [Release guide](RELEASE_GUIDE.md) · [Privacy policy, English](privacy-policy/en.html) and [Greek](privacy-policy/el.html) · [Store listing](store-listing/README.md) · [Architecture](../ARCHITECTURE.md) §13 · [Decisions](../DECISIONS.md) ADR-044 and ADR-051 · [Test plan](../TEST_PLAN.md) §10

> The questions come from Google's help pages, read on 23 December 2026. The forms in Play Console may ask them in other words or ask more. If a question does not fit an answer here, do not guess: check the page, or ask.
>
> **Answer again whenever the app changes how it handles data.** The privacy policy, this file and the code must keep saying the same.

---

## 1. Summary

| Declaration | Draft answer | Whose decision |
|---|---|---|
| Privacy policy | The web address of the policy (§2) | Owner (D8): where it is hosted |
| Ads | No ads | None left |
| Sign-in details | No sign-in; all of the app can be used without special access (§7) | None left |
| Target audience | **18 and over** is recommended for the closed test (§6) | Owner |
| Content rating | Answer the questionnaire as in §6 | Owner answers it |
| Data safety | **No data collected, no data shared** (§3) | Owner confirms (§3.3) |
| Health apps | **Physical Therapy and Rehabilitation**; not "Medical Device Apps" (§4) | Owner, after the advice of D7 |
| Permissions declaration | Not needed: no permission of that kind (§5) | None left |
| Advertising ID | Not used (§5) | None left |
| Account deletion | The app has no accounts (§3.4) | None left |
| News, government and financial features | None (§5) | None left |

## 2. Privacy policy

Google Play asks for the policy in Play Console **and** inside the app, "even if your app doesn't access personal or sensitive user data" (Google Play Console Help, n.d.s).

- **In the app:** *Home* → *Privacy policy*, and *Settings* → *Privacy policy*. It needs no internet connection.
- **On the web:** `docs/privacy-policy/en.html` and `el.html`, made from the app's own texts by `scripts/privacy_policy.py`. CI fails when they differ from the app.
- **Still missing:** the developer's name, a contact address for privacy questions and the web address (decision D8). Until they are in `config/publisher.json`, the app says that it is an unpublished test version and the pages say "Draft, not published".

The policy covers every point that the User Data policy lists (n.d.e): the developer and a contact, the data the app accesses, uses and shares and with whom, secure handling, retention and deletion, and the title "Privacy policy".

## 3. Data safety form

### 3.1 The answer

**No.** The form asks first "whether your app collects or shares any of the required user data types" (Google Play Console Help, n.d.b).

Google's definitions decide this (n.d.b):

- "Collect" means "transmitting data from your app off a user's device".
- Data "only processed locally on the user's device and not sent off device does not need to be disclosed".
- "You do not need to declare data collection from a webview in which users are navigating the open web." The same page says this about sharing.
- Sharing on the device with another app counts, unless it is a transfer "based on a specific user-initiated action, where the user reasonably expects the data to be shared".

### 3.2 Each kind of data

| Data | What happens to it | Why it need not be declared | Evidence |
|---|---|---|---|
| Camera pictures, face landmarks, gaze, head position and, for the gesture switch, facial movements | Used in memory on the phone, never saved, never sent | Processed only on the device | Source audit (TP-PRIV-05), storage check (TP-PRIV-03), the release build's camera session with a packet count (TP-PRIV-04), the native-library audit (TP-PRIV-02) |
| Calibration (numbers only: how eye positions become screen positions, how wide the eyes are usually open, the accuracy results with the estimated distance), settings (with head control's centre) and bookmarks | In the app's private storage; left out of backups | Processed only on the device | `core/data`, `data_extraction_rules.xml`, TP-PRIV-07 |
| Typed text | In memory; goes only to the field it was typed for. In the browser that field is part of a web page, and the tab keeps what was entered there in memory, for Back and Forward, until it closes (ADR-051). A touch on a field of a web page opens the gaze keyboard for it; the phone's own keyboard, which is another app, stays closed in EyeAccess (ADR-054) | On the device, or typed into a web page the user opened | TP-PRIV-06; `ActionScripts.insertText` |
| Addresses of visited pages, cookies and site data | Android System WebView loads the pages the user opens. EyeAccess saves no list of visited pages (each tab remembers its pages in memory until it closes) and sends none anywhere | Open-web WebView | TP-SEC-01 to -09, TP-PRIV-08; no history in `:feature:browser` |
| Web addresses checked by Google Safe Browsing | Only when the user turns it on in Settings; Android System WebView then checks the sites with Google | Off by default, and part of the open-web WebView (see §3.3) | `WebViewFactory`, ADR-032 |
| Text spoken aloud | Goes to the phone's speech engine, another app, when the user selects *Speak* or chooses a quick answer | A user-initiated transfer; speech is off by default | ADR-041; only voices that report working offline are used |
| Crash logs and diagnostics | EyeAccess has no crash or analytics library and sends none | Not sent by the app | Dependency audit (TP-PRIV-02) |
| Usage figures of the MediaPipe library | MediaPipe normally sends "metrics about the performance and utilization of the APIs" to Google. EyeAccess leaves out the part that does | Not sent | ADR-020; `FaceModelTest`; the native-library audit; the packet count |
| Usage figures of Android System WebView | Switched off for EyeAccess with `MetricsOptOut` | Not sent | Manifest audit (TP-PRIV-01) |

### 3.3 Two points to confirm yourself

1. **Safe Browsing.** Google's page does not name it. The answer "No" rests on the sentence about web views "in which users are navigating the open web". The privacy policy tells users about it either way.
2. **Reports that Google itself collects.** Google shows developers crash reports and vitals from users "who have opted in to automatically share usage and diagnostics data" with Google (n.d.w). EyeAccess does not send them, and the Data safety page does not say how to treat them. The privacy policy mentions them.

If you or an adviser decide that either must be declared, declare it: a longer answer is allowed, a wrong one is not.

### 3.4 Follow-up questions

- **Encryption in transit:** asked only when data is collected. For information: the browser opens only HTTPS pages and refuses invalid certificates (TP-SEC-01, -02).
- **Account creation and deletion:** EyeAccess has no accounts. Users can delete everything the app stored with *Settings* → *Delete all data*, or by removing the app.
- **Independent security review:** none has been done. Do not claim one.

## 4. Health apps declaration

Every app must complete this form, "including apps on closed testing" (n.d.j).

**Recommended answer: select "Physical Therapy and Rehabilitation" and nothing else.** Google's description of that feature "Includes tools for those with disabilities to improve accessibility and mobility", which is what EyeAccess is meant to be. The answer "My app doesn't provide any health features" would be hard to defend next to that sentence.

**Do not select "Medical Device Apps"** unless your adviser concludes that EyeAccess is regulated as a medical device (decision D7). In the European Union that is a legal question under Regulation (EU) 2017/745. If the answer is yes, stop: the form then asks for a manufacturer, a registration number and more, and the disclaimer below would be wrong.

What this choice requires (n.d.i, n.d.k), and where it is met:

| Requirement | Where |
|---|---|
| A clear disclaimer in the app description: "not a medical device and does not diagnose, treat, cure, or prevent any medical condition" | Full description, both languages; CI checks the sentence |
| Remind users to consult a healthcare professional | Full description; the welcome screen and *About* in the app |
| State device compatibility when the app uses the camera | Full description, *What you need*. **Update it after the device checks** |
| Prominently disclose the use of the camera and get consent | *Camera setup* explains it before Android asks for the permission; the camera stays off until then |
| A privacy policy in Play Console and in the app | §2 |
| No permission that the main function does not need | Manifest audit: only the camera and the internet |

## 5. Short answers

- **Ads:** No. There is no advertising library (TP-PRIV-02) and no advertising in the app.
- **Advertising ID:** not used. The permission `com.google.android.gms.permission.AD_ID` is not in the manifest; the audit would fail on it (TP-PRIV-01).
- **Permissions declaration form:** it is for "high-risk or sensitive permissions (for example, SMS or Call Log)" (n.d.g). The release build requests only `CAMERA` and `INTERNET`, plus one that Android's own library defines inside the app. It has no accessibility service, no keyboard service and no foreground service: both system-wide experiments of Phase 7 stay out of it (Gate G7), which the manifest audit checks.
- **News app, government app, financial features:** none. I could not open Google's help pages about the last two on 23 December 2026; if Play Console asks, the app has no such feature.

## 6. Audience, rating, category

- **Target audience: "18 and over" is recommended for the closed test.** The app was not designed for children, its study protocols are for adults, and an age group that includes children brings in the Families policy (n.d.y). The browser can open any website. A person under 18 who needs eye control may benefit later; that needs its own review.
- **Content rating questionnaire (n.d.z).** The app itself has no violence, sexual content, gambling, purchases, chat or shared location. It **is a web browser**, so say that it gives access to the open web wherever the questionnaire asks about it. The rating comes from the answers, not from this file.
- **App or game:** app. **Free or paid:** the owner decides; the drafts assume a free app.
- **Category (n.d.aa):** Google lists "browsers" as an example of **Communications** and "keyboard" of **Productivity**. Communications fits best. **Not Medical**, which Google describes as "Drug and clinical references, calculators, handbooks for healthcare providers, medical journals and news".
- **Tag:** "Motor assistance", one of Google's accessibility tags.

## 7. Instructions for Google's reviewers

*Sign-in details*: choose that all functionality is available without special access. If there is a field for other instructions, use this text:

> EyeAccess needs no account or sign-in. Every screen works by touch.
>
> 1. Open the app and tap Continue.
> 2. Web browser: tap "Web browser (experimental)", tap "Type an address" at the bottom and type one with the on-screen keyboard, for example www.gov.uk. Tap "Links" to choose one of the page's links from a list.
> 3. Keyboard: tap "Try the keyboard".
> 4. Eye control needs a front camera and a face in view: tap "Camera setup", read why the camera is used, allow it, then tap "Calibrate eye control" and follow the points. It cannot work on a device without a face in front of the camera.
> 5. Scanning also uses the camera, so finish step 4 first. Then open Settings, Control methods, and choose Scanning. Select with Space or Enter on a keyboard, or by tapping the Select bar.
>
> The app controls only its own screens. It has no accessibility service and cannot act in other apps.

## 8. Sources

Google Play Console Help (n.d.b, n.d.e, n.d.g, n.d.i, n.d.j, n.d.k, n.d.s, n.d.w, n.d.y, n.d.z, n.d.aa): full references in the [feasibility report](FEASIBILITY_REPORT.md), all read on 23 December 2026.
