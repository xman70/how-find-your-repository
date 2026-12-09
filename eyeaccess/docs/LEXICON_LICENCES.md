# Lexicon licence review (ADR-016, decision D3)

**Status, 9 December 2026: engineering review done; the word lists below are used for word prediction. A legal confirmation (D3) is still needed before any public release (Phase 8).** This review was written by the developer, not by a lawyer. It records what each licence says, what was checked and how, and how EyeAccess meets each condition.

## 1. What is needed

The keyboard (Phase 4) suggests whole words from the letters typed so far (ARCHITECTURE §10). That needs, for English and for Greek, a list of words with how often each is used. Nothing that the user types is added to a list or kept (ADR-015).

## 2. Sources read

All were read on 9 December 2026.

| Source | Where | What it says about licensing (quoted) |
|---|---|---|
| FrequencyWords README, at commit `525f9b560de45753a5ea01069454e72e9aa541c6` | `https://raw.githubusercontent.com/hermitdave/FrequencyWords/525f9b560de45753a5ea01069454e72e9aa541c6/README.md` | "MIT License for code." and "CC-by-sa-4.0 for content." The 2018 lists were generated from "http://opus.nlpl.eu/OpenSubtitles2018.php". |
| FrequencyWords LICENSE (same commit) | `.../LICENSE` | The MIT licence, "Copyright (c) 2016 Hermit Dave". It covers the code. |
| Greek Hunspell dictionary el_GR 0.9 (14/03/2015), README in LibreOffice's dictionaries | `https://raw.githubusercontent.com/LibreOffice/dictionaries/master/el_GR/README_el_GR.txt` | "Version: MPL 1.1/GPL 2.0/LGPL 2.1", with the usual tri-licence text: "a recipient may use your version of this file under the terms of any one of the MPL, the GPL or the LGPL." |
| English Hunspell dictionaries (SCOWL), README in LibreOffice's dictionaries | `https://raw.githubusercontent.com/LibreOffice/dictionaries/master/en/README_en_US.txt` | "Permission to use, copy, modify, distribute and sell these word lists ... for any purpose is hereby granted without fee, provided that the above copyright notice appears in all copies and that both that copyright notice and this permission notice appear in supporting documentation." Parts come from other sources with their own notices (12Dicts and MWords in the public domain; WordNet under Princeton's licence). |
| wordfreq README and LICENSE | `https://raw.githubusercontent.com/rspeer/wordfreq/master/README.md` | Code under Apache 2.0; data files "may be redistributed under a Creative Commons Attribution-ShareAlike 4.0 license". About OPUS OpenSubtitles 2018: its data "originates from the OpenSubtitles project ... and may be used with attribution to OpenSubtitles." Asked whether its data can be converted to another format such as CSV, the author answers "No." |

**Not read here.** The Creative Commons BY-SA 4.0 legal code (creativecommons.org) and the OPUS OpenSubtitles pages (opus.nlpl.eu) are blocked in this environment, for the session's web tool as well. The BY-SA conditions in §4 therefore follow the published licence as generally known, and the OpenSubtitles condition comes from the wordfreq README (secondary). **Both must be checked against the original texts before release (D3).**

## 3. Findings

| Candidate | Frequencies? | Licence | Decision |
|---|---|---|---|
| **FrequencyWords 2018, `en_50k.txt` and `el_50k.txt`** (OpenSubtitles) | Yes: the 50,000 most frequent words with their counts | Content CC BY-SA 4.0 (README) | **Used**, unmodified, with attribution (§4) |
| Greek Hunspell el_GR | No: a spelling dictionary | MPL 1.1 / GPL 2.0 / LGPL 2.1 | Not used: no frequencies to rank suggestions. A candidate for spell checking later. |
| English Hunspell (SCOWL) | No | Permissive notice, plus public-domain and WordNet parts | Not used: no frequencies |
| wordfreq | Yes | Code Apache 2.0; data CC BY-SA 4.0 with several upstream terms | Not used: the author asks that the data not be converted to other formats, and it mixes sources with different terms |

Subtitles are spoken, everyday language. That suits a communication keyboard, but the lists also hold profanity, names and some tokenisation artefacts (§5).

## 4. How EyeAccess meets the conditions

1. **The lists are shipped unmodified.** The build downloads `en_50k.txt` and `el_50k.txt` from the pinned commit and fails unless their SHA-256 matches (`5351ff40…b458` and `7ec8f6de…978c`), exactly as for the face model (ADR-006). The files are not kept in this repository.
2. **Filtering happens on the device, in memory** (§5). The filtered list is never written to storage or shared. EyeAccess therefore distributes the licensed material unchanged, and the ShareAlike condition, which applies to adapted material that is shared, does not arise from distribution. If a filtered list were ever shipped, it would have to be licensed CC BY-SA 4.0 too.
3. **Attribution.** Next to the files (`assets/lexicon/NOTICE.txt`) and on the About screen, in English and Greek:
   - the creator: Hermit Dave, FrequencyWords, with a link to the repository;
   - the source: OpenSubtitles.org, through OPUS (Lison and Tiedemann, 2016);
   - the licence name and link: CC BY-SA 4.0, `https://creativecommons.org/licenses/by-sa/4.0/`;
   - that the lists are provided as is, without warranty;
   - that EyeAccess filters them on the device before use.
4. **The app's own code licence is unaffected** (ADR-018). The lists are separate files that the app reads at run time. This is the developer's reading and part of what D3 must confirm.
5. **No other restrictions.** Nothing limits what someone may do with the lists extracted from the app.

## 5. On-device filtering

Done by `LexiconFilter` in `:core:engine`, unit-tested (TEST_PLAN §3.4):

- **English:** lower-case letters, with at most one inner apostrophe. Fragments left by the corpus's tokeniser (for example `'t` and `don`, from "don't") are removed, so contractions are not suggested. The single letters other than "a" and "i" are removed, and "i" is shown as "I".
- **Greek:** Greek lower-case letters only, with final sigma (ς) only at the end and no word ending in σ. This removes words that mix in Latin look-alike letters (`vα`, `τo`) and other artefacts.
- **Blocklist:** a short, hand-made list of strong profanity and slurs in both languages (`Blocklist.kt`). These words are never suggested, but anyone can still type them letter by letter.

## 6. Open items

- **D3:** a legal confirmation before public release: that shipping the unmodified lists with this attribution meets CC BY-SA 4.0 and the OpenSubtitles condition, and that the app's licence is unaffected.
- Read the CC BY-SA 4.0 legal code and the OPUS terms in an environment where they are reachable, and record any difference from §4.
- Keyboard suggestions come only from these lists. Nothing typed is learned or stored. A local, opt-in "remember my words" option would need its own review of privacy, not of licences (ARCHITECTURE §10).
