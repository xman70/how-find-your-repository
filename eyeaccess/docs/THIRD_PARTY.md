# EyeAccess: Third-party software, models and data

**Status:** written in Phase 8 (23 December 2026) for the release build of version `0.8.0-phase8`. This is an engineer's review, **not legal advice**. A lawyer should confirm it before a public release (decisions D2, D3 and D7).
**Related:** [Decisions](../DECISIONS.md) ADR-020 and ADR-050 · [Word-list licences](LEXICON_LICENCES.md) · [Test plan](../TEST_PLAN.md) TP-REL-04 · [Architecture](../ARCHITECTURE.md) §17

---

## 1. Where users find the notices

*About* → *Licences and notices*. The screen works without the internet and shows, for every part that others made: its name, copyright, licence, the full licence text and any notice that came with it.

Everything comes from one register, `app/src/main/assets/notices/notices.json`. CI compares it with the built App Bundle (`scripts/third_party_notices.py`, TP-REL-04). The build fails when a library has no entry, declares another licence than the register gives, or carries a notice that the app does not show.

## 2. What the release build contains

149 library modules in 16 components, plus the face models and the word lists. No component is under a copyleft licence as a whole.

| Component | Licence |
|---|---|
| AndroidX with Jetpack Compose; Kotlin; Guava; Flogger; Dagger; AutoValue, Error Prone, JSpecify and JSR 305 annotations; Jakarta and `javax` Dependency Injection; Okio | Apache 2.0 |
| CameraX | Apache 2.0; it contains code of libyuv under BSD 3-Clause |
| MediaPipe Tasks 1.3.0 | Apache 2.0; its notice lists 287 further entries (§4) |
| Protocol Buffers (lite) | BSD 3-Clause |
| Checker Framework annotations | MIT (one module offers GPL 2 with the Classpath exception *or* MIT; EyeAccess uses it under MIT) |
| Face models: BlazeFace short range, Face Mesh V2, Blendshape V2 | Apache 2.0, with terms of use in the model cards (§3) |
| Word lists: FrequencyWords 2018, English and Greek | CC BY-SA 4.0 ([review](LEXICON_LICENCES.md)) |

EyeAccess's own code has **no licence yet** (decision D2). Until the owner chooses one, others may read the public repository but have no general permission to use the code.

## 3. The model cards' terms

The three model cards say that the models are published under the Apache License 2.0, and describe what they are for (Kartynnik and Ablavatski, 2021; Grishchenko *et al.*, 2022; Yan and Grishchenko, 2022).

| Model card | What it says | What EyeAccess does |
|---|---|---|
| Face Mesh V2; Blendshape V2 | "This model is not intended for human life-critical decisions." | The welcome screen, *About* and the store listing say that EyeAccess is not for emergencies and must not be anyone's only way to communicate |
| BlazeFace short range | "The model is not intended for human life-critical decisions. The primary intended application is entertainment and assistive technologies." | EyeAccess is an assistive use |
| BlazeFace short range | "Any form of surveillance or identity recognition is explicitly out of scope and not enabled by this technology" | EyeAccess identifies nobody and stores no face data (TP-PRIV-03, TP-PRIV-05) |
| Face Mesh V2 | "Predicted face landmarks do not provide facial recognition or identification and do not store any unique face representation." | As above |

The *Licences and notices* screen repeats these terms in English and Greek. The cards also describe the conditions in which the models work; the feasibility report covers those (§2.4 there).

## 4. MediaPipe

**The change.** EyeAccess changes one MediaPipe class while the app is built: `TasksStatsLoggerFactory.create` returns MediaPipe's own logger that does nothing (ADR-020). The Apache License asks that changed files say so (section 4 (b)); *About* and *Licences and notices* do.

**The notice.** MediaPipe's archives carry a `NOTICE` file of 3.2 MB with 287 entries. The Apache License asks that it be passed on (section 4 (d)), so the app shows it whole, page by page.

**The usage figures.** The notice begins with a privacy text of 5 June 2026: "MediaPipe Tasks APIs send metrics about the performance and utilization of the APIs in your app to Google", and "You are responsible for obtaining informed consent from your app users about Google's processing of MediaPipe metrics data as required by applicable law." EyeAccess asks for no such consent because it sends no such data. Four checks support this:

| Check | What it shows |
|---|---|
| `FaceModelTest` | The logger that does nothing is in use, and Google's transport classes are absent |
| Dependency audit (TP-PRIV-02) | The transport libraries are not in the build |
| Native-library audit (TP-PRIV-02) | No native library in the release bundle imports a function that opens a connection, sends, receives or looks up a host name |
| Packet count of the release build (TP-PRIV-04) | What the app sends while the camera path runs (TEST_PLAN §3.8) |

**The native library has a usage logger of its own**, with the address `https://play.googleapis.com/log`. As far as MediaPipe's source shows, EyeAccess never starts it (ADR-020). `config/native-audit.json` names this finding and every other address-like text in the native libraries, each with its reason; a new one fails the audit.

**Entries with other terms.** I searched the notice for copyleft licences. Three entries need a lawyer's look:

| Entry | What the notice says | Reading |
|---|---|---|
| Eigen 3 (3.3.90) | "Eigen is primarily MPL2 licensed"; the source "is available at https://eigen.googlesource.com/mirror/" | MPL 2.0 covers Eigen's own files, not the app. It asks that users can find the source of those files; the notice, shown in the app, gives the address. EyeAccess does not change them |
| googleurl | One file, `url_parse.cc`, under MPL 1.1, or GPL 2 or LGPL 2.1 "or later" by choice; the source address is given | The same reasoning, choosing the MPL |
| J2ObjC (twice) | Apache 2.0, followed by the licences of code it includes: among them GPL 2 with the Classpath exception and the Apple Public Source License 2.0 | J2ObjC "translates Java source code to Objective-C for the iOS (iPhone/iPad) platform" (its README), so it should not be part of an Android library. That is a conclusion from its purpose; I have not proved it from the binary |

The notice covers what Google lists for MediaPipe Tasks. **Which entries are really compiled into the Android library cannot be seen from outside.** Showing the whole notice covers them all; it does not answer every question about them.

Three more points from the notice: curl's and OpenCV's texts contain an older clause on "advertising materials", so do not name those projects in advertising; several entries ask that their authors' names not be used for promotion; and Unicode's data files have their own terms, which the notice includes.

## 5. When a library or model is upgraded

1. CI's *Dependency facts* job prints the new versions' licences, notices and manifests.
2. `scripts/third_party_notices.py` fails until the register matches. Read what changed before you change the register.
3. For MediaPipe, also read the beginning of its new `NOTICE`, and check ADR-020's review triggers.
4. Search the new notice for new copyleft terms, and update §4.

## 6. Sources

- MediaPipe Tasks 1.3.0, `META-INF/NOTICE` in the published archives `tasks-core` and `tasks-vision` (identical; SHA-256 `4f87eef684496974b38c26e43d272fc1b019d55e91587133796b2422fcdb2900`).
- Kartynnik and Ablavatski (2021), Grishchenko *et al.* (2022), Yan and Grishchenko (2022): full references in the [feasibility report](FEASIBILITY_REPORT.md).
- J2ObjC, *README* (n.d.). Available at: https://raw.githubusercontent.com/google/j2objc/master/README.md (Accessed: 23 December 2026).
- The licence texts in `app/src/main/assets/notices/`, each compared with its project's own copy, except libyuv's: its own site was not reachable, so its text comes from two mirrors that are identical (ADR-050).
