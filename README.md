## v4.9d changes
- Tab bar collapse is now plain CSS transitions (pill shrinks to Home, mini slides into the row). Header buttons share one glass pill, on the right. Smoother three-dot menu animation.

## v4.9b changes
- Three-dot menu is now a light custom dropdown (no glass morph): opens instantly, every time, smaller.
- Lyrics offset uses plain -/+ buttons. Library drawer removed; header buttons on the right; collapsed tab bar is one button that reopens the bar and no longer pushes the mini player off screen.

## v4.9 changes
- Three-dot menu: opens every time (a stale menu state no longer swallows the next tap) and opens faster.
- Lyrics offset: the stepper updates now (the sheet text length did not change, so it was never re-rendered).
- Seek bar flat and plain; mini-player progress hair-thin.
- Library/playlist drawer: button moved next to Recent + Profile, Back button (also Android back), built in idle time so opening does not freeze.
- Collapsing tab bar: smooth FLIP animation, mini player uses the same glass as the round buttons.
- Switches: track and fill share one background.
- NOTE: `www/glisse-bridge.js` must be rebuilt (`npm run build:ui`, done automatically by setup-android.sh / GitHub Actions) for the JS fixes.

## v4.8 changes — the whole UI on real glisse 1.0.2 (Apple Liquid Glass)
Every glisse component is mounted inside the app's existing elements (one React root, portals). The app's logic is untouched: glisse controls drive the original buttons / inputs, so handlers, settings and saved data keep working.
- `Toolbar` page headers (+ `SidebarTrigger`) · `TabBar` · `Button` (all round/text buttons) · `Glass` (mini player, toast, error banner)
- `Slider` for **every** bar: seek bar, volume, EQ, all settings sliders — glisse draws the only bar (the app's own track styling no longer paints a second one)
- `Switch` / `Checkbox` (ignored-folders list) / `SegmentedControl` / `Select` (EQ presets) in Settings
- `Menu` for every ⋯ (songs, player, playlists) · `ContextMenu` on long-press / right-click of a song · `Sheet` + `ScrollArea` for the other bottom menus
- `RadioGroup` (sort) · `Stepper` (lyrics offset) · `Combobox` (add to playlist) · `Modal` + `Input` (new / rename playlist) · `Dialog` (confirm delete) · `SearchField` · `Progress` (mini player) · `Spinner` (searching / scanning)
- `Sidebar` library drawer (button at the left of the Home header)
- Launch: logo splash, then the page rises in with a soft stagger; the bottom bar floats up last. Skipped when "Reduce motion" is on.
- Calmer motion: glisse springs ~30 % slower (`localStorage["sb2.mot"]`, 1 = glisse default, 0.68 = default here), the app's own animations ~40 % longer, softer overshoot.
- Performance: refraction is off by default (glisse's own `data-glisse-refraction="off"`; Settings > Glass refraction turns bending on), glisse's WebGL warm-up is skipped, canvases render at 1x, pop-ups (Sheet, Menu, Modal, Dialog, Sidebar) are built the first time they are used, observers only watch what changed.
- Fixed: Settings > Look options appearing twice.
- `glisse-bridge/` = source, `www/glisse-bridge.js|css` = built (committed). `npm run build:ui` rebuilds; `setup-android.sh` does it automatically and falls back to the committed files.
- Unchanged: lyrics & full-screen lyrics, Car mode, widgets, native code.

## Publishing on Myket (release, not debug)
Myket rejects debug APKs. You need a **signed release APK**:
1. Once: `bash make-keystore.sh` (needs Java). Keep `soundbeat-release.jks` and its passwords forever — every update must use the same key.
2. GitHub repo > Settings > Secrets > Actions, add: `SB_KEYSTORE_B64` (output of `base64 -w0 soundbeat-release.jks`), `SB_STORE_PASS`, `SB_KEY_ALIAS` (soundbeat), `SB_KEY_PASS`.
3. Actions > **Build Release APK (for Myket)** > Run workflow. For each new upload, raise `version_code`.
4. Download `SoundBeat-release-apk` and upload that APK to Myket.

## v4.7 changes — iOS 26 Liquid Glass
- **Real glass refraction**: the tab bar, mini player, round buttons, song menu (sheet) and toasts now bend whatever is behind them at the edges (SVG displacement map per element, rebuilt on resize), like iOS 26. Needs a Chromium-based WebView (Android System WebView / Chrome); on anything else the app silently keeps the frosted-blur look.
- New glass material: bright top-left / soft bottom-right rim light, inner glow, specular gradient; separate light-theme version.
- The active tab is now a small glass lens inside the bar; buttons have a springy press animation.
- Settings > General: new **Glass refraction** switch (turn it off on low-end phones). It is also off automatically with *Reduce motion & glass*.
- Only `www/index.html` changed (block `#sb-lg` + `#sb-lg-js` at the end of the file, plus 4 small hooks in the settings code).

## v4.6 changes
- **Persian everywhere**: when the app language is Persian, every screen (Home, Library, Search, song menus, sleep timer, queue, playlist dialogs, lyric editor / share, toasts, empty states) is Persian — not only Settings. Switching back to English restores everything.
- **Home** now lists *all* your songs by default (no more "See all" for Your songs).
- **Lyrics**: a song that continues after the app is reopened (resumed mid-song) now loads its lyrics, in the player, on the cover and in full screen. A safety check also loads them when you press play / open lyrics / open full screen.
- **Full-screen lyrics**: changing track with the full-screen next / previous buttons now updates the title, artist and cover.

## v4.5 changes
- Playlist: manual order is now done right inside the playlist — **hold a song, then drag it up/down** (auto-scrolls near the edges, haptic tick, smooth settle). The old "Reorder songs" menu item is gone. Works while the playlist sort is "Default" (otherwise a short hint appears).
- Settings > General: **About is always the last box**.
- Widgets: buttons (previous / play-pause / next) hardened — the widget always gets its buttons even if cover drawing fails, each button has its own PendingIntent, and the invisible trampoline activity uses a translucent theme instead of NoDisplay (some launchers/Android versions drop NoDisplay trampolines).

## v4.4 changes
- Lyrics: every song is really searched (LRCLIB → 9 sites → Genius). A found lyric is saved and **verified**; "no internet" is never saved as "no lyrics"; "not found" is remembered for 2 days (no repeated slow searches); Genius results must match the song title.
- Share lyrics: picked lines are cleared after Next / Cancel / closing the share sheet / closing the player.
- Errors: the red debug box is replaced by a glass banner with a short, friendly message (Details / Copy for bug reports).

# Sound Beat – Android 2.1 Liquid Glass

نسخه‌ی اندروید Sound Beat (Capacitor). ظاهر شبیه iOS/Apple Music:

- **Home** : پلی‌لیست‌ها + Liked Songs، «Recently played» (سری پیش گوش دادی) و «Your songs»
- **Library** : کارت آمار گوش‌دادن + همه‌ی پوشه‌های موزیک گوشی (هر پوشه = یک آیتم)
- **Search** : جستجو توی آهنگ / خواننده / آلبوم / پوشه
- پلیر کامل با پس‌زمینه‌ی بلور از کاور، متن آهنگ سینک‌شده (LRCLIB + Genius، پشتیبانی RTL فارسی)،
  Sleep timer، Lyrics offset، Queue، Shuffle/Repeat
- **Explore حذف شده**، Spotify هم (وابسته به Electron بود)

## نسخه 2.1 — Liquid Glass
- پوسته Liquid Glass با رنگ کاستوم، بلور قابل تنظیم، کاهش افکت‌ها، تم روشن/تاریک و پس‌زمینه دلخواه\n- پنل تنظیمات فارسی/انگلیسی، ادیتور لیریک LRC، دریافت آنلاین و ذخیره آفلاین، ساخت و ذخیره کارت Share Lyrics
- انیمیشن‌های نرم و حالت تمام‌صفحه لیریک در پلیر\n\n## ساخت APK (بدون کامپیوتر، فقط با گیت‌هاب)
1. یه ریپوی جدید توی GitHub بساز و محتوای این پوشه رو آپلود کن.
2. برو تب **Actions → Build APK → Run workflow**.
3. بعد از ~۵ دقیقه، از قسمت Artifacts فایل `SoundBeat-debug-apk` رو دانلود کن، unzip کن و `app-debug.apk` رو نصب کن.

## ساخت روی کامپیوتر
نیاز: Node 18+, JDK 17, Android SDK
```
bash setup-android.sh
cd android && ./gradlew assembleDebug
# خروجی: android/app/build/outputs/apk/debug/app-debug.apk
```
یا بعد از `bash setup-android.sh` پوشه‌ی `android` رو با Android Studio باز کن.

## ساختار
- `www/index.html` : کل رابط و منطق پخش
- `android-overlay/java/MusicLibraryPlugin.java` : اسکن MediaStore (پوشه‌ها، تگ‌ها) + استخراج کاور
- `setup-android.sh` : پروژه‌ی اندروید رو می‌سازه، پلاگین/پرمیشن/آیکن رو اضافه می‌کنه

## نسخه 3.0
- کنترل پخش از نوتیفیکیشن و قفل‌صفحه (کاور + قبلی/پخش/بعدی + نوار زمان) با `MediaControlPlugin` و `PlaybackService`
- Crossfade (۰ تا ۱۲ ثانیه) و Gapless · پشتیبان‌گیری/بازیابی با یک فایل JSON
- لیریک: اندازه، فونت، حالت تمرکز · کارت Share با چند پس‌زمینه (رنگی، بلور کاور، روشن)
- پریست تم (Aurora / Midnight / Sunset) · بکگراند متحرک از رنگ کاور · Haptic
- ویرایش نام/خواننده/کاور (با جستجوی کاور آنلاین) · نادیده‌گرفتن پوشه‌ها (واتساپ، ضبط تماس)
- دکمه تنظیمات داخل پروفایل · انیمیشن‌های Push/Pop مثل iOS
- رفع باگ: تنظیمات (`put`) به‌خاطر خطای «Assignment to constant variable» هیچ‌وقت ذخیره نمی‌شد

## نسخه 3.1 (ممیزی و رفع باگ)
- **رفع باگ مهم Crossfade:** انیمیشن محو شدن با `requestAnimationFrame` اجرا می‌شد و وقتی صفحه خاموش یا برنامه بک‌گراند بود متوقف می‌شد؛ آهنگ بعدی با ولوم ۰ (سکوت) پخش می‌شد. حالا با تایمر کار می‌کنه
- کاور ویرایش‌شده‌ی دستی حالا روی نوتیفیکیشن و قفل‌صفحه هم نشون داده می‌شه (قبلاً فقط توی خود برنامه بود)
- Haptic و Share/Backup توی APK بدون باندلر هم پیدا می‌شن (`registerPlugin` به‌عنوان جایگزین)
- شماره‌ی نسخه توی «درباره» و پروفایل یکدست شد

### محدودیت‌های شناخته‌شده
- ویرایش تگ فقط داخل برنامه اعمال می‌شه (روی خود فایل آهنگ نوشته نمی‌شه)
- Gapless به‌صورت هم‌پوشانی خیلی کوتاه (۰٫۳۵ ثانیه) پیاده شده، نه gapless واقعی در سطح دیکدر

## نسخه 3.2
- انیمیشن لیریک: اسکرول فنری نرم بین خطوط (با تایمر، قابل قطع با لمس)، حرکت آبشاری خطوط اطراف، و انیمیشن ورود/خروج هنگام رفتن از صفحه‌ی کاور به لیریک و برعکس
- اکولایزر ۵ باند + Bass boost (با Web Audio، بدون کد native) و پریست‌های Flat / Bass / Vocal / Treble
- سرعت پخش (۰٫۵x تا ۲x) · Fade-out در Sleep timer (۱۲ ثانیه)
- ادامه از جایی که ول کردی (صف + موقعیت)، حتی بعد از بستن برنامه
- پیدا کردن آهنگ‌های تکراری (با امکان مخفی کردن هر نسخه) · حالت ماشین (دکمه‌های درشت، صفحه روشن می‌مونه)
- بکاپ خودکار هفتگی + `allowBackup` فعال (بکاپ خودکار اندروید روی اکانت گوگل) + ارسال بکاپ به Drive از طریق Share
- ۳ ویجت صفحه‌ی اصلی: مربعی (کاور)، کارت (کاور + کنترل)، و کپسولی باریک (`SBWidget.java`، فایل‌های `android-overlay/res`)

### ناتمام
- نوشتن تگ روی خود فایل، Android Auto واقعی (نیاز به MediaBrowserService)، و Google Drive مستقیم (نیاز به OAuth)

## نسخه 3.3
- اسکرول لیریک با فنر میراشده‌ی بحرانی (بدون پرش، قابل قطع با لمس) و مرکز‌کردن خط روی وسط خط (برای خطوط چندسطری هم دقیق)
- ساعت لیریک حالا هر فریم به‌روز می‌شه (قبلاً فقط ~۴ بار در ثانیه با timeupdate) → تغییر خط بدون تأخیر و لرزش
- حذف will-change از همه‌ی خطوط (فقط خط جاری) و سبک‌ترشدن ترنزیشن‌ها
- فارسی و انگلیسی یک‌دست: فونت واحد (Vazirmatn)، اندازه‌ی بصری هم‌تراز (فارسی ۷٪ بزرگ‌تر)، line-height و فاصله‌ی یکسان، چینش یکسان برای کل آهنگ (بر اساس زبان غالب)، نرمال‌سازی ي/ك، ارقام، «؟ ،» و نیم‌فاصله‌ی «می‌»، و بزرگ‌کردن حرف اول خطوط انگلیسی

## نسخه 3.6
- **Car mode** از نو طراحی شد: پس‌زمینه‌ی بلور از کاور، ساعت، کاور بزرگ با درخشش، خط لیریک زنده، نوار پیشرفت قابل‌کشیدن و دکمه‌های بزرگ شیشه‌ای (عمودی و افقی)
- **پلیر و Car mode تمام‌صفحه**: هم نوار بالا (باتری/ساعت) و هم نوار پایین سیستم مخفی می‌شن (`ImmersivePlugin`)؛ ردیف دکمه‌های پایین پلیر دیگه بریده نمی‌شه
- **Liquid Glass مدل iOS 27**: لبه‌های شیشه‌ای براق، و روی تب‌بار «لنز» شیشه‌ای که با لمس بلند می‌شه، آیکن‌ها رو بزرگ‌نمایی می‌کنه و با کشیدن انگشت بین تب‌ها می‌ره
- **فول‌اسکرین واقعی در کل برنامه** (edge-to-edge): نوار وضعیت و نوار پایین سیستم همه‌جا مخفی‌ان و وب‌ویو زیر نوچ/نوارها کشیده می‌شه؛ Full-screen lyrics هم کل صفحه رو می‌گیره
- **تب‌بار هوشمند**: با اسکرول به پایین جمع می‌شه (آیکن تب فعلی | مینی‌پلیر | جستجو) و با اسکرول به بالا یا لمس آیکن باز می‌شه
- رنگ پایین پلیر و صفحه‌ی لیریک از کاور آهنگ گرفته می‌شه (نه صورتی ثابت)
- لیریک: محو شدن خط‌های بالا حذف شد

## نسخه 3.7
- ویجت 2×2: کارت تمام‌کاور با گرادینت پایین، عنوان/خواننده و دکمه پخش؛ گوشه‌های کاور دیگه بریده نمی‌شن
- فول‌اسکرین: پدینگ کیبورد فقط وقتی کیبورد واقعاً بازه اعمال می‌شه + نوارهای سیستم بعد از ضربه روی تب‌ها دوباره مخفی می‌شن
- تب‌بار: لنز لیکوید‌گلس بدون نوشته‌ی بزرگ‌شده بین «خانه» و «کتابخانه» جابه‌جا می‌شه
- لیریک: خط اول دیگه روی کاور نمی‌ره؛ انیمیشن بسته‌شدن لیریک تمام‌صفحه و جابه‌جایی کاور ↔ لیریک
- نام خواننده هم‌استایل نام آهنگ؛ لیریک زیر عنوان با پخش سینک می‌شه

## نسخه 3.8
- **بهینه‌سازی پلیر:** باز و بسته شدن پلیر فقط با `transform` انجام می‌شه (بدون بلور زنده‌ی تمام‌صفحه، بدون کوچیک شدن کل صفحه‌ی پشتش، بدون انیمیشن‌های پله‌ای روی همه‌ی المان‌ها). پس‌زمینه‌ی بلور حالا یک تصویر خیلی کوچیک از کاوره که یک‌بار برای هر آهنگ ساخته می‌شه؛ صفحه‌ی پشت پلیر بعد از باز شدن رندر نمی‌شه.
- **موتور جدید لیریک** برای ۳ حالت: تب لیریک، **لیریک روی کاور** (جدید، با دکمه‌ی روشن/خاموش روی کاور) و فول‌اسکرین (با نوار پخش و دکمه‌های کنترل). فقط با `transform/opacity` حرکت می‌کنه.
- انیمیشن‌ها: ورود آبشاری خطوط، حرکت فنری با تأخیر پلکانی، پر شدن تدریجی خط فعال (راست‌به‌چپ برای فارسی)، نقطه‌های ⋯ برای بخش‌های بی‌کلام، اسکرول دستی با اینرسی و برگشت خودکار.
- **رفع باگ ویجت:** دکمه‌های ویجت حالا وقتی اندروید برنامه رو کشته هم کار می‌کنن؛ برنامه در پس‌زمینه بالا میاد، صف قبلی رو برمی‌گردونه، دستور رو اجرا می‌کنه و برمی‌گرده به صفحه‌ی اصلی (`WidgetActionActivity`, `MediaActionReceiver`).

## نسخه 4.0
- ویجت جدید: کاور با فید به بلور + عنوان + قبلی/پخش/بعدی؛ با تغییر اندازه‌ی ویجت بین ۳ حالت (کوچک، افقی، بزرگ) عوض می‌شه
- جابجایی آهنگ‌های پلی‌لیست با نگه‌داشتن و کشیدن
- لیریک روی کاور حذف شد، کاور تا بالاترین لبه‌ی صفحه می‌آید
- اسم آهنگ و خواننده کوچک‌تر، خواننده با رنگ ملایم کاور

## نسخه 4.1
- Car mode سبک‌تر شد: بدون بلور تمام‌صفحه، بدون backdrop-filter، پیشرفت آهنگ با transform، و صفحه‌های زیرش موقع باز بودنش رسم نمی‌شن


## نسخه 4.2
- **رفع باگ بکگراند دلخواه:** عکس انتخاب می‌شد ولی دیده نمی‌شد، چون `body` روی لایه‌ی عکس رنگ مشکی می‌کشید. حالا شفاف است و یک لایه‌ی تیره‌ی ملایم برای خوانایی روی عکس قرار می‌گیرد
- **ادامه‌ی پخش بعد از بستن برنامه از Recents:** وقتی آهنگ در حال پخش است و برنامه را از recents می‌بندی، `PlaybackService` با یک MediaPlayer نیتیو پخش را از همان ثانیه و با همان صف ادامه می‌دهد (قبلی/بعدی/توقف/Repeat/Sleep timer/سرعت کار می‌کنند). با باز کردن دوباره‌ی برنامه، پخش بدون قطع به رابط برمی‌گردد
- **خط لیریک زیر اسم آهنگ** با انیمیشن Fade + Up عوض می‌شود (خط قبلی بالا می‌رود و محو می‌شود، خط جدید از پایین می‌آید)

### محدودیت‌های حالت «برنامه بسته»
- اکولایزر/Bass و Crossfade فقط داخل برنامه کار می‌کنند (نیتیو ندارند)
- نیتیو فقط ۲۰ آهنگ قبلی و ۳۰۰ آهنگ بعدیِ صف را می‌شناسد
- اگر پخش در حالت مکث بماند، بعد از ۵ دقیقه سرویس خودش بسته می‌شود
- بعضی گوشی‌ها (شیائومی/هوآوی/سامسونگ با «Sleeping apps») با بستن از recents کل پروسه را می‌کُشند؛ برای آن‌ها باید برنامه را از Battery optimization مستثنی کرد


## v4.3
- Lyrics sources: LRCLIB + Genius + Musixmatch, AZLyrics, Lyrics.com, SongMeanings, LyricFind, LyricsFreak, HaniMusic, LineText, Sorud. Pick any source per song from the three-dot menu (Lyrics source). Automatic fallback tries them when LRCLIB has nothing.
- Fixed: synced lyrics now always return to the current line after scrolling (including after a tap while scrolled).
- Fixed: unsynced lyrics can now be selected line by line in Share lyrics.
