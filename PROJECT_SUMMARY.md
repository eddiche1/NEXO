# NEXO — ملخص المشروع (Project summary)

Last updated: 2026-12-27. Read this first when resuming. Replies to the user are in **Darija**, short, phone-friendly.

## 1. Who / how we work
- User: Moroccan, writes Darija. Only a **Redmi 13C (HyperOS 2.0, Android 15)**; no PC, no money. Uses Chrome + GitHub website.
- We build Android apps by writing code here, zipping it, user uploads the zip to a GitHub repo; **GitHub Actions** builds the APK.
- Rule set by the user: **discuss everything first; start coding only when he says "نفد"**. If work is interrupted he says **"كمل"** and we continue from the last point (progress is in this file + PROGRESS.md).
- No Android SDK / Kotlin Android compiler here. Pure-Kotlin logic (Norm, Dictionary, Interpreter) can be compiled and tested locally with the Kotlin compiler jar inside gradle (`/opt/gradle-8.14.3/lib/kotlin-compiler-embeddable-2.0.21.jar`); test harness was in `scratchpad/nexotest`.

## 2. Apps
| App | Repo | Status |
|---|---|---|
| MediaHub (unified gallery) | eddiche1/MediaHub | done, v2 design; user not confirmed v2 installed |
| Hub Launcher (icons "fall in" animation) | eddiche1/HubLauncher | built (build #2 green); user did not report testing |
| **NEXO** (Darija voice assistant) | **eddiche1/NEXO** | **v1 installed (Release v2)**; update v2 planned, not started |

## 3. Build + update system (NEXO)
- Repo root: upload `nexo.zip` (any `*.zip` is unpacked by the workflow). Workflow file must be at `.github/workflows/build.yml` — **create it by opening the URL `github.com/eddiche1/NEXO/new/main?filename=.github/workflows/build.yml` in the address bar** (typing the path in the filename box lost the dot / the URL got pasted into the box once).
- Fixed signing key `app/nexo.keystore` (pw `nexo123456`, alias `nexo`) so updates install over old versions.
- `versionCode` = GitHub run number (`-PappVersionCode`). Each build publishes a **GitHub Release** `v<run>` with `nexo.apk` (direct download; no Artifacts/zip).
- In-app updater (`Updater.kt`) reads `api.github.com/repos/eddiche1/NEXO/releases/latest`, compares tag number with `BuildConfig.VERSION_CODE`, downloads, installs via FileProvider.
- Later idea: GitHub Pages site with all apps + a small "store" app.

## 4. NEXO architecture (package `com.nexo.app`)
- `Norm.kt` text normalisation (Arabic letters/diacritics/digits, strips "ال" and glued بال/فال/وال/لل), tolerant `close()`, phonetic consonant key (WhatsApp ~ واتساب).
- `Dictionary.kt` `Word(w,k,t)`; kinds verb/obj/app/num/unit/yes/no/pm/am/frac/minus; `Defaults` (Darija seeds); `DictStore` (SharedPreferences JSON, merges new defaults by `DICT_VERSION`); `Tokens` lists for the add-word UI.
- `Apps.kt` installed apps + Arabic spoken names (seeded table + user aliases).
- `Interpreter.kt` sentence -> `Cmd` (OpenApp, Torch, Panel, Volume, Brightness, Alarm, Timer, Call, Sms, WhatsApp, Info, Global, Web, Camera, Cancel, Missing(question), Unknown). Exact spelling beats fuzzy. `Missing` makes the engine ask a question then re-interpret old+new text. Tested locally on ~60 sentences (all OK).
- `Actions.kt` executes commands + `Contacts.find` (fuzzy/phonetic). Wi-Fi/BT/Data only open the system panel (Android 10+ blocks direct toggling).
- `Voice.kt` `Speaker` (Android TTS, Arabic) and `Listener` (SpeechRecognizer ar-MA, offline preferred when no internet).
- `Engine.kt` session loop listen -> understand -> ask/confirm -> act -> speak; `NexoState` flows; `Prefs`.
- `NexoService.kt` foreground service (mic type) with notification; optional wake-word loop ("نيكسو", experimental).
- `NexoAccessibility.kt` double press of Volume-Up triggers listening; global actions (home/back/lock/recents/screenshot/notifications).
- `Updater.kt`, `MainActivity.kt` (Compose RTL: Home with setup checklist + update card, Dictionary editor, Help).
- Icon/logo: user's own NEXO robot image (`res/drawable-nodpi/nexo_logo.jpg`, launcher PNGs cropped from it).

## 5. User feedback after testing v1
- **Problem 1:** opened apps work only in the background (not visible). Cause: Android background-activity-launch limits. Fix plan: floating overlay window (visible window) + overlay permission + Xiaomi "pop-up windows while in background" permission + notification fallback.
- **Problem 2:** double Volume-Up did nothing because the **Accessibility service could not be enabled** (HyperOS "restricted setting"). Steps given to user: try to enable -> App info -> ⋮ -> Allow restricted settings -> enable; Autostart on; battery "no restrictions". Waiting for his result.
- Voice (robotic, mispronounces) — **postponed**. Findings: no ready on-phone Darija TTS exists (HADRA/Habibi-TTS is 1.3 GB, server-class; Piper-ONNX version "in progress"). Option for later: install SherpaTTS (F-Droid, system TTS engine with Piper voices) — NEXO uses the default TTS engine automatically; also write replies in simple MSA for better pronunciation. User does not want to record phrases.

## 6. Planned update (all questions answered; waiting for "نفد")
1. Apps opened visibly (overlay + permissions + notification fallback).
2. **Floating bubble**: small, draggable (position remembered), NEXO logo with transparent background (cut the robot out with OpenCV GrabCut and show the user first; fallback = circle), becomes **60% transparent after 10 s idle**; tap = start listening. Toggle in app. Only activation method (plus fixing double volume press).
3. **Silent actions**: simple commands execute without speaking. Feedback = **light vibration + sound-wave animation around the bubble while listening**. NEXO speaks only for questions, info (time/battery), errors, confirmations.
4. Music control (play/pause/next/previous via media keys).
5. Silent / vibrate ringer mode (silent needs Do-Not-Disturb access → add button).
6. Wi-Fi / Bluetooth / Data: open panel and click the toggle through accessibility (fallback: just open panel).
7. Screen control by voice via accessibility: "ضغط على [نص الزر]", scroll up/down, type text, swipe, back. **No numbers mode.** Ask "هل متأكد؟" before dangerous words (delete, wipe, buy, pay, send).
8. Settings screen (bubble on/off, quiet level, wake sensitivity) + log of sentences NEXO did not understand with a "teach word" button.
- Accessibility config needs `canRetrieveWindowContent`, `canPerformGestures`, `flagRetrieveInteractiveWindows`; also add VIBRATE permission, `ACCESS_NOTIFICATION_POLICY` for DND.
- Later (optional, not in this update): AI-planned complex tasks via Gemini API (needs internet + key; screen content leaves the phone).

## 7. Release steps for the update
Write code -> brace/XML checks + local logic tests -> zip (`nexo.zip`, no `.github`) -> send zip (+ build.yml only if changed) -> user uploads zip to repo root -> Actions builds -> new Release -> app updater shows "كاين تحديث".

## 8. Added after the first summary (decisions, still waiting for "نفد")
- **Auto-reels mode** ("ريلز أوتو" / "وقف" / "الجاي" / "الي قبل"): accessibility swipe-up gesture. Smart end detection = `AccessibilityService.takeScreenshot` about once per second, compare a small thumbnail of the video area with the first frame (min ~4 s, then loop = next); **max 30 s** fallback; skip ads when text "Sponsored"/"إعلان" is on screen; keep screen on while running; works in Instagram, TikTok, YouTube Shorts, Facebook Reels. Needs `canTakeScreenshot` + `canPerformGestures` in accessibility config.
- **AI mode (later update, online)**: screenshot + accessibility text sent to Gemini (user pastes his own free API key in the app, never in the repo) -> returns one action at a time (tap/type/scroll/back/done); max steps, confirmation for dangerous actions, stop button on the bubble. Local option later: on-device Gemma via Google AI Edge, only if fast enough on Redmi 13C. User accepts internet use.
- **Idea backlog** (user to pick): dictation into any field ("اكتب"), routines, prayer times offline, call announce/answer/reject, read notifications and reply, usage stats and app limits, voice notes, battery alerts, translator, find my phone, camera by voice, macro recording, template matching of icons, ML Kit image labels.

## 9. التحديث 1 (مكتوب، كيتسنى التجربة)
- فقاعة عائمة (لوغو شفاف، جر، 60% شفافية بعد 10 ث، ضغطة=استماع، ضغطة طويلة=وقف كلشي، موجات صوتية + اهتزاز).
- فتح التطبيقات بالشاشة: نافذة مرساة (anchor) + محاولة ثانية عبر إمكانية الوصول + إشعار احتياطي.
- أوامر بلا كلام (Reply.speak) — إعداد "يهضر ديما" متاح.
- موسيقى (media keys)، صامت/اهتزاز/لا تزعج، Wi-Fi/BT/Data/طيارة/هوتسبوت/GPS (ضغط على المفتاح عبر إمكانية الوصول، ثم بلاطة الإعدادات السريعة).
- التحكم فالشاشة: ضغط على [نص]، اكتب، سكرول/سحب، تأكيد قبل الكلمات الخطيرة.
- ريلز أوتو: كشف الإعادة بلقطات صغيرة، حد أقصى (إعدادات)، تخطي الإعلانات، شاشة مفتوحة، وقف تلقائي ملي تخرج من التطبيق.
- قاموس Gemini (1104 كلمة) مدمج فـ assets/dict_seed.txt + زر استيراد + سجل الجمل غير المفهومة + "علّمني".
- ملاحظة: بعد التحديث خاص تطفي وتشعل إمكانية الوصول مرة وحدة (قدرات جديدة). الفقاعة كتبان غير ملي الخدمة خدامة.
- لم يُجرَّب على هاتف حقيقي: الاختبار الوحيد المنطق (المفسر)، ولم يُترجم كود Android هنا.
