# Findings

Measurements and surprises from building Doomless, oldest first. Versions 0.1 to 0.4 were called Antispoiler.

# Reels probe findings (2026-12-14)

Pixel 8, Android 17 (SDK 37), Instagram 458.0.0.58.163. About 20 Reels, adb-injected swipes.

## Next Reel
- At rest the next Reel is NOT readable: not in the normal tree, not by view-ID lookup, and not attached in the
  view dump (`clips_viewer_view_pager` is a ViewPager2 with one attached page).
- During a swipe, `findAccessibilityNodeInfosByViewId` returns current + incoming page with live bounds:
  - incoming `clips_media_component` (author in contentDescription): first seen 54-152 ms after touch
  - incoming `clips_caption_component`: ~300 ms after touch (Litho mounts it when its own strip enters the screen)
  - page settled: ~350-400 ms after touch
- One slow swipe showed an empty caption node first; treat empty as "not ready", not "clean".

## Triggers
- TYPE_VIEW_SCROLLED first arrives with 766-1178 px of 2200 already scrolled. Too late to start the cover.
- 1px TYPE_ACCESSIBILITY_OVERLAY + FLAG_WATCH_OUTSIDE_TOUCH gets ACTION_OUTSIDE 1-5 ms after finger down. Use this.
- Full tree walk during a swipe: 420-514 ms. Never do it there. ID lookup for the page: p50 5 ms, p90 10 ms.
  Page + caption text: mostly 16-36 ms, worst seen 174 ms.

## Cover and capture
- Opaque overlay first frame: 43-52 ms after addView. Keep the window attached and only move/show it.
- `takeScreenshotOfWindow` sees playing video under the cover, without the cover. Not a secure window.
  Capture 22-69 ms; hardware-to-software copy 51-101 ms (first call 476 ms). Min interval 333 ms.

## Caption
- Collapsed captions are cut off at one line ("..."); the hidden part is not in the tree.
- ACTION_CLICK on the caption opens the comments sheet, so do not expand automatically.

## Other pages
- "Suggested for you" pages have no `clips_media_component`. Ads are normal Reels ("Sponsored Reel by ...").

## Not tested
OCR speed, cover following the page, real finger swipes, very fast flings, other phones or Instagram versions.

# App findings (2026-12-14, same phone)

- ID lookups also miss photo posts and "Suggested for you"; those are found as children of the pager.
- Many Reels open on a still image without text. One empty text check proves nothing, so Strict checks twice,
  and looks once more about 0.7 s after showing a Reel.
- Memes run text edge to edge. Cropping the right side to save time turned "doomsday" into "doomsd".
- Text recognition takes 0.35-0.5 s: accessibility services run on the `foreground` cpuset, without the big cores.
- The cover must be drawn before the caption is looked up, and well ahead of the Reel. In a fast flick, one or two
  frames still show a thin strip of the next Reel.
- AGP 9 needs `android.r8.strictFullModeForKeepRules=false`, or ML Kit crashes the release build on start.
  Always test the release APK, not just debug.
- Not exercised: the caption check for photo posts, the "can't read Reels" warning, phones other than the Pixel 8.
- Next: Cyrillic text in the video, then a small multilingual text classifier after the keyword check.

# Text classifier, first baseline (2026-12-14)

- Data: 4,638 generated texts from 323 sentence patterns (English and Cyrillic), all written by Claude. Invented or older-film plots only.
- Tiny model (hashed words and letter groups, logistic regression), threshold 0.5:
  - random split: 401/401 spoilers caught, 0/526 harmless hidden. Meaningless: the same patterns are on both sides.
  - unseen patterns: 1835/2135 caught, 282/2503 harmless hidden.
  - separately written texts: 26/36 caught, 3/36 harmless hidden (Cyrillic 13/20, English 13/16 caught).
  - real harmless Marvel captions from the phone: 1/19 hidden. Unrelated real captions: 6/28 hidden.
- At threshold 0.3: 34/36 caught, 13/36 harmless hidden, 3/19 real Marvel captions hidden.
- The real captions contain no real spoilers, so catching real spoilers is unmeasured.
- test_written.tsv has the same author as the training data, so it is easier than real life.

# MiniLM classifier (2026-12-14)

- paraphrase-multilingual-MiniLM-L12-v2 (Apache 2.0), word embeddings frozen, 3 epochs, about a minute per run on the Mac.
- First texts only: no clear win on separately written sentences. Adding 200 patterns (scenes told loosely, figurative jokes) fixed that.
- test_fresh.tsv (80 sentences) was locked before those texts were written. test_written.tsv is no longer independent.
  Both have the same author as the training texts, and neither contains real Reels spoilers.
- Cutoffs come from unseen training patterns only. Fresh test, three runs each, new texts:
  - MiniLM (95% cutoff): 36, 34, 35 of 40 caught; 0, 3, 6 of 40 harmless hidden.
  - small model (90% cutoff): 37, 36, 35 caught; 10, 7, 9 hidden.
- Saved model = run 1, vocabulary cut 250,002 -> 62,665, int8: 46.4 MB + 2.5 MB tokenizer (full size 471 MB). Cutoff 0.891.
  Same fresh result after shrinking: 36/40 caught, 0/40 hidden. 0/19 real Marvel captions hidden. 3 ms per text on the Mac; phone not measured.
- The app's keyword filter (Strict) on the fresh test: 6/40 spoilers caught, 34/40 harmless hidden. Keywords or model: 36/40.
  Keywords miss names such as Wanda, Gamora, Mysterio, Galactus, Стрендж, Канг, and first names alone (Steve, Tony).
  So the model must read every Reel's text, not only those with a keyword hit. The test lines carry no hashtags, which real posts often do.
- Rebuild: make_data.py, extra_data.py, train_minilm.py <model> <out> train_v2.tsv, shrink.py, check_final.py.

# Keyword gap closed in 0.2 (2026-12-14)

- Two causes: missing names, and Cyrillic names listed in one form only. Added both.
- First names too common to block alone count in pairs ("Steve" + "Peggy"). Deliberately not used: питер, наташа, один, vision, strange, charles.
- "gambit" moved to pairs (chess), "doom scrolling" no longer counts as Doom.
- Spoilers caught, Strict: test_names.tsv (locked before the change) 30/30 on the first try, ordinary lookalikes hidden 2/40, then 1/40 after a fix.
  test_fresh.tsv 6 -> 32 of 40, test_written.tsv 13 -> 21 of 36. Both were already known when the names were chosen.
- Unrelated real captions hidden: 0/28. Harmless Marvel posts are hidden more than before (38/40 on test_fresh.tsv), as intended for the premiere.
- score_keywords.kt.txt in classifier/ reruns these numbers.
- On the phone: test build 33 Reels, 11 hidden (all on avengers, doomsday, marvel, spider man, x men), 22 shown, no false alarms;
  decision a median 0.42 s after a Reel stops, 0.93 s at most. Release build 14 Reels, 2 hidden, no crash.
  No real Reel has triggered one of the newly added names yet.

# Blur cover in 0.3 (2026-12-14)

- Uses Window.setBackgroundBlurRadius on a Dialog window (radius 150 px plus a dark tint). Live, and no text was readable in any of the 10 blurred Reels compared.
- The window blurs its full area. To blur only the covered strip, a new background is set after the blur exists; its callback is the
  LayerDrawable that holds the blur. Blur must be requested before the window opens, because Android enables it asynchronously.
- If the blur layer can't be reached or cross-window blur is off, the cover is solid black.
- Instagram's late frames over 10 swipes: blur 1.12% and 0.79%, black 1.13%. This doesn't include the GPU work for the blur or battery use.
- Not exercised: battery saver switching blur off and on, phones without blur support.

# Smart check (MiniLM) in 0.4 (2026-12-14)

- Optional, off by default, only in Strict and Super strict with the Marvel topic on. It runs after the keywords let a text through,
  so it can hide more Reels but never show one. ONNX Runtime 1.32.0, model read in place from the APK.
- UnigramTokenizer.kt gives the same pieces as the original tokenizer on 6,888 texts (unit test). classifier/export_app.py writes the assets and fixtures.
- Pixel 8, same 199 texts as on the Mac: no score differs at four decimals. Median 5.5 ms in the foreground.
  Inside the service, on the slower cores: median 39 ms, max 133 ms. Loading 0.4-1.1 s. About 47 MB more memory (286 vs 238 MB).
- Real feed, Strict, 80 Reels: keywords hid 27, the model 3 more of the other 53. All 3 were false alarms for Marvel: two Hunger Games posts and
  one about a character's death in another book series. It caught no real Marvel spoiler the keywords had missed; none was seen in the feed.
- Decision a median 0.47 s after a Reel stops, 1.09 s at most (0.2 without the model: 0.42 and 0.93).
- Some misread Cyrillic in capitals still reaches the model; none of it passed the cutoff.
- Minified build: model loads and scores (checked with a logging copy of the same build). APK 95 MB, up from 15 MB.
- Not tested: Super strict with the model, battery use, other phones.

# Renamed to Doomless in 0.5 (2026-12-15)

- Only the visible name and icon changed. The application ID stays com.antispoiler.app and the signing key is the same, so it updates 0.1-0.4 in place.
  Changing either would make it a second app, without the settings and the Accessibility permission.
- Icon files come from logo/build_final.py. The old bitmap icons are gone: Android 8+ doesn't use them and the app needs Android 14.
- Pixel 8: updated over 0.4, protection stayed on, settings kept. 8 Reels, 2 hidden, no crash.
- One of the 6 shown Reels had Ukrainian text in the video naming Doomsday ("...spoilers for Doomsday", spelled Думсдей). It wasn't a spoiler,
  but it is a real case of the known gap: text in Cyrillic inside a video isn't read.

# Green icon in 0.6 (2026-12-15)

- Logo and icon recoloured to Cloak green #14573A and steel #E3E9E6. The code is byte-for-byte the same as in 0.5: only the manifest,
  the icon and the resource table differ.
- 26 unit tests pass. Not installed on the phone.

# Reveal effect in 0.7 (2026-12-15)

- "Show anyway" turns the cover and the button to dust, outwards from the button, in about 1.5 s. Dust.kt, two AGSL shaders (Android 13+).
- Android's live blur can't have holes, so a still blurred picture replaces it: a window capture shrunk 16 times and averaged on the CPU. 42-89 ms on the Pixel 8.
  If it isn't ready within 450 ms, or animations are off in Android, the cover just disappears as before.
- A touch during the effect fades it in 150 ms; the next Reel gets its normal cover.
- Pixel 8: the first version needed up to 57 ms of GPU time a frame. Split into a sharp, cheap layer and flying grains at half size:
  984 frames in 8 s with none late on a sample picture. Final build in Instagram: 2 reveals, 206-207 frames each, 1 late each, GPU at most 12 ms.
- Closing the cover after leaving Instagram is as fast as in 0.6 (about 0.55 s on an emulator).
- Once, on the emulator, the service didn't start after an update until the app was opened. Later updates all worked; cause unknown.
- Testing: never run "am force-stop com.therxmv.doomless" on a real phone. Android then turns off the app's Accessibility permission.
- src/debug/DustPreviewActivity shows the effect on a sample picture, without Instagram (test builds only).
- The Smart check hid a Ukrainian sweets advert during this test: a false alarm.
- A Reel about a Doomsday fan site, with the film's logo on a laptop screen, was shown in Super strict with Smart check on, even after swiping away
  and back. The text reader probably got the stylised, half cut-off lettering wrong. Not investigated yet.

# TikTok in 0.8 (2026-12-15)

- TikTok 48.1.4 (com.zhiliaoapp.musically). Readable view IDs: page `view_rootview` (child of the feed's androidx ViewPager),
  caption `desc`, author `title`, tag `feed_multi_tag_layout`. Most other IDs are obfuscated (`psc` for the sound) and will change.
- A shortened caption ends with "…⁠more ⁠|⁠ See translation" (word joiners, U+2060). tiktokClean() removes it.
- Reading all text of a page (121 views) takes 0.3-0.7 s, so it runs on its own thread and only adds the sound's name;
  the verdict doesn't wait for it unless there is no caption.
- Screenshots are cut 13% at the top ("Community Following For You") and 21% at the bottom (caption block).
- Phone, Strict: 25 of 25 swipes recognised, 6 hidden by keywords; shown videos decided a median 0.69 s after stopping (Instagram 0.55 s).
  Fast swipes recorded at 15 fps: no unchecked video was visible in 120 frames. Photo posts and an ad were covered too.
- Smart check does badly on TikTok: about 1 in 5 videos without a keyword was hidden (news in Russian and Ukrainian, Arabic, an AI announcement,
  a Lord of the Rings teaser). On Instagram it was 3 in 53.
- Not tested: TikTok's comments, LIVE previews, Following tab, other TikTok versions, com.ss.android.ugc.trill.

# Package renamed to com.therxmv.doomless (2026-12-15)

- Kotlin package, namespace and application ID changed from com.antispoiler.app to com.therxmv.doomless.
  Android treats it as a new app: it does not update 0.8 or older, and their settings and Accessibility permission don't carry over.
  Users uninstall the old app, install this one and turn on protection again.
- Only names moved: no logic, timing or capture code changed. The antispoiler/ folder and the Antispoiler log tag are unchanged.
- Not tested: on a phone (installing next to the old app, turning on Accessibility, Instagram and TikTok).

# Cyrillic text in videos (2026-12-15, unreleased)

- New languages (Spanish, German and so on) were left out on purpose: English and Cyrillic cover the feeds seen so far, and the one
  measured gap was Cyrillic text inside videos.
- Recognizer: PaddleOCR's eslav_PP-OCRv5_mobile_rec (Apache 2.0; Russian, Ukrainian, Belarusian, plus Latin and digits), Hugging Face
  revision 7553801, converted with paddle2onnx 2.1.0 (paddlepaddle 3.3.1, opset 14). ocr/eslav.py does it all again.
- ONNX against Paddle, same input, 80 rendered lines (20 texts, 4 styles, 12 macOS fonts): largest probability difference 1.0e-4,
  no text differs. Against the true text: 62/80 lines exact, 1.9% of characters wrong (mostly і read as и, ' and Є dropped, І read as 1).
- Paddle's detector wasn't ported. ML Kit's Latin reader still finds Cyrillic lines; it just reads them as nonsense.
  The lines it probably misread (a garbled word, or capitals only) are cut out of the full-size capture and read again, at most 6 per capture.
  A result counts only if most of its letters are Cyrillic and the mean letter probability is at least 0.6.
- The word list gets both readings, so the Cyrillic one can only hide more. The Smart check gets ML Kit's text with those lines replaced.
- Emulator (arm64, Android SDK 36), 4 phone-sized pictures with 20 lines, run through the same code by OcrSelfTestActivity:
  ML Kit found 18 lines and missed 2, both on a busy background. All 18 were picked for a second read, and all 18 came back as Cyrillic.
  With margins of 1/6 of the line height, 12 were exact and some first letters were cut off ("Мой" -> "ой"). With 0.6 of the height
  at the sides, 15 were exact and 5 characters were wrong in the other 3.
  Word list on the same pictures: the Latin reading alone matched 1 of 3 Marvel pictures, and with the Cyrillic reading 3 of 3.
  The harmless picture matched nothing.
- "Думсдей" (with endings, and "Думсдэй") is now in the word list. Before, even a correct reading of the 0.5 Reel would have matched nothing.
- Minified release with the self-tests copied in: both models load (Cyrillic 2.1 s, Smart 1.3 s on the emulator) and give the same
  results as the debug build. Smart check: 152 texts, none flipped, no score differs at four decimals.
- APK 99.28 MB (1.0) -> 107.19 MB: +7.9 MB, the model in fp32, stored uncompressed. Not quantized.
- Timing on the emulator isn't usable: the second read of 3-5 lines took 150-190 ms in the quietest run and up to 3.4 s when the
  Mac was busy (ML Kit slowed down just as much).

## On the phone (same day)

Pixel 8, Android 17 (SDK 37), Instagram 458.0.0.58.163, TikTok 48.1.4. Strict with Smart check on. adb-injected swipes.
The old app (0.8, com.antispoiler.app) is still installed, with its Accessibility service off.

- Self-test pictures, in front: same as the emulator (18 of 20 lines found, all 18 read as Cyrillic, 15 exact). Model loads in 120-240 ms.
- Ms per line, model only. In front: 1 thread 74, 2: 82-88, 3: 58, 4: 34-38, 6: 70, 8: 78. In the background with Instagram playing,
  as the service runs (OcrSelfTestReceiver): 1: 149-153, 2: 77-86, 3: 65-93, 4: 69-99, 6: 116-135. So 2 threads, as for the Smart check.
  ORT's XNNPACK was no faster, and dropping the padding to 320 px changed neither speed nor accuracy. Cutting a line out takes 12-13 ms.
  The service's process may use cores 0-7 (Android's foreground cpuset), not core 8.
- Real Ukrainian and Russian text is read well: ads, posters, memes, recipes ("Збираємо адвент", "Торт без выпечки за 10 минут",
  "РЕЗУЛЬТАТИ ЖЕРЕБКУВАННЯ 1/4 ФІНАЛУ"). Common mistakes: і read as и, ' dropped, a letter lost at a line's edge.
  Stylised English in capitals (perfume names, "CHRISTMAS COUNTDOWN") is picked for a second read and rightly thrown away.
- Instagram, two runs of 30 Reels: 26 + 23 shown, 4 + 7 hidden. About half the captures had lines to read again,
  taking a median 277 ms (2 threads) and 189 ms (4 threads), at most 775 ms.
  Decision after a Reel stops, shown Reels: median 0.71 s and 0.76 s (0.8: 0.47-0.55 s). Split within the runs: with Cyrillic lines
  0.76 s and 0.84 s, without 0.46 s and 0.64 s. So a Reel with Cyrillic text now waits roughly 0.1-0.3 s longer.
- TikTok, 25 videos (slow drags: TikTok ignored fast injected flicks on a photo post, which looked like a hang): 25 recognised, 13 hidden,
  12 shown, decision median 0.70 s (0.8: 0.69 s). TikTok already waits about as long for its own page read.
- 29 hidden in the logged runs (13 "avengers", other names, 7 by the Smart check, 1 "доктор дум" from a caption). None was hidden because
  of the Cyrillic reading: no video in the feed had Marvel names in Cyrillic text. The Smart check now gets readable Ukrainian
  instead of nonsense for the lines read again, and scored it low. One false alarm (0.98) came from misread Cyrillic that wasn't read
  again ("MMXAMN0 CEPTIW49R ...") and still got past SmartText.video; that filter is unchanged.
- Memory: debug service after the benchmarks 273-305 MB PSS; fresh release service after 15 Reels and 10 TikToks 252-283 MB (0.8: 286 MB).
- Release build on the phone: 15 Reels and 10 TikToks, a spoiler hidden, Cyrillic and English videos shown, no crash or restart.
  Release builds don't log, so the Cyrillic reader running inside the release service wasn't seen directly; the minified self-test shows it loads.
- Not tested: battery, real finger swipes, phones other than the Pixel 8, a real Reel with Cyrillic Marvel names in the video, misread
  Cyrillic that looks like ordinary lowercase Latin (it isn't picked), rotated or curved text.

## Two ideas to save time, tested and not used (same day)

- int8 (ONNX Runtime static quantization, QDQ, per channel, calibrated on 80 rendered lines with other texts than the tests): 2.4 MB instead of 7.9.
  Mac: 11.5 instead of 19.6 ms per line; 60/80 test lines exact (fp32 62), 2.2% of characters wrong (1.9%).
  Phone, in the background with Instagram playing, three runs each: 73-79 instead of 92-102 ms per line, only 1.27 times faster.
  Self-test pictures: 12 of 20 Cyrillic lines exact instead of 15, 110 instead of 100 wrong characters of 906. Not worth it.
  Weights-only (dynamic) quantization: 17.0 ms on the Mac, barely faster. Convolutions only: 53/80 exact.
- Skipping lines ML Kit reads confidently as English, to avoid reading English capitals twice. ML Kit's language guess is
  per line and often wrong for misread Cyrillic: "en" for 5 of 20 Cyrillic test lines, and on real Reels the Cyrillic lines got 23 different
  languages. Its confidence separates the rendered test lines (Cyrillic 0.38-0.60, English 0.69-0.90) but not real Reels (70 Reels):
  real Cyrillic lines went up to 0.81 ("НОВИНКА" in an ad), and lines read for nothing from 0.36 to 0.85.
  Skip if confidence >= 0.70: 5 of 72 Cyrillic lines lost, 11 of 23 wasted reads saved. Skip if "en" and >= 0.70: 2 lost
  ("2. Адронний колайдер" at 0.72 and 0.74), 8 saved. Either would miss real Cyrillic text to save about 0.1 s on some English Reels.
- About a third of captures with picked lines read nothing Cyrillic (23 of 95 lines, and 32 of 113, in two runs of 35 Reels). Each costs 70-95 ms a line.
- These two runs, decision after a shown Reel stops: median 0.64 s and 0.59 s (35 Reels each).
- The self-test now has 3 pictures with 15 English lines; all 15 stay as ML Kit read them (none replaced), 12 are read twice.
  The debug log lists, for each line read again, ML Kit's confidence and language and whether it was Cyrillic.
