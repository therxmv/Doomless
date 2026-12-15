# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Doomless is an Android 14+ accessibility service that covers Instagram Reels and TikTok videos while you swipe, reads their caption and on-screen text, and keeps likely *Avengers: Doomsday* spoilers blurred and muted. It runs fully offline (no INTERNET permission). Its first name was Antispoiler: the Gradle project folder `antispoiler/` and the log tag still use it. The package and application ID are `com.therxmv.doomless` (changed from `com.therxmv.doomless` after 0.8, so that version can't update in place). The application ID **must not change again**, or updates stop installing over older versions and users lose their settings and Accessibility permission.

## Commands

All Gradle commands run from `antispoiler/` (JDK 17+, Android SDK platform 36):

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug     # unit tests + debug APK
./gradlew :app:testDebugUnitTest --tests 'com.therxmv.doomless.match.TopicMatcherTest'          # one test class
./gradlew :app:testDebugUnitTest --tests 'com.therxmv.doomless.match.TopicMatcherTest.someName' # one test
./gradlew :app:assembleRelease                           # minified release; signed if antispoiler/keystore.properties exists
```

- Always test the **release** APK too, not just debug: R8 has broken ML Kit before (see `android.r8.strictFullModeForKeepRules=false` in `gradle.properties`) and ONNX Runtime needs the keep rule in `proguard-rules.pro`.
- Debug builds include `SelfTestActivity` (scores `assets/smart/selftest.tsv` on the phone and compares to the Mac's scores) and `DustPreviewActivity` (reveal effect without Instagram): `adb shell am start -n com.therxmv.doomless/.SelfTestActivity`. Debug builds also log under the tag `Antispoiler`.
- Never run `am force-stop com.therxmv.doomless` on a real phone: Android turns off the app's Accessibility permission.
- Released APKs are named `Doomless-<version>.apk` at the repo root (git-ignored, published on GitHub Releases). A release bumps `versionCode`/`versionName` in `antispoiler/app/build.gradle.kts` and adds a `CHANGELOG.md` entry.

## Architecture (antispoiler/app/src/main/kotlin/com/therxmv/doomless)

- **`service/ReelsGuardService`** is the core: an `AccessibilityService` limited to Instagram and TikTok by `res/xml/reels_guard.xml`. A 1px overlay with `FLAG_WATCH_OUTSIDE_TOUCH` learns of a finger within ms and starts a polling burst (scroll events arrive too late). Each poll finds pages by **view-ID lookup** (~5 ms; a full tree walk takes up to 0.5 s and must never run mid-swipe), tracks their live bounds and speed, and moves the cover ahead of the incoming video.
- **Threading is deliberate and load-bearing.** All per-video state lives on the `reels-tracker` HandlerThread; windows (the cover) live on the main thread; screenshot+OCR (`VideoTextReader`), the model (`SmartCheck`) and TikTok's slow whole-page read (`pageReader`) each have their own single-thread executor so the cover keeps following the video while they work. Results are posted back to the tracker.
- **`service/ReelsScreen.kt`** holds the per-app knowledge as a sealed `Feed` (Instagram, TikTok): view IDs for pages/captions, screenshot crop, caption cleanup (`tiktokClean`). App updates break these IDs; the service warns the user once Reel-like swipes keep finding no video (`noteReelSwipe`). Adding an app means a new `Feed` plus its package in `reels_guard.xml` and the manifest `<queries>`.
- **`service/ReelState`** is pure logic (unit-tested, no Android calls): the per-video verdict state machine (`PENDING/CLEAR/SPOILER/UNREADABLE/REVEALED`) and per-strictness rules for when to capture the video, when a decision is final, and whether it stays covered. Its timing constants come from measurements in `FINDINGS.md`.
- **`service/Cover` / `Dust`**: the overlay window (live `setBackgroundBlurRadius` blur, or plain black) and the "Show anyway" AGSL dust effect, which needs a still blurred capture because live blur can't have holes.
- **`match/`**: `Topic` (built-in Marvel preset in `Presets` plus user topics) with `obvious` terms (all strictness levels), `broad` terms (Strict and up) and `pairs` (common first names that count only two at a time). `TextNormalizer` handles fancy fonts, Cyrillic, hashtags; `TopicMatcher` also tolerates single-letter OCR mistakes for `Source.VIDEO`. The preset is always taken from code, never from stored settings, so updates improve the word list.
- **`smart/`**: optional MiniLM spoiler classifier via ONNX Runtime. `UnigramTokenizer` is a Kotlin port of the HF tokenizer and must match it exactly (fixture `src/test/resources/tokens.jsonl`). The model is stored uncompressed (`noCompress += "onnx"`) and memory-mapped from the APK. It runs only after the word list lets text through, so it can hide more but never show a video.
- **`ocr/`**: reads Cyrillic text in videos. ML Kit (Latin only) still finds the lines; `Ocr.mayBeCyrillic` picks the ones it probably misread, and `CyrillicReader` cuts them out of the full-resolution capture and reads them again with PaddleOCR's eslav recognizer (ONNX, `assets/ocr`), on the `VideoTextReader` thread. `Ocr` (input packing, CTC decoding, look-alike letters) is pure and unit-tested against Python output (`src/test/resources/ctc.jsonl`). Its result only adds text to the word list, and replaces the misread lines for the Smart check.
- **`settings/SettingsStore`**: one `StateFlow<Settings>` in SharedPreferences (JSON) shared by the Compose UI and the service in the same process. Stores only settings and counters, never captions or video text.

## classifier/

Python 3.12 (torch, transformers, tokenizers, onnxruntime, numpy) pipeline for the Smart check model, run from that folder: `make_data.py` → `extra_data.py` → `train_minilm.py` → `shrink.py` → `check_final.py` → `export_app.py` (copies the model into `app/src/main/assets/smart` and regenerates test fixtures and `selftest.tsv`). `test_fresh.tsv`, `test_written.tsv` and `test_names.tsv` are hand-written held-out sets: never train on them. `test_real.tsv` holds real people's captions and is git-ignored; never commit it. Training texts and tests must contain no real Doomsday spoilers (only invented plots or older films).

## ocr/

`eslav.py` downloads PaddleOCR's `eslav_PP-OCRv5_mobile_rec` at a pinned revision, converts it with paddle2onnx, stops unless the ONNX model gives Paddle's output on rendered Cyrillic lines, and writes the model, its alphabet, the CTC fixture and the debug self-test pictures into the app (Python 3.12: paddlepaddle, paddle2onnx, onnxruntime, huggingface_hub, pillow, numpy, pyyaml). Debug builds include `OcrSelfTestActivity`, which reads those pictures the way the service does (`adb shell am start -n com.therxmv.doomless/.OcrSelfTestActivity`, log tag `OcrSelfTest`). `OcrSelfTestReceiver` runs the same test without a screen, with Instagram or TikTok in front, which is how the service is scheduled: `adb shell am broadcast -n com.therxmv.doomless/.OcrSelfTestReceiver --ei threads 2 --ei rounds 3`. Timings taken in the foreground are about twice as fast as in the service.

## FINDINGS.md

The log of measurements, dead ends and Android/Instagram/TikTok quirks behind most design choices (timings, crop fractions, why things are done in a given order). Read the relevant section before changing timing, capture or lookup logic, and append a dated section with what was measured and what was *not* tested when shipping a change.

## Other folders

- `logo/`: logo build scripts; `build_final.py` generates the launcher icon resources copied into the app. `logo/doomless/GUIDE.md` is the logo guide.
- `docs/`: demo GIFs/videos and screenshots used by the README.
