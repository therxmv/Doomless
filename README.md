<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="logo/doomless/svg/horizontal-on-dark.svg">
    <img src="logo/doomless/svg/horizontal-color.svg" alt="Doomless" width="340">
  </picture>
</p>

<p align="center">
  Hides <b>Avengers: Doomsday</b> spoilers in Instagram Reels and TikTok before you see them.<br>
  Android 14+ · works offline · English and Cyrillic
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download</b></a> ·
  <a href="INSTALL.md">Install guide</a> ·
  <a href="INSTALL.md#українською">Українською</a>
</p>

<p align="center">
  <img src="docs/demo.gif" alt="Instagram: an ordinary Reel plays, a Doomsday Reel is blurred and then revealed with Show anyway, and the next ordinary Reel plays" width="270">
  &nbsp;&nbsp;
  <img src="docs/demo-tiktok.gif" alt="TikTok: a game trailer plays, two Doomsday videos are blurred, the second is revealed with Show anyway, and an ordinary video plays" width="270"><br>
  <sub>Instagram Reels (<a href="docs/demo.mp4">video</a>) and TikTok (<a href="docs/demo-tiktok.mp4">video</a>), recorded on a Pixel 8 with names and profile pictures blurred.</sub>
</p>

Doomless covers the next Reel or TikTok video while you swipe, reads its caption and the text in the video, and uncovers it
about half a second after it stops. If it looks like a spoiler, it stays blurred and muted until you swipe on or tap **Show anyway**.

## Install

1. Download the APK from [Releases](../../releases/latest) and open it on your phone.
2. Open Doomless and tap **Open Accessibility**.
3. Under **Downloaded apps**, turn on **Doomless** and tap **Allow**.
4. Open Instagram Reels or TikTok.

If the switch is blocked, open Doomless → **App info** → ⋮ → **Allow restricted settings** and try again.
The [install guide](INSTALL.md) has more detail, also in Ukrainian.

## Settings

![Settings, a hidden Reel, the reveal effect and the revealed Reel](docs/screens.png)

| | |
|---|---|
| **Relaxed** | Checks only captions and hashtags. Reels aren't covered while they are checked. |
| **Strict** (default) | Covers every Reel for a moment. Also looks for characters and actors, and reads English and Cyrillic text in the video. |
| **Super strict** | Like Strict, but checks again about once a second and keeps Reels without readable text hidden. Uses more battery. |
| **Cover** | Blur, or plain black if even colours and shapes are too much. |
| **Smart check** (beta, off by default) | A small language model that also hides Reels that sound like a spoiler without naming Marvel. Hides some harmless ones too. |
| **Topics** | Marvel is built in. Add your own, such as a series or a match you haven't watched yet. |

## What it can't catch

- Spoilers that are only spoken or shown, without text.
- Text inside the video in scripts other than Latin and Cyrillic. Captions are checked in any script the word list knows.
- Cyrillic text in the video that ML Kit doesn't find as a line at all (2 of 20 test lines, both on busy backgrounds).
- Stylised or very short-lived lettering that the text reader gets wrong.
- The part of a long caption hidden behind "…".
- Comments, Stories, Instagram's main feed, and apps other than Instagram and TikTok.
- TikTok's sound name is checked only after the video is shown, so a video with a Marvel soundtrack can be hidden a moment late.

In a fast swipe, a thin strip of the next Reel can show for a frame or two. An Instagram or TikTok update can also break
Doomless; it shows a warning if it can no longer find videos. TikTok is tested only with version 48.1.4.

## Privacy

Doomless needs Android's Accessibility permission, which is a powerful one, so here is what it does with it:

- It receives events only from Instagram and TikTok, as set in [reels_guard.xml](antispoiler/app/src/main/res/xml/reels_guard.xml).
- It has no internet permission, so nothing can leave the phone.
- Screenshots of Reels are read in memory and never saved. It stores only your settings and two counters.
- It doesn't like, comment, follow or scroll for you.

## How it works

```mermaid
flowchart LR
  A[Finger touches<br>the screen] --> B[Cover follows<br>the next video]
  B --> C[Read author<br>and caption]
  B --> D[Capture the app's window<br>and read its text]
  C --> E{Word list}
  D --> E
  E -- match --> H[Stay hidden,<br>mute]
  E -- no match --> F{Smart check,<br>if on}
  F -- sounds like a spoiler --> H
  F -- fine --> G[Uncover]
```

- **Cover.** An accessibility overlay learns about a touch within 1–5 ms and is drawn ahead of the incoming Reel. The blur is Android's own, live.
- **Finding videos.** Views are looked up by ID, which takes about 5 ms. Walking Instagram's whole screen takes up to half a second. TikTok exposes only a few readable IDs (page, caption, author, tag); its sound name is read on a separate thread.
- **Reading the video.** Android can capture Instagram's or TikTok's window without the cover on top. ML Kit then reads the text on the phone.
  ML Kit only knows Latin letters, so the lines it misreads are read again with PaddleOCR's Cyrillic recognizer (8 MB, ONNX Runtime).
- **Word list.** Names in English and Cyrillic with their grammatical endings, hashtags, fancy fonts and small reading mistakes.
  Common first names count only in pairs: "Steve" alone is fine, "Steve" with "Peggy" isn't.
- **Smart check.** A multilingual MiniLM fine-tuned on made-up spoilers and harmless posts, cut to English and Cyrillic and 46 MB, run with ONNX Runtime.
- **Reveal.** "Show anyway" turns the cover to dust with two AGSL shaders.

Measured on a Pixel 8 with Android 17, the only phone it has been tested on:

| | |
|---|---|
| Decision after a Reel stops | median 0.42 s, or 0.47 s with Smart check |
| Decision after a TikTok video stops | median 0.69 s |
| Smart check, 80 Reels from a real feed | hid 3 of the 53 Reels the word list had let through; all 3 were false alarms |
| Late frames in Instagram, 10 swipes | 0.8–1.1% with blur, 1.1% with black |

[FINDINGS.md](FINDINGS.md) has all measurements, dead ends and Android quirks found along the way.

## Build it yourself

You need JDK 17 or newer and the Android SDK (platform 36).

```bash
cd antispoiler
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The APK is in `antispoiler/app/build/outputs/apk/debug`. It is signed with your own key, so uninstall the released version first.
For a signed release build, put `storeFile`, `alias` and `password` in `antispoiler/keystore.properties`.

| Folder | What's inside |
|---|---|
| [antispoiler](antispoiler) | The Android app, in Kotlin. Antispoiler was its first name; the application ID is now com.therxmv.doomless. |
| [classifier](classifier) | Training data and scripts for Smart check |
| [ocr](ocr) | Converts and checks the Cyrillic text recognizer |
| [logo](logo) | Logo files and the [logo guide](logo/doomless/GUIDE.md) |

The training texts and tests contain no real Doomsday spoilers: their plots are invented or come from older films.

## Licence

Code: [MIT](LICENSE). The Smart check model is based on
[paraphrase-multilingual-MiniLM-L12-v2](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2)
and stays under [Apache 2.0](antispoiler/app/src/main/assets/smart/LICENSE.txt). The Cyrillic text recognizer is PaddleOCR's
[eslav_PP-OCRv5_mobile_rec](https://huggingface.co/PaddlePaddle/eslav_PP-OCRv5_mobile_rec), converted to ONNX, under [Apache 2.0](antispoiler/app/src/main/assets/ocr/LICENSE.txt).
Videos in the demos belong to their authors.

A fan project, not affiliated with Marvel, Disney, Instagram, Meta, TikTok or ByteDance.
