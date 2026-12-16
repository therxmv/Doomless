# Installing Doomless

Needs Android 14 or newer. Встановлення українською нижче.

1. Download the APK from [Releases](../../releases/latest) on the phone, open it, and allow installing from that app if asked.
   If Play Protect warns about an unknown app, that is because it isn't from Google Play.
   If it says **App blocked to protect your device** and only offers **Got it**, Play Protect is refusing apps from
   outside Google Play that ask for Accessibility access. It happens in some countries, and you can't continue from
   that screen. If you have a computer, install over USB instead: turn on **USB debugging**, then run
   `adb install` with the path to the downloaded APK.
2. Open Doomless and tap **Open Accessibility**.
3. Under **Downloaded apps**, open **Doomless**, turn it on and tap **Allow**.
   If the switch is blocked: Doomless → **App info** → ⋮ → **Allow restricted settings**, then repeat.
4. Leave strictness on **Strict**. Relaxed doesn't read text in the video, so it misses a lot.

**Already have Antispoiler, or an older Doomless?** If it was installed before the 1.1 signing key change (any version up
to 1.0, or the first 1.1), uninstall it first. Then follow the steps above. Settings don't carry over.

Hidden Reels are blurred. To see nothing of them at all, choose **Plain black** under **Cover**.

**Smart check (beta)** is off at first. It also hides Reels that sound like a spoiler without naming Marvel.
It hides some harmless Reels too, often about other films and books.

Open Instagram Reels or TikTok. Every video is covered for about half a second after it stops (a bit longer on TikTok), then shown or hidden.

The app reads only Instagram's and TikTok's screens, has no internet permission, and saves only your settings and two counters.

**It can't catch** spoilers that are only spoken or shown without text, comments, or anything outside Reels and TikTok's video feed (Stories, Instagram's main feed).

## Українською

1. Завантажте APK із [Releases](../../releases/latest) на телефон (Android 14+), відкрийте його й дозвольте встановлення.
   Якщо з’являється **App blocked to protect your device** (додаток заблоковано для захисту пристрою) і є лише
   кнопка **Got it**, то Play Protect не пускає додатки не з Google Play, які просять доступ до спеціальних
   можливостей. Так буває в деяких країнах, і з цього екрана продовжити не можна. Якщо є комп’ютер,
   встановіть через USB: увімкніть **Налагодження USB** і виконайте `adb install` зі шляхом до завантаженого APK.
2. Відкрийте Doomless і натисніть **Спеціальні можливості**.
3. У завантажених додатках відкрийте **Doomless**, увімкніть і дозвольте доступ.
   Якщо перемикач заблоковано: Doomless → **Про додаток** → ⋮ → **Дозволити обмежені налаштування**.
4. Залиште суворість **Сувора**. Працює в Instagram Reels і TikTok.
5. Приховані Reels розмиваються. Щоб не бачити їх зовсім, виберіть **Чорний** у розділі **Екран приховування**.
6. **Розумна перевірка (бета)** спочатку вимкнена. Вона ховає ще й Reels, які звучать як спойлер, навіть без назв Marvel.
   Інколи ховає й безпечні, часто про інші фільми та книжки.

**Вже є Antispoiler або старіший Doomless?** Якщо його встановлено до зміни ключа підпису у 1.1 (будь-яка версія
до 1.0 включно або перша 1.1), спочатку видаліть його, а тоді виконайте кроки вище. Налаштування не переносяться.
