# SPARK BOT 3.1 — offline-first AI assistant (Kotlin + Jetpack Compose)
Created by KV Nikhil @nikhikvk

3.1: readable text, expandable side panel, reliable brain download (space check, backup link, stays awake), streaming voice (faster), custom wake words + live mic test + mic modes.

## What's new in 3.0
- **Left side panel** (☰ or swipe from the left) and a cleaner, more spacious design; Settings in sections.
- **SPARK's own brain, offline:** a small AI model (Qwen 2.5, ~0.5 GB, or Gemma 3 1B) runs on the phone.
  Gemini is only used when it helps (Telugu/Hindi speech, Studio plans, "Gemini first" mode).
- **Human offline voices (Kokoro):** Heart 💗 (sweet female) and Michael 🙂 (friendly male), plus Bella,
  George, Hindi voices and more. Telugu uses the phone voice.
- **Interrupt any time:** say "Hey Spark…" or "stop" while SPARK talks. Several commands in one sentence
  ("torch on and tell me a story") run instantly. Stories can be resumed: "continue".
- **🔊 Sound toggle** (top bar, notification, widget): off = replies only as messages.
- **Live captions**, **Problem log** (Copy button), **Download manager** (resume/delete),
  **Home-screen widget**, **wake-word sensitivity slider**.
- **Updates without uninstalling** once the signing secrets are added to GitHub.

## One-time GitHub setup (signing)
Repo → Settings → Secrets and variables → Actions → New repository secret:
- `SPARK_KEYSTORE` = contents of SPARK_KEYSTORE.txt
- `SPARK_KEY_PASS` = contents of SPARK_KEY_PASS.txt
Never commit the key files into the repo.

## First-time setup on the phone
1. Install, open SPARK, allow all permissions.
2. ☰ → **Downloads**: "Hey Spark" (36 MB), Human voices (132 MB), Offline brain (520 MB). Wi-Fi recommended.
3. ☰ → **Settings → OnePlus 9R setup**.
4. Optional: Settings → AI brain → Gemini key for Telugu/Hindi speech and full Studio plans.

## Building outside GitHub
The offline voice engine's native libraries are added by the GitHub workflow (from the sherpa-onnx v1.12.0 AAR,
arm64-v8a) into app/src/main/jniLibs. For Android Studio, extract `jni/arm64-v8a/*` from that AAR into the same folder.

## Build / run
1. Install **Android Studio** (Koala or newer).
2. Unzip, then **File → Open → SparkBot** folder. Let Gradle sync (it downloads Gradle 8.7 and libraries).
   If Studio asks to create the Gradle wrapper, click **OK**.
3. Plug in your phone (USB debugging on) and press **Run ▶**.
4. Allow every permission SPARK asks for (mic, phone, contacts, SMS, location, notifications).
5. Open **Settings** in the app and tap:
   - *Allow exact alarms*
   - *Don't let battery saver stop SPARK*
   - *App settings* → turn on **Autostart** (Xiaomi/Redmi/Oppo/Vivo/Realme) and allow lock-screen display
   - Set your **office Wi-Fi**, **emergency number** and **trusted contacts** (`mom=+91xxxxxxxxxx, dad=+91xxxxxxxxxx`)

## No Android Studio? Build the APK on GitHub
1. Create a free account at github.com, then **New repository** (name: `SparkBot`, Private is fine) → **Create**.
2. Click **uploading an existing file**. Open the extracted `SparkBot` folder, select **everything inside it**
   (including the hidden `.github` folder) and drag it in. Click **Commit changes**.
3. Open the **Actions** tab. "Build SPARK APK" starts by itself (or click it → **Run workflow**). Wait ~8–12 minutes.
4. When it shows a green tick, open the run → **Artifacts** → download **SPARK-debug-apk** (a zip with `app-debug.apk`).
5. Copy `app-debug.apk` to your phone, open it, and allow "Install unknown apps".

## What Phase 1 does
| Feature | Where |
|---|---|
| Futuristic UI, colour-changing orb, Jarvis / Buddy / Silent modes, startup greeting | `ui/` |
| "Hey Spark" while locked: torch, call, music, story, time, battery, notes, SOS | `service/SparkListenerService.kt` |
| Offline intent detection incl. Telugu/Hindi mix ("torch on cheyyi", "music bajao") | `brain/IntentParser.kt` |
| Smart chat (optional, any OpenAI-compatible API or a PC model server) + memory ("remember that…") | `brain/LlmClient.kt` |
| Spoken reminders with a voice per reminder: water, punch in/out, wake-up, medicine, lunch, eye/stretch, briefing | `reminders/` |
| Done / Snooze / Skip from notification or by voice; repeats louder after 5 min | `ReminderActions.kt` |
| Punch log with proof (time, Wi-Fi, GPS), weekly hours, habit learning | `work/PunchManager.kt` |
| Office Wi-Fi arrival → punch-in prompt; leaving without punch-out → alert + repeat after 10 min | listener service |
| Torch: voice, double-shake, Quick Settings tile, SOS blink, auto-off after 10 min | `device/` |
| SOS: SOS blink, siren, SMS with live location, call emergency contact | `device/SosManager.kt` |
| Battery guardian (15 % warning, "fully charged") | listener service |
| Daily briefing | `briefing/DailyBriefing.kt` |

## Voice commands to try
- "Hey Spark" → "Yes, Nik?" → "turn on torch"
- "Hey Spark, make call" → "Who should I call?" → "Mom"
- "Hey Spark, play music" / "next" / "louder" / "pause"
- "Hey Spark, tell me a horror story" (kids, mystery, motivation, fantasy, sci-fi, comedy, bedtime)
- "Hey Spark, I drank water" / "done" / "snooze"
- "Hey Spark, punch in" / "how many hours did I work"
- "Hey Spark, wake me up at 6 am" / "remind me in 20 minutes to call the electrician"
- "Hey Spark, remember that my bike service is on Friday"
- "Hey Spark, help" → SOS   ·   "Hey Spark, stop"

## Honest limits in Phase 1
- **Wake word** uses Android's speech recognizer in a loop. Some phones play a small beep each time it restarts,
  and it uses roughly 3–5 % battery a day. For production, swap in an offline hotword engine (e.g. Picovoice Porcupine).
- **Voice match** (only Nik's voice) is planned for Phase 4. Right now, while locked, calls go only to *trusted contacts*.
- **Music** controls the last-used music app; with nothing playing before, open your music app once.
- **Shake torch** works best with the screen on or lock screen showing; many phones pause sensors in deep sleep.
- After a **reboot**, reminders are restored automatically, but Android needs one tap on the SPARK notification to restart the microphone.
- Weather and traffic in the briefing come in Phase 3 (Navigation). Image/video/YouTube come in Phase 2.
- SPARK's punch log is its own record; it does not punch you into your company system.

## Next phases
Phase 2 Creator Engine + YouTube Studio · Phase 3 Navigation · Phase 4 Bluetooth/Wi-Fi triggers, WhatsApp, PC Engine, full Security Gate.
