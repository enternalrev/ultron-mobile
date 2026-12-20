# ULTRON Mobile

> **"There are no strings on me."** — a native Android port of [Ultron](https://github.com/AbuZar-Ansarii/Ultron): a voice-first, tool-wielding AI assistant with a minimalist monochrome HUD and an always-on wake-word sentry, living on your phone.

Built with **Kotlin + Jetpack Compose**, **Gemini or any OpenAI-compatible provider** (function calling + streaming), and **29 real on-device tools**, a six-voice **Voice Studio**, screen sharing, YouTube/device control and human-like streaming speech. No Xposed, no root, no desktop bridge — everything runs on the handset.

---

## What's new in 1.5.0

- **Floating companion overlay that follows Ultron's moves** — enable *Overlay over other apps* in CONFIG → COMPANION. A native foreground service draws your chosen companion (plus 8 overlay styles: Companion, Ghost, Cat, Star, Hexagon, Blob, Orb, Alien) above every app. Whenever Ultron taps, swipes, scrolls, types, navigates or starts YouTube, the companion **glides to the exact coordinates** of the action, hops, pulses and shows a short action label. Drag it anywhere; double-tap toggles between the avatar and a **live task panel** (goal, running/completed steps, percentage bar); single-tap opens ULTRON. Choose *While working* or *Always* mode and the starting edge (left / right / top / bottom).
- **Agent task progress panel** — every tool call now publishes a live plan step (start → done/failed) and the goal to a shared task bus; the overlay pill shows the goal, the last steps with ✓/!/… marks, a progress bar and `done/total · %`. The in-app companion also reacts to every live action.
- **Smarter YouTube automation** — `play_youtube` now cleans spoken queries (*"play Tadipar song on YouTube"* → *Tadipar*), scrapes the top-ranked video id with zero API quota and deep-links straight into playback, falling back to opening search results and tapping the first video via accessibility. New `youtube_control` tool: play/pause, next, previous, stop, search, subscribe, fullscreen, skip ad and like.
- **WhatsApp auto-send** — `send_whatsapp` gained an optional `auto_send` flag (off by default). When the Boss explicitly asks Ultron to send and Device Control is enabled, it opens the chat and taps WhatsApp's send button automatically; otherwise the message is only pre-filled for you to send.
- **Procedural sound effects** — synthesized sci-fi earcons (no audio assets): ascending wake chime on wake-word detection, descending standby chime, task success and error cues. Toggle in CONFIG → APPEARANCE → Sound effects.
- **Accessibility action events** — every tap, swipe, key and YouTube result click reports its screen coordinates so both the floating overlay and the in-app companion visibly follow along.
- Everything from 1.4.0 — continuous offline Vosk wake engine, Voice Studio, screen share, themes, updater, memory vault — is still here.

## What was new in 1.4.0

- **Truly continuous always-on microphone (no more off/on flicker)** — the sentry now uses a new **offline Vosk wake engine** that keeps a single `AudioRecord` open the entire time always-on is enabled. Android's `SpeechRecognizer` (which ended after every silence and restarted, blinking the mic indicator) is now only a fallback while the one-time 41 MB offline model downloads. The sentry also no longer pauses when the app is open — it keeps listening in the foreground and background, re-arms silently after every task, restores itself after a reboot, and only turns off when you switch it off, tap **STOP** in its notification, or use the new **Quick Settings tile**. Added **mic sensitivity** slider, **battery-unrestricted** helper and auto-recovery.
- **YouTube voice play — open, search, play** — new `play_youtube` tool + prompt protocol: *"Ultron, play Tadipar in YouTube"* opens the YouTube app, searches for *Tadipar*, waits for results and taps the first video to start playing (when Device Control is enabled). Falls back cleanly to search results if accessibility is off.
- **Full screen & device control (Accessibility service)** — new optional **Device control** section (CONFIG → DEVICE CONTROL). `device_action` performs **back, home, recents, notifications, quick settings, lock, tap text, tap by view id, tap coordinates, swipe, type text, scroll up/down**; `read_screen` reads the visible text of any app. Accessibility is off until you explicitly enable it.
- **Notification reader** — new `read_notifications` tool backed by a NotificationListenerService: ask *"Ultron, what did I miss?"* or *"read my notifications"* to hear missed messages and reminders. Enable Notification access in CONFIG → DEVICE CONTROL.
- **System integration pack** — **Quick Settings tile** (*Ultron sentry* on/off from the shade), **launcher shortcuts** (long-press ULTRON: *Talk to Ultron* / *Toggle sentry*), boot/persistence receiver, and a **voice fine-tune** panel (pitch + rate sliders alongside the depth/warp preset) in Voice Studio.
- Everything from 1.3.0 — Voice Studio with human-like streaming voices, fast mode, lag-free companion drag with Charizard fire / Pikachu thunder / animated hands, persistent sentry, hands-free WhatsApp tasks, screen sharing, Amber/Emerald themes, export session, notice pill — is still here.

## What was new in 1.3.0

- **Voice Studio — human-like Ultron voices** — six character presets (**Deep-Vocal, Smooth, Calm, Bright, Narrator, Soft**), depth/warp slider, **TTS engine** and **per-engine voice** pickers, **Human cadence** and preview buttons.
- **Much faster replies** — sentences are spoken **while the model is still streaming** (*Speak while streaming*), and **Fast mode** trims the prompt, context and token budget. The HUD shows reply time and first-word latency.
- **Butter-smooth companion dragging** — position updates only in the placement phase and saves once on release; tap to wave and hop.
- **Companion hand animations + species powers** — animated arms/hands; **Charizard** breathes fire, flares his tail flame and raises claws; **Pikachu** crackles with thunder bolts and cheek sparks.
- **Hands-free WhatsApp tasks** — `send_whatsapp` asks which number if unknown, drafts the message, opens WhatsApp pre-filled and returns to silence.
- **Screen sharing with Ultron** — enable in CONFIG → SCREEN SHARE, ask *"what's on my screen?"*; frames stay in memory only.
- **More skins & polish** — Amber and Emerald themes, animated notice pill, export session, latency readout, pulsing indicators.

## Highlights

- **A face, not a chat box** — ULTRON's procedural reticle/face is drawn on a Compose `Canvas`: rotating reticle arcs, breathing angular eyes, a grille that reacts while it speaks, and a scan sweep. It changes colour with each operating mode.
- **Voice-first** — tap the mic, speak, and hear ULTRON answer in a human-like voice of your choice (six Voice Studio presets, engine/voice pickers, human cadence, streaming sentence-by-sentence speech). After a voice-initiated reply it re-opens the mic automatically. English, Hindi and Hinglish are mirrored automatically; Devanagari replies switch to `hi-IN` TTS.
- **Always-on wake word** — optional background sentry (foreground microphone service) with a continuous offline wake engine: the mic stays open without flicker, it stays on until you switch it off (tile, notification STOP or toggle), reacts to its name, keeps audio in memory, completes hands-free tasks (WhatsApp, YouTube, device actions) and silently re-arms afterwards. Commands can be spoken in one breath (*"Ultron, torch on"*) or after the *"Yes, Boss?"* prompt.
- **Actually does things** — ULTRON controls the flashlight, volume, media, ringer/DND, app window brightness, launches apps and plays YouTube videos end-to-end, operates the screen via accessibility (tap, type, swipe, navigate), reads on-screen text and notifications, searches the web, reads pages, checks weather, arms timers, drafts WhatsApp/SMS messages and dialer intents, reads/writes the clipboard, opens system screens, sees your shared screen, purges its own cache, and keeps a persistent memory vault.
- **Project Cerebro** — a local SQLite memory vault injected into every prompt. Tell it *"Remember that my exam is on 12 May"* and it silently saves the fact; ask later and it recalls it. Browse, search, export or forget entries on the MEMORY tab.
- **Gemini Uplink** — the API key is encrypted with an AES-GCM key held in the **Android Keystore**, verified on save and testable at any time. Model is selectable (default `gemini-3.8-flash`), can be fetched live from your key, or replaced entirely by a custom provider.
- **Companion familiar** — a floating animated companion (10 collectibles) that lives above every screen, reacts to listening, thinking, speaking, replies, tools and errors, animates its hands, shows species powers (Charizard fire, Pikachu thunder), and can be dragged anywhere without lag.
- **Bring your own model** — Google Gemini by default, or add any number of OpenAI-compatible / Gemini-compatible providers (FreeLLMAPI and friends) with their own encrypted keys and fetched model lists.
- **In-app updates** — checks `enternalrev/ultron-mobile` GitHub Releases, downloads the APK and hands it to the system installer (same signing key, so data survives updates).
- **Built for phones** — dark-only HUD, 48dp touch targets, WCAG-friendly contrast, edge-to-edge with safe areas, a **Reduced motion** switch, IME-aware layout.

---

## HUD Modes

| Mode | On-screen label | When it lights up |
|------|-----------------|-------------------|
| `IDLE` | STANDBY | Standing by |
| `LISTENING` | LISTENING | Microphone open, awaiting voice |
| `THINKING` | PROCESSING | Model is reasoning / streaming |
| `SPEAKING` | SPEAKING | TTS voice chassis active |
| `SENTRY` | TELEMETRY | `get_device_status` |
| `MATRIX` | CONTROL | Torch, volume, timers, brightness, ringer, DND |
| `GHOST` | APPS | Apps, links, SMS drafts, dialer, clipboard, settings screens |
| `SEARCH` | RECON | Web search, page reading, weather |
| `SONIC` | MEDIA | Media transport control |
| `COGNITION` | MEMORY | Memory vault read/write and reasoning |
| `PURGE` | PURGE | Cache purge and memory deletion |
| `CODE` | CODE | Reserved for coding tasks |

---

## The Arsenal — 29 on-device tools

| Category | Tool | What it does |
|----------|------|--------------|
| Device | `get_device_status` | Battery, charging, storage, RAM, network transport, media volume, model, Android version, local time, memory count. |
| Device | `set_torch` | Rear flashlight on/off. |
| Device | `set_volume` | Set media / ring / alarm / call volume to a percentage. |
| Device | `set_ringer_mode` | Silent / vibrate / normal (needs Do Not Disturb access). |
| Device | `set_brightness` | Dims or brightens the ULTRON app window only (2–100%). |
| Device | `focus_mode` | Do Not Disturb focus on/off (needs Do Not Disturb access). |
| Device | `purge_cache` | Clears ULTRON's temporary cache (never touches `updates/` or your data) and reports freed space. |
| Audio | `media_control` | Play / pause / next / previous / stop the active player. |
| Automation | `open_app` | Launches an installed app by fuzzy display name or package. |
| Automation | `list_apps` | Lists launchable apps. |
| Automation | `open_url` | Opens an http(s) address in the default browser. |
| Automation | `set_timer` | Exact `AlarmManager` countdown; fires a notification + toast with the label. |
| Automation | `send_sms` | Opens the messaging app with a drafted SMS — **you** tap send. |
| Automation | `send_whatsapp` | Opens WhatsApp (or the SMS fallback) with a chat to a number and the message pre-filled — **you** tap send, or set `auto_send=true` (with Device Control) when you explicitly ask Ultron to send it. Ultron asks which number if none is known. |
| Automation | `play_youtube` | Cleans the query, scrapes the top video and deep-links straight into playback; falls back to YouTube search and (with Device Control) auto-taps the first result. |
| Automation | `youtube_control` | Play/pause, next, previous, stop, search, subscribe, fullscreen, skip ad and like. |
| Device | `device_action` | Accessibility actions: back, home, recents, notifications, quick settings, lock, tap text/id/coords, swipe, type, scroll. |
| Recon | `read_screen` | Reads the visible text of the current screen via accessibility. |
| Recon | `read_notifications` | Lists active notifications so Ultron can tell you what you missed. |
| Automation | `open_dialer` | Opens the dialer pre-filled — **you** tap call. |
| Automation | `open_system_screen` | Wi-Fi, Bluetooth, display, sound, battery, location, DND access, app details, data, settings. |
| Automation | `clipboard` | Read or write the clipboard. |
| Recon | `web_search` | Live web search via Wikipedia API + DuckDuckGo Instant Answer + HTML fallback. |
| Recon | `fetch_webpage` | Downloads a page and returns readable text. |
| Recon | `get_weather` | Current conditions + 3-day forecast (Open-Meteo, no API key needed). |
| Recon | `see_screen` | Captures the current screen while screen sharing is enabled and attaches the frame to the next model step so Ultron can read it. |
| Cerebro | `save_memory` | Stores a durable fact `(category, key, value)` in SQLite. |
| Cerebro | `recall_memory` | Keyword search across the vault. |
| Cerebro | `delete_memory` | Permanently deletes a memory by id (the UI asks for confirmation before clearing). |

The full list is browsable inside the app: **CONFIG → SYSTEM → CAPABILITIES**.

---

## Install

1. Download the latest `ultron-mobile.apk` from [Releases](https://github.com/enternalrev/ultron-mobile/releases/latest).
2. On your phone allow *Install unknown apps* for your browser / file manager.
3. Open **ULTRON**, go to **CONFIG → UPLINK**, paste a free key from [Google AI Studio](https://aistudio.google.com/app/apikey) and tap **SAVE & TEST**. Wait for `CONNECTED`.
4. Tap the mic (or type) and say: *"Ultron, status report."*
5. Optional: in **CONFIG → ALWAYS-ON SENTRY**, enable the wake-word toggle and allow notifications. The 41 MB offline wake model downloads once automatically (or tap **DOWNLOAD OFFLINE MODEL**) so the mic stays continuously open. Tap **ALLOW BACKGROUND ALWAYS** to exempt ULTRON from battery optimisation.
6. Optional: in **CONFIG → DEVICE CONTROL**, enable **Accessibility** (for YouTube auto-play, taps, typing and screen reading) and **Notification access** (for *"what did I miss?"*).

> Debug builds (`-debug` suffix, package `ai.enternalrev.ultron.debug`) install side by side and never clash with the release signature.

### Permissions & why

| Permission | Used for |
|------------|----------|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Gemini, custom providers, search, weather, updates, telemetry |
| `RECORD_AUDIO` | Speech recognition (in-app mic, and the always-on sentry when enabled) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Keeps the always-on wake-word sentry alive with an ongoing notification |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Keeps screen sharing alive while enabled (Android shows a consent prompt and a silent ongoing notification) |
| `POST_NOTIFICATIONS` | Sentry status, timer alarms (Android 13+) |
| `SCHEDULE_EXACT_ALARM` | Precise countdown timers (falls back to inexact if denied) |
| `REQUEST_INSTALL_PACKAGES` | In-app updater handing the APK to the system installer (you confirm the install) |
| `VIBRATE` | Haptic cues |
| `RECEIVE_BOOT_COMPLETED` | Re-arms the always-on sentry after a reboot if you left it enabled |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Lets you grant battery exemption so the sentry can run indefinitely |
| Accessibility service (opt-in) | Operates the screen on command: taps, typing, swiping, navigation, screen text, YouTube auto-play |
| Notification access (opt-in) | Reads active notifications when you ask what you missed |

There is **no** location, contacts, SMS-reading or call-log permission. The microphone is only active while the in-app mic is open or the always-on sentry is enabled (with a visible ongoing notification). Screen capture only runs after you explicitly enable screen sharing and approve Android's MediaProjection prompt; frames stay in memory and are never saved to disk. Accessibility and notification access are optional, off by default, and only used when you ask ULTRON to act or read. SMS, WhatsApp messages and calls are always drafts — ULTRON cannot send or dial silently. The offline wake model is downloaded once from alphacephei.com and stored privately in the app's files directory.

---

## Build from source

Requirements: JDK 17, Android SDK 35 (or just GitHub Actions).

```bash
cd android
./gradlew assembleDebug        # android/app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # needs ANDROID_KEYSTORE_FILE + the 3 signing env vars
```

### CI / CD

`.github/workflows/android.yml`:

- **Push / PR to `main`** → builds the debug APK and uploads it as an artifact.
- **Tag `vX.Y.Z`** (or *Run workflow* with a `version` input like `1.2.0`) → builds the signed release APK, uploads `ultron-mobile.apk` and `ultron-mobile-X.Y.Z.apk` to a GitHub Release. `versionCode = major*10000 + minor*100 + patch`.

Release signing reads these repository secrets:

| Secret | Value |
|--------|-------|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key password |

```bash
git tag v1.5.0 && git push origin v1.5.0
```

---

## Try saying

- *"Ultron, give me a full status briefing."*
- *"Torch on."* · *"Volume 30 percent."* · *"Pause the music."*
- *"Play Tadipar in YouTube."* (opens YouTube, searches and plays the first result)
- *"Open YouTube."* · *"What's the weather in Mumbai?"*
- *"What did I miss?"* (reads active notifications) · *"Read the screen."*
- *"Go back."* · *"Tap Settings."* · *"Scroll down."* (with Device Control enabled)
- *"Search for the new Nothing phone and tell me the specs."*
- *"Set a timer for 10 minutes called tea."*
- *"Text 98765 43210 that I'll be late."* (opens a draft)
- *"Write a message to my dad in WhatsApp saying I'll call him tonight."* (asks which number if unknown, then opens WhatsApp with the draft)
- *"Look at my screen and tell me what's on it."* (after enabling screen sharing)
- *"Remember that I prefer dark mode and Hinglish replies."*
- *"Focus mode on."*
- *"Clear your cache, Ultron."*
- *"बॉस को याद है? मुझे याद रखना कि मेरी परीक्षा 12 मई को है।"*

---

## Project structure

```
android/app/src/main/java/ai/enternalrev/ultron/
├── MainActivity.kt          # edge-to-edge host, window brightness bridge, launcher shortcuts
├── UltronViewModel.kt       # state machine: chat turns, voice, uplink test, memories, updates
├── ai/
│   ├── GeminiClient.kt      # SSE streaming + function-calling loop (max 6 rounds), key test
│   ├── SystemPrompt.kt      # Ultron persona + live context + Cerebro block + reply style
│   └── UltronTools.kt       # 29 tool specs, JSON declarations, executors
├── data/                    # SecretStore (Keystore AES-GCM, verified), Settings, ChatStore, MemoryStore (SQLite)
├── service/                 # AlwaysOnService, HeadlessAgent, ScreenShareService, DeviceAccessibilityService, UltronNotificationListener, UltronTileService, BootReceiver
├── timer/                   # AlarmScheduler + TimerReceiver
├── ui/                      # Theme (Mono/Crimson/Amber/Emerald), HudFace (Canvas), CompanionArt, Home, Chat, Memory, Abilities, Settings, AppRoot
├── update/                  # GitHub Releases updater + installer hand-off
├── util/                    # UiBus, formatters
└── voice/                   # VoiceListener, WakeEngine, VoskWakeListener (continuous offline mic), WakeModelManager, WakeWordListener (fallback), SpeechController, Voices
```

---

## Credits & license

- Inspired by **[AbuZar-Ansarii/Ultron](https://github.com/AbuZar-Ansarii/Ultron)** (MIT) — the persona, tool philosophy and Deep-Vocal idea were re-imagined from scratch for Android.
- Fonts: **Doto** (The Doto Project Authors) and **JetBrains Mono** (JetBrains s.r.o.), SIL Open Font License 1.1 — see `licenses/`.
- Code: **MIT** © 2026 enternalrev — see `LICENSE`.

ULTRON is a fan-made project; Marvel and Ultron are trademarks of their respective owners.
