# ULTRON Mobile

> **"There are no strings on me."** — a native Android port of [Ultron](https://github.com/AbuZar-Ansarii/Ultron): a voice-first, tool-wielding AI assistant with a minimalist monochrome HUD and an always-on wake-word sentry, living on your phone.

Built with **Kotlin + Jetpack Compose**, **Gemini or any OpenAI-compatible provider** (function calling + streaming), and **22 real on-device tools**. No Xposed, no root, no desktop bridge — everything runs on the handset.

---

## What's new in 1.2.0

- **Retired Gemini model fixed** — Google retired `gemini-2.0-flash`, which produced the *"no longer available"* error. The default model is now `gemini-3.8-flash`; older saved models are migrated automatically, and errors now point to the replacement model. **FETCH** loads every model your key can use, and any custom model ID can be typed in.
- **Custom providers (FreeLLMAPI, OpenRouter, Groq, Ollama, any gateway)** — CONFIG → UPLINK now has a provider picker with **+ ADD**. Add any **OpenAI-compatible** (`/chat/completions`) or **Gemini-compatible** endpoint with its own base URL, model list, model ID and encrypted API key. Each provider can be edited, tested, switched or deleted, and the background wake-word sentry uses the active provider too. Streaming and on-device tool calling work across all of them (gateways that reject tools are retried without them).
- **10 floating companions** — Pikachu, Charmander, Bulbasaur, Squirtle, Eevee, Jigglypuff, Snorlax, Gengar, Psyduck and Charizard are drawn procedurally on a Compose `Canvas` and float above every screen. Drag them anywhere, tap for a reaction (double-tap for a bond bonus). They perk up when listening, show thinking dots while ULTRON works, sing with sound arcs while speaking, hop when a reply lands and droop with a `!` badge on errors. Pick one in CONFIG → COMPANION, set a nickname, size and chatter toggle, and build bond points.
- **More polish & features** — animated tab icons, mode-reactive companion aura, **Boss directives** (extra system-prompt instructions), provider/model status in the session header, and a cleaner UPLINK flow.
- Everything from 1.1.0 — always-on wake-word sentry, Nothing-style monochrome HUD (plus Crimson skin), Doto + JetBrains Mono typography, reduced motion, in-app updates — is still here.

## Highlights

- **A face, not a chat box** — ULTRON's procedural reticle/face is drawn on a Compose `Canvas`: rotating reticle arcs, breathing angular eyes, a grille that reacts while it speaks, and a scan sweep. It changes colour with each operating mode.
- **Voice-first** — tap the mic, speak, and hear ULTRON answer in a deep, warped voice (Android TTS with the *Deep-Vocal* pitch/cadence warp). After a voice-initiated reply it re-opens the mic automatically. English, Hindi and Hinglish are mirrored automatically; Devanagari replies switch to `hi-IN` TTS.
- **Always-on wake word** — optional background sentry (foreground microphone service) that reacts only to its name and keeps the audio in memory. Commands can be spoken in one breath (*"Ultron, torch on"*) or after the *"Yes, Boss?"* prompt.
- **Actually does things** — ULTRON controls the flashlight, volume, media, ringer/DND, app window brightness, launches apps, searches the web, reads pages, checks weather, arms timers, drafts SMS/dialer intents, reads/writes the clipboard, opens system screens, purges its own cache, and keeps a persistent memory vault.
- **Project Cerebro** — a local SQLite memory vault injected into every prompt. Tell it *"Remember that my exam is on 12 May"* and it silently saves the fact; ask later and it recalls it. Browse, search, export or forget entries on the MEMORY tab.
- **Gemini Uplink** — the API key is encrypted with an AES-GCM key held in the **Android Keystore**, verified on save and testable at any time. Model is selectable (default `gemini-3.8-flash`), can be fetched live from your key, or replaced entirely by a custom provider.
- **Companion familiar** — a floating animated companion (10 collectibles) that lives above every screen, reacts to listening, thinking, speaking, replies, tools and errors, and can be dragged anywhere.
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

## The Arsenal — 22 on-device tools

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
| Automation | `open_dialer` | Opens the dialer pre-filled — **you** tap call. |
| Automation | `open_system_screen` | Wi-Fi, Bluetooth, display, sound, battery, location, DND access, app details, data, settings. |
| Automation | `clipboard` | Read or write the clipboard. |
| Recon | `web_search` | Live web search via Wikipedia API + DuckDuckGo Instant Answer + HTML fallback. |
| Recon | `fetch_webpage` | Downloads a page and returns readable text. |
| Recon | `get_weather` | Current conditions + 3-day forecast (Open-Meteo, no API key needed). |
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
5. Optional: in **CONFIG → ALWAYS-ON SENTRY**, enable the wake-word toggle and allow notifications. Then say *"Ultron"* from anywhere.

> Debug builds (`-debug` suffix, package `ai.enternalrev.ultron.debug`) install side by side and never clash with the release signature.

### Permissions & why

| Permission | Used for |
|------------|----------|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Gemini, custom providers, search, weather, updates, telemetry |
| `RECORD_AUDIO` | Speech recognition (in-app mic, and the always-on sentry when enabled) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Keeps the always-on wake-word sentry alive with an ongoing notification |
| `POST_NOTIFICATIONS` | Sentry status, timer alarms (Android 13+) |
| `SCHEDULE_EXACT_ALARM` | Precise countdown timers (falls back to inexact if denied) |
| `REQUEST_INSTALL_PACKAGES` | In-app updater handing the APK to the system installer (you confirm the install) |
| `VIBRATE` | Haptic cues |

There is **no** location, contacts, SMS-reading or call-log permission. The microphone is only active while the in-app mic is open or the always-on sentry is enabled (with a visible ongoing notification). SMS and calls are always drafts — ULTRON cannot send or dial silently.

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
git tag v1.2.0 && git push origin v1.2.0
```

---

## Try saying

- *"Ultron, give me a full status briefing."*
- *"Torch on."* · *"Volume 30 percent."* · *"Pause the music."*
- *"Open YouTube."* · *"What's the weather in Mumbai?"*
- *"Search for the new Nothing phone and tell me the specs."*
- *"Set a timer for 10 minutes called tea."*
- *"Text 98765 43210 that I'll be late."* (opens a draft)
- *"Remember that I prefer dark mode and Hinglish replies."*
- *"Focus mode on."*
- *"Clear your cache, Ultron."*
- *"बॉस को याद है? मुझे याद रखना कि मेरी परीक्षा 12 मई को है।"*

---

## Project structure

```
android/app/src/main/java/ai/enternalrev/ultron/
├── MainActivity.kt          # edge-to-edge host, window brightness bridge, sentry pause/resume
├── UltronViewModel.kt       # state machine: chat turns, voice, uplink test, memories, updates
├── ai/
│   ├── GeminiClient.kt      # SSE streaming + function-calling loop (max 6 rounds), key test
│   ├── SystemPrompt.kt      # Ultron persona + live context + Cerebro block + reply style
│   └── UltronTools.kt       # 22 tool specs, JSON declarations, executors
├── data/                    # SecretStore (Keystore AES-GCM, verified), Settings, ChatStore, MemoryStore (SQLite)
├── service/                 # AlwaysOnService (FGS sentry) + HeadlessAgent (background turn)
├── timer/                   # AlarmScheduler + TimerReceiver
├── ui/                      # Theme (Mono/Crimson), HudFace (Canvas), Home, Chat, Memory, Abilities, Settings, AppRoot
├── update/                  # GitHub Releases updater + installer hand-off
├── util/                    # UiBus, formatters
└── voice/                   # VoiceListener, WakeWordListener, Deep-Vocal TTS warp
```

---

## Credits & license

- Inspired by **[AbuZar-Ansarii/Ultron](https://github.com/AbuZar-Ansarii/Ultron)** (MIT) — the persona, tool philosophy and Deep-Vocal idea were re-imagined from scratch for Android.
- Fonts: **Doto** (The Doto Project Authors) and **JetBrains Mono** (JetBrains s.r.o.), SIL Open Font License 1.1 — see `licenses/`.
- Code: **MIT** © 2026 enternalrev — see `LICENSE`.

ULTRON is a fan-made project; Marvel and Ultron are trademarks of their respective owners.
