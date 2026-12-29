# Store listing (draft)

The texts and pictures for the Google Play listing, in English (`en-GB`) and Greek (`el-GR`). **Nothing here has been published.** [../RELEASE_GUIDE.md](../RELEASE_GUIDE.md) says where each file goes in Play Console.

| File | Use | Google Play's limit |
|---|---|---|
| `title.txt` | App name (decision D2: `LookPilot`; the words after the colon say what it is) | 30 characters |
| `short-description.txt` | Short description | 80 characters |
| `full-description.txt` | Full description | 4,000 characters |
| `release-notes.txt` | "What's new" of the first closed test | 500 characters |
| `graphics/icon.png` | Store icon | 512 × 512, 32-bit PNG, at most 1,024 KB |
| `graphics/feature-graphic.png` | Feature graphic | 1024 × 500, no transparency |
| `<language>/screenshots/` | Phone screenshots, with `alt-text.json` | 2 to 8 pictures; description up to 140 characters |

- `python3 -I scripts/release_readiness.py` checks the limits, the sentences that must be there and words of medical or unproven claims. CI runs it on every push. It cannot judge the legal side of a text (decision D7).
- `node scripts/store_graphics.js` draws the two graphics from the app's own icon.
- **The screenshots, four in each language,** come from the release build on CI's Android 16 emulator, a small phone of 1080 × 1920 pixels. Google Play asks for at least two. Better are your own from the phone checks (D-15), because they show the app as it looks on a phone. Do not use a picture that shows a person in the camera view: on the emulators that is a test portrait, on your phone it is you or someone who has not agreed. If you replace a picture, change its description in `alt-text.json` too.
- **Update the full description after the device checks.** It says today that the app has been tested on Android emulators only and that no phone model is known to work well. Google's health-app policy asks an app that uses the camera to state "device compatibility information in the app description".

Limits: Google (n.d.o to n.d.s) in the [feasibility report's references](../FEASIBILITY_REPORT.md).
