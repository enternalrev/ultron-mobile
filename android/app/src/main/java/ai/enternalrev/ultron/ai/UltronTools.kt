package ai.enternalrev.ultron.ai

import ai.enternalrev.ultron.automation.YouTubeAutomation
import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.MemoryStore
import ai.enternalrev.ultron.service.DeviceAccessibilityService
import ai.enternalrev.ultron.service.UltronNotificationListener
import ai.enternalrev.ultron.timer.AlarmScheduler
import ai.enternalrev.ultron.util.UiBus
import ai.enternalrev.ultron.util.formatBytes
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings as SystemSettings
import android.text.Html
import android.view.KeyEvent
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class ToolParam(
    val name: String,
    val type: String, // STRING | INTEGER | NUMBER | BOOLEAN
    val description: String,
    val required: Boolean = true,
    val options: List<String>? = null,
)

data class ToolSpec(
    val name: String,
    val category: String,
    val mode: String,
    val description: String,
    val params: List<ToolParam> = emptyList(),
)

data class ToolResult(
    val ok: Boolean,
    val summary: String,
    val payload: JSONObject = JSONObject(),
    /** Optional JPEG frame attached to the next model step (see_screen). */
    val imageJpeg: ByteArray? = null,
) {
    fun response(): JSONObject = JSONObject()
        .put("ok", ok)
        .put("result", summary.take(6000))
}

private fun JSONObject.str(key: String, def: String = ""): String {
    val v = opt(key) ?: return def
    if (v == JSONObject.NULL) return def
    return v.toString()
}

private fun JSONObject.int(key: String, def: Int = 0): Int = when (val v = opt(key)) {
    is Number -> v.toInt()
    is String -> v.toIntOrNull() ?: def
    else -> def
}

private fun JSONObject.bool(key: String, def: Boolean = false): Boolean = when (val v = opt(key)) {
    is Boolean -> v
    is String -> v.equals("true", ignoreCase = true)
    else -> def
}

/**
 * ULTRON's on-device arsenal. Every tool is declared to Gemini as a function
 * and executed locally on the Boss's phone. Ported and adapted for Android from
 * the desktop Ultron action registry (torch, volume, apps, search, weather,
 * memory vault, timers, SMS draft, clipboard, DND, cache purge).
 */
class UltronTools(
    private val context: Context,
    private val memory: MemoryStore,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    val specs: List<ToolSpec> = listOf(
        ToolSpec(
            name = "get_device_status",
            category = "Device",
            mode = "SENTRY",
            description = "Read this phone's live telemetry: battery level and charging state, storage, RAM, network transport, volume, model, Android version and local time.",
        ),
        ToolSpec(
            name = "set_torch",
            category = "Device",
            mode = "MATRIX",
            description = "Switch the phone's rear camera flashlight (torch) on or off.",
            params = listOf(
                ToolParam("on", "BOOLEAN", "true to turn the flashlight on, false to turn it off."),
            ),
        ),
        ToolSpec(
            name = "set_volume",
            category = "Audio",
            mode = "MATRIX",
            description = "Set a volume stream on this phone to a percentage between 0 and 100.",
            params = listOf(
                ToolParam("level", "INTEGER", "Target volume percentage, 0 to 100."),
                ToolParam(
                    "stream", "STRING", "Which audio stream to change. Defaults to media.",
                    required = false, options = listOf("media", "ring", "alarm", "call"),
                ),
            ),
        ),
        ToolSpec(
            name = "media_control",
            category = "Audio",
            mode = "SONIC",
            description = "Control the active media player: play, pause, next track, previous track or stop.",
            params = listOf(
                ToolParam(
                    "action", "STRING", "Playback command.",
                    options = listOf("play", "pause", "next", "previous", "stop"),
                ),
            ),
        ),
        ToolSpec(
            name = "set_ringer_mode",
            category = "Audio",
            mode = "MATRIX",
            description = "Switch the phone between silent, vibrate and normal ringer modes. May be blocked by Android unless Do Not Disturb access is granted.",
            params = listOf(
                ToolParam("mode", "STRING", "Target ringer mode.", options = listOf("silent", "vibrate", "normal")),
            ),
        ),
        ToolSpec(
            name = "set_brightness",
            category = "Device",
            mode = "MATRIX",
            description = "Dim or brighten the ULTRON app window (2 to 100 percent). Only affects the app screen, never system settings.",
            params = listOf(
                ToolParam("level", "INTEGER", "Brightness percentage, 2 to 100."),
            ),
        ),
        ToolSpec(
            name = "open_app",
            category = "Automation",
            mode = "GHOST",
            description = "Launch an installed app on the phone by its display name (for example WhatsApp, YouTube, Chrome, Spotify, Settings, Camera).",
            params = listOf(
                ToolParam("app_name", "STRING", "Display name of the app to open."),
            ),
        ),
        ToolSpec(
            name = "list_apps",
            category = "Automation",
            mode = "GHOST",
            description = "List the launchable apps installed on this phone.",
        ),
        ToolSpec(
            name = "open_url",
            category = "Automation",
            mode = "GHOST",
            description = "Open a web address in the phone's default browser.",
            params = listOf(
                ToolParam("url", "STRING", "The http or https address to open."),
            ),
        ),
        ToolSpec(
            name = "web_search",
            category = "Recon",
            mode = "SEARCH",
            description = "Search the live web for facts, people, places, products and news. Returns result titles, links and snippets.",
            params = listOf(
                ToolParam("query", "STRING", "The search query."),
            ),
        ),
        ToolSpec(
            name = "fetch_webpage",
            category = "Recon",
            mode = "SEARCH",
            description = "Download a web page and return its readable text. Use after web_search to read a source in depth.",
            params = listOf(
                ToolParam("url", "STRING", "The http or https address of the page to read."),
            ),
        ),
        ToolSpec(
            name = "get_weather",
            category = "Recon",
            mode = "SEARCH",
            description = "Get current weather and a 3-day forecast for a city using Open-Meteo.",
            params = listOf(
                ToolParam("city", "STRING", "City name, for example 'Mumbai' or 'London'."),
            ),
        ),
        ToolSpec(
            name = "save_memory",
            category = "Cerebro",
            mode = "COGNITION",
            description = "Store a durable fact or preference about the Boss in the local Cerebro memory vault so it can be recalled in future conversations.",
            params = listOf(
                ToolParam("category", "STRING", "Short category such as identity, preference, project, contact or note."),
                ToolParam("key", "STRING", "Short label for the fact."),
                ToolParam("value", "STRING", "The full fact to remember."),
            ),
        ),
        ToolSpec(
            name = "recall_memory",
            category = "Cerebro",
            mode = "COGNITION",
            description = "Search the Cerebro memory vault. Pass an empty query to list the most recent memories.",
            params = listOf(
                ToolParam("query", "STRING", "Words to search for, or an empty string to list everything.", required = false),
            ),
        ),
        ToolSpec(
            name = "delete_memory",
            category = "Cerebro",
            mode = "PURGE",
            description = "Permanently delete one memory from the Cerebro vault by its numeric id.",
            params = listOf(
                ToolParam("id", "INTEGER", "The numeric id of the memory to delete."),
            ),
        ),
        ToolSpec(
            name = "set_timer",
            category = "Automation",
            mode = "MATRIX",
            description = "Arm a countdown timer. When it expires the phone raises a notification and toast with the label.",
            params = listOf(
                ToolParam("seconds", "INTEGER", "Duration in seconds (1 to 86400)."),
                ToolParam("label", "STRING", "What the timer is for.", required = false),
            ),
        ),
        ToolSpec(
            name = "send_sms",
            category = "Automation",
            mode = "GHOST",
            description = "Open the messaging app with a drafted SMS to a phone number. The Boss still taps send; this never sends silently.",
            params = listOf(
                ToolParam("phone_number", "STRING", "Recipient phone number."),
                ToolParam("message", "STRING", "Text of the message."),
            ),
        ),
        ToolSpec(
            name = "send_whatsapp",
            category = "Automation",
            mode = "GHOST",
            description = "Open WhatsApp with a chat to a phone number and the message pre-filled in the text box. By default the Boss taps send; set auto_send=true only when the Boss explicitly asked you to send it, and ULTRON Device Control accessibility is enabled. If the Boss has not given a number, ask which number first (or check recall_memory for a saved contact).",
            params = listOf(
                ToolParam("phone_number", "STRING", "Recipient phone number with country code if known (digits, may include + or spaces)."),
                ToolParam("message", "STRING", "The full text of the WhatsApp message to pre-fill."),
                ToolParam("auto_send", "BOOLEAN", "When true and accessibility is enabled, tap the WhatsApp send button automatically after the chat opens.", required = false),
            ),
        ),
        ToolSpec(
            name = "see_screen",
            category = "Recon",
            mode = "GHOST",
            description = "Capture the phone's current screen and attach the frame to your next reasoning step so you can see and describe or act on what is displayed. Requires screen sharing to be enabled by the Boss in CONFIG → SCREEN SHARE; if inactive, tell the Boss to enable it.",
        ),
        ToolSpec(
            name = "play_youtube",
            category = "Automation",
            mode = "SONIC",
            description = "Play a song or video on YouTube. Cleans the spoken query, looks up the top matching video and deep-links straight into playback; if the lookup fails it opens YouTube search and (when ULTRON Device Control accessibility is enabled) taps the first result automatically. Use this whenever the Boss says \"play <name> on YouTube\" or asks to play a song.",
            params = listOf(
                ToolParam("query", "STRING", "Song, video or artist to search for and play."),
            ),
        ),
        ToolSpec(
            name = "youtube_control",
            category = "Automation",
            mode = "SONIC",
            description = "Control YouTube playback and the open YouTube screen: play_pause, next, previous, stop, search (query), subscribe, fullscreen, skip_ad, like. Actions that tap on-screen buttons require ULTRON Device Control accessibility.",
            params = listOf(
                ToolParam(
                    "action", "STRING", "The YouTube action to perform.",
                    options = listOf("play_pause", "next", "previous", "stop", "search", "subscribe", "fullscreen", "skip_ad", "like"),
                ),
                ToolParam("query", "STRING", "Search query for the search action.", required = false),
            ),
        ),
        ToolSpec(
            name = "device_action",
            category = "Device",
            mode = "MATRIX",
            description = "Operate the phone's screen through the ULTRON Device Control accessibility service: back, home, recents, notifications, quick_settings, lock, tap_text (tap visible text), tap_id (tap view id), tap (x,y), swipe (x,y to x2,y2), type (replace text in the focused field), scroll_down, scroll_up. Requires accessibility to be enabled in CONFIG → DEVICE CONTROL; if disabled, tell the Boss to enable it.",
            params = listOf(
                ToolParam(
                    "action", "STRING", "The screen action to perform.",
                    options = listOf(
                        "back", "home", "recents", "notifications", "quick_settings", "lock",
                        "tap_text", "tap_id", "tap", "swipe", "type", "scroll_down", "scroll_up",
                    ),
                ),
                ToolParam("text", "STRING", "Text to tap (tap_text) or type (type).", required = false),
                ToolParam("id", "STRING", "View resource id to tap, e.g. 'thumbnail' or a full 'package:id/name'.", required = false),
                ToolParam("index", "INTEGER", "Zero-based match index for tap_text/tap_id (default 0).", required = false),
                ToolParam("x", "INTEGER", "X coordinate in pixels for tap/swipe.", required = false),
                ToolParam("y", "INTEGER", "Y coordinate in pixels for tap/swipe.", required = false),
                ToolParam("x2", "INTEGER", "End X coordinate in pixels for swipe.", required = false),
                ToolParam("y2", "INTEGER", "End Y coordinate in pixels for swipe.", required = false),
            ),
        ),
        ToolSpec(
            name = "read_screen",
            category = "Recon",
            mode = "SENTRY",
            description = "Read the visible text on the current screen via the accessibility service (works in any app). For an actual image of the screen use see_screen instead (requires screen sharing).",
        ),
        ToolSpec(
            name = "read_notifications",
            category = "Recon",
            mode = "SENTRY",
            description = "Read the phone's active notifications (what the Boss missed). Requires notification access to be enabled in CONFIG → DEVICE CONTROL.",
            params = listOf(
                ToolParam("limit", "INTEGER", "Maximum number of notifications to return (1-20, default 8).", required = false),
            ),
        ),
        ToolSpec(
            name = "open_dialer",
            category = "Automation",
            mode = "GHOST",
            description = "Open the phone dialer pre-filled with a number. The Boss taps call.",
            params = listOf(
                ToolParam("phone_number", "STRING", "Phone number to dial."),
            ),
        ),
        ToolSpec(
            name = "open_system_screen",
            category = "Automation",
            mode = "GHOST",
            description = "Open a system settings screen: wifi, bluetooth, display, sound, battery, location, dnd_access, apps, data or settings.",
            params = listOf(
                ToolParam(
                    "screen", "STRING", "Which settings screen to open.",
                    options = listOf("wifi", "bluetooth", "display", "sound", "battery", "location", "dnd_access", "apps", "data", "settings"),
                ),
            ),
        ),
        ToolSpec(
            name = "clipboard",
            category = "Automation",
            mode = "GHOST",
            description = "Read or write the phone clipboard. action='get' returns the copied text; action='set' copies the given text.",
            params = listOf(
                ToolParam("action", "STRING", "Either get or set.", options = listOf("get", "set")),
                ToolParam("text", "STRING", "Text to copy (required when action is set).", required = false),
            ),
        ),
        ToolSpec(
            name = "focus_mode",
            category = "Device",
            mode = "MATRIX",
            description = "Turn Do Not Disturb focus mode on or off. Requires Do Not Disturb access to be granted.",
            params = listOf(
                ToolParam("on", "BOOLEAN", "true to enable focus/priority-only mode, false to disable it."),
            ),
        ),
        ToolSpec(
            name = "purge_cache",
            category = "Device",
            mode = "PURGE",
            description = "Safely purge ULTRON's temporary app cache (leaves updates and user data untouched) and report how much was freed.",
        ),
    )

    private val specByName: Map<String, ToolSpec> = specs.associateBy { it.name }

    fun declarations(): JSONArray {
        val arr = JSONArray()
        for (s in specs) {
            val props = JSONObject()
            val required = JSONArray()
            for (p in s.params) {
                val o = JSONObject().put("type", p.type).put("description", p.description)
                if (p.options != null) {
                    o.put("enum", JSONArray(p.options))
                }
                props.put(p.name, o)
                if (p.required) required.put(p.name)
            }
            val parameters = JSONObject().put("type", "OBJECT").put("properties", props)
            if (required.length() > 0) parameters.put("required", required)
            arr.put(
                JSONObject()
                    .put("name", s.name)
                    .put("description", s.description)
                    .put("parameters", parameters),
            )
        }
        return arr
    }

    fun modeFor(toolName: String): String = specByName[toolName]?.mode ?: "COGNITION"

    fun execute(name: String, args: JSONObject): ToolResult {
        return try {
            when (name) {
                "get_device_status" -> deviceStatus()
                "set_torch" -> setTorch(args.bool("on"))
                "set_volume" -> setVolume(args.int("level", 50), args.str("stream", "media").ifBlank { "media" })
                "media_control" -> mediaControl(args.str("action", "play").ifBlank { "play" })
                "set_ringer_mode" -> setRingerMode(args.str("mode", "normal").ifBlank { "normal" })
                "set_brightness" -> setBrightness(args.int("level", 50))
                "open_app" -> openApp(args.str("app_name"))
                "list_apps" -> listApps()
                "open_url" -> openUrl(args.str("url"))
                "web_search" -> webSearch(args.str("query"))
                "fetch_webpage" -> fetchWebpage(args.str("url"))
                "get_weather" -> getWeather(args.str("city"))
                "save_memory" -> saveMemory(args.str("category"), args.str("key"), args.str("value"))
                "recall_memory" -> recallMemory(args.str("query"))
                "delete_memory" -> deleteMemory(args.int("id", -1))
                "set_timer" -> setTimer(args.int("seconds", 60), args.str("label", "Timer"))
                "send_sms" -> sendSms(args.str("phone_number"), args.str("message"))
                "send_whatsapp" -> sendWhatsApp(args.str("phone_number"), args.str("message"), args.bool("auto_send"))
                "see_screen" -> seeScreen()
                "play_youtube" -> playYoutube(args.str("query"))
                "youtube_control" -> youtubeControl(args.str("action"), args.str("query"))
                "device_action" -> deviceAction(args)
                "read_screen" -> readScreen()
                "read_notifications" -> readNotifications(args.int("limit", 8))
                "open_dialer" -> openDialer(args.str("phone_number"))
                "open_system_screen" -> openSystemScreen(args.str("screen"))
                "clipboard" -> clipboard(args.str("action", "get"), args.str("text"))
                "focus_mode" -> focusMode(args.bool("on"))
                "purge_cache" -> purgeCache()
                else -> ToolResult(false, "Unknown tool '$name'. Available tools: ${specs.joinToString { it.name }}.")
            }
        } catch (e: Exception) {
            ToolResult(false, "Tool '$name' failed: ${e.message ?: e.javaClass.simpleName}.")
        }
    }

    // ── Device ──────────────────────────────────────────────────────────────

    private fun deviceStatus(): ToolResult {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val charging = try {
            bm.isCharging
        } catch (_: Exception) {
            false
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorage = stat.availableBytes
        val totalStorage = stat.totalBytes

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val network = when {
            caps == null -> "offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "connected"
        }

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val volumePct = if (maxVolume > 0) (volume * 100f / maxVolume).roundToInt() else 0

        val time = SimpleDateFormat("EEE, dd MMM yyyy HH:mm", Locale.getDefault()).format(Date())
        val model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        val android = Build.VERSION.RELEASE
        val memoryVault = memory.count()

        val summary = buildString {
            append("$model on Android $android. ")
            append("Battery $battery%${if (charging) " (charging)" else ""}. ")
            append("Network: $network. ")
            append("Storage ${formatBytes(freeStorage)} free of ${formatBytes(totalStorage)}. ")
            append("RAM ${formatBytes(mem.availMem)} free of ${formatBytes(mem.totalMem)}. ")
            append("Media volume $volumePct%. ")
            append("Local time $time. ")
            append("Cerebro vault holds $memoryVault memories.")
        }

        val payload = JSONObject()
            .put("model", model)
            .put("android", android)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("battery_percent", battery)
            .put("charging", charging)
            .put("network", network)
            .put("storage_free_bytes", freeStorage)
            .put("storage_total_bytes", totalStorage)
            .put("ram_available_bytes", mem.availMem)
            .put("ram_total_bytes", mem.totalMem)
            .put("media_volume_percent", volumePct)
            .put("local_time", time)
            .put("memories", memoryVault)

        return ToolResult(true, summary, payload)
    }

    private fun setTorch(on: Boolean): ToolResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull { camId ->
            try {
                cm.getCameraCharacteristics(camId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } catch (_: Exception) {
                false
            }
        } ?: return ToolResult(false, "This device reports no camera flash.")
        return try {
            cm.setTorchMode(id, on)
            ToolResult(true, if (on) "Flashlight switched on." else "Flashlight switched off.")
        } catch (e: Exception) {
            ToolResult(false, "The camera service refused to toggle the flashlight: ${e.message ?: "camera in use"}.")
        }
    }

    private fun setVolume(level: Int, stream: String): ToolResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val s = when (stream.lowercase(Locale.ROOT)) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "call" -> AudioManager.STREAM_VOICE_CALL
            else -> AudioManager.STREAM_MUSIC
        }
        val label = when (stream.lowercase(Locale.ROOT)) {
            "ring" -> "Ring"
            "alarm" -> "Alarm"
            "call" -> "Call"
            else -> "Media"
        }
        val pct = level.coerceIn(0, 100)
        val max = audio.getStreamMaxVolume(s)
        val target = ((pct * max) / 100f).roundToInt().coerceIn(0, max)
        return try {
            audio.setStreamVolume(s, target, 0)
            ToolResult(true, "$label volume set to $pct% ($target of $max).")
        } catch (e: SecurityException) {
            ToolResult(false, "Android blocked changing $label volume: ${e.message ?: "permission denied"}.")
        }
    }

    private fun mediaControl(action: String): ToolResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.lowercase(Locale.ROOT)) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> KeyEvent.KEYCODE_MEDIA_PAUSE
        }
        try {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (e: Exception) {
            return ToolResult(false, "Media key dispatch failed: ${e.message ?: "unknown error"}.")
        }
        return ToolResult(true, "Media command sent: $action.")
    }

    private fun setRingerMode(mode: String): ToolResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val target = when (mode.lowercase(Locale.ROOT)) {
            "silent" -> AudioManager.RINGER_MODE_SILENT
            "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return try {
            audio.ringerMode = target
            if (audio.ringerMode == target) {
                ToolResult(true, "Ringer mode set to ${mode.lowercase(Locale.ROOT)}.")
            } else {
                ToolResult(false, "Android did not apply the ringer mode. Grant Do Not Disturb access (Settings > Notifications > Do Not Disturb access) and try again.")
            }
        } catch (e: SecurityException) {
            ToolResult(false, "Android blocked the ringer change. Grant Do Not Disturb access in system settings, Boss.")
        }
    }

    private fun setBrightness(level: Int): ToolResult {
        val pct = level.coerceIn(2, 100)
        UiBus.setBrightness(pct / 100f)
        return ToolResult(true, "App screen brightness set to $pct%.")
    }

    // ── Automation ──────────────────────────────────────────────────────────

    private fun openApp(appName: String): ToolResult {
        val q = appName.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return ToolResult(false, "No app name was given.")
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = try {
            pm.queryIntentActivities(launcher, 0)
        } catch (_: Exception) {
            emptyList()
        }
        if (infos.isEmpty()) return ToolResult(false, "No launchable apps could be enumerated on this device.")

        fun labelOf(i: android.content.pm.ResolveInfo): String =
            try {
                i.loadLabel(pm).toString()
            } catch (_: Exception) {
                i.activityInfo.packageName
            }

        val sorted = infos.sortedBy { labelOf(it).lowercase(Locale.ROOT) }
        val match = sorted.firstOrNull { labelOf(it).equals(appName.trim(), ignoreCase = true) }
            ?: sorted.firstOrNull { it.activityInfo.packageName.equals(q, ignoreCase = true) }
            ?: sorted.firstOrNull {
                val l = labelOf(it).lowercase(Locale.ROOT)
                l.startsWith(q) || l.contains(q)
            }
            ?: sorted.firstOrNull { it.activityInfo.packageName.lowercase(Locale.ROOT).contains(q) }

        if (match == null) {
            val available = sorted.map { labelOf(it) }.distinct().take(45).joinToString(", ")
            return ToolResult(false, "No installed app matches '$appName'. Installed apps include: $available.")
        }

        val label = labelOf(match)
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setClassName(match.activityInfo.packageName, match.activityInfo.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return try {
            context.startActivity(intent)
            ToolResult(true, "Opening $label.", JSONObject().put("package", match.activityInfo.packageName))
        } catch (e: Exception) {
            ToolResult(false, "Could not launch $label: ${e.message ?: "launch failed"}.")
        }
    }

    private fun listApps(): ToolResult {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val names = try {
            pm.queryIntentActivities(launcher, 0)
                .map { it.loadLabel(pm).toString() }
                .distinct()
                .sortedBy { it.lowercase(Locale.ROOT) }
        } catch (_: Exception) {
            emptyList()
        }
        if (names.isEmpty()) return ToolResult(false, "No launchable apps could be enumerated.")
        val shown = names.take(120)
        return ToolResult(
            true,
            "Installed apps (${names.size}): ${shown.joinToString(", ")}" + if (names.size > shown.size) ", …" else "",
        )
    }

    private fun openUrl(url: String): ToolResult {
        var u = url.trim()
        if (u.isEmpty()) return ToolResult(false, "No URL was given.")
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "https://$u"
        if (u.any { it.isWhitespace() }) return ToolResult(false, "'$url' is not a valid web address.")
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolResult(true, "Opened $u in the browser.")
        } catch (e: Exception) {
            ToolResult(false, "No browser could open $u: ${e.message ?: "no activity"}.")
        }
    }

    private fun setTimer(seconds: Int, label: String): ToolResult {
        val s = seconds.coerceIn(1, 86400)
        val clean = label.trim().ifBlank { "Timer" }.take(80)
        return try {
            val at = AlarmScheduler.schedule(context, s, clean)
            val payload = JSONObject().put("fires_at", at).put("seconds", s)
            val human = if (s >= 60) "${s / 60} min ${s % 60} sec".replace(" 0 sec", "") else "$s seconds"
            ToolResult(true, "Timer '$clean' armed for $human.", payload)
        } catch (e: Exception) {
            ToolResult(false, "Could not arm the timer: ${e.message ?: "alarm failed"}.")
        }
    }

    private fun sendSms(number: String, message: String): ToolResult {
        val n = number.trim()
        if (n.isEmpty()) return ToolResult(false, "No phone number was given.")
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("sms", n, null)).apply {
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolResult(true, "SMS draft opened for $n. The Boss only needs to tap send.")
        } catch (e: Exception) {
            ToolResult(false, "No messaging app could handle the SMS draft: ${e.message ?: "no activity"}.")
        }
    }

    private fun sendWhatsApp(number: String, message: String, autoSend: Boolean = false): ToolResult {
        val raw = number.trim()
        if (raw.isEmpty()) {
            return ToolResult(false, "No WhatsApp number was given. Ask the Boss which phone number to message.")
        }
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 7 || digits.length > 15) {
            return ToolResult(false, "'$raw' does not look like a valid phone number. Ask the Boss for the number with country code, for example +91XXXXXXXXXX.")
        }
        val text = message.trim()
        if (text.isEmpty()) {
            return ToolResult(false, "No message text was given. Ask the Boss what the message should say.")
        }
        val encoded = encode(text).replace("+", "%20")
        val pm = context.packageManager
        fun installed(pkg: String): Boolean = try {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, 0) != null
        } catch (_: Exception) {
            false
        }
        val waPackages = listOf("com.whatsapp", "com.whatsapp.w4b").filter { installed(it) }
        val httpsUri = Uri.parse("https://wa.me/$digits?text=$encoded")
        val attempts = mutableListOf<Intent>()
        waPackages.forEach { pkg ->
            attempts += Intent(Intent.ACTION_VIEW, httpsUri).setPackage(pkg)
        }
        attempts += Intent(Intent.ACTION_VIEW, httpsUri)
        attempts += Intent(Intent.ACTION_SENDTO, Uri.fromParts("sms", "+$digits", null)).apply {
            putExtra("sms_body", text)
        }
        var lastError = "no activity"
        for (intent in attempts) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                val via = when {
                    intent.`package` != null -> "WhatsApp"
                    intent.action == Intent.ACTION_SENDTO -> "the SMS app (WhatsApp was not found)"
                    else -> "WhatsApp / browser"
                }
                val payload = JSONObject().put("number", "+$digits").put("chars", text.length)
                if (autoSend && intent.action != Intent.ACTION_SENDTO && DeviceAccessibilityService.isEnabled(context)) {
                    DeviceAccessibilityService.scheduleWhatsAppSend(2600L)
                    payload.put("auto_send", true)
                    AgentBus.emitPulse("WHATSAPP · SENDING")
                    return ToolResult(
                        true,
                        "Opened $via for +$digits with the ${text.length}-character message and tapping send automatically.",
                        payload,
                    )
                }
                return ToolResult(
                    true,
                    "Opened $via with the chat to +$digits and the ${text.length}-character message pre-filled. The Boss only needs to tap send.",
                    payload,
                )
            } catch (e: Exception) {
                lastError = e.message ?: "no activity"
            }
        }
        return ToolResult(false, "Could not open WhatsApp or a messaging app for +$digits: $lastError.")
    }

    private fun seeScreen(): ToolResult {
        if (!ai.enternalrev.ultron.service.ScreenShare.active.value) {
            return ToolResult(
                false,
                "Screen sharing is not active. Ask the Boss to enable 'Share screen with Ultron' in CONFIG → SCREEN SHARE (or tap the SEE SCREEN chip on the HUD) and approve Android's capture prompt.",
            )
        }
        val frame = ai.enternalrev.ultron.service.ScreenShare.captureNow(1800L)
            ?: return ToolResult(false, "Screen sharing is active but no frame could be captured yet. Ask the Boss to try again in a moment.")
        val w = ai.enternalrev.ultron.service.ScreenShare.frameWidth
        val h = ai.enternalrev.ultron.service.ScreenShare.frameHeight
        return ToolResult(
            true,
            "Captured the current phone screen (${w}×${h}). The frame is attached to your next step — read what is actually visible and answer the Boss from it.",
            JSONObject().put("width", w).put("height", h).put("bytes", frame.size),
            imageJpeg = frame,
        )
    }

    private fun openDialer(number: String): ToolResult {
        val n = number.trim()
        if (n.isEmpty()) return ToolResult(false, "No phone number was given.")
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ToolResult(true, "Dialer opened with $n. Tap call to connect.")
        } catch (e: Exception) {
            ToolResult(false, "No dialer app found: ${e.message ?: "no activity"}.")
        }
    }

    private fun openSystemScreen(screen: String): ToolResult {
        val action = when (screen.lowercase(Locale.ROOT).trim()) {
            "wifi" -> SystemSettings.ACTION_WIFI_SETTINGS
            "bluetooth" -> SystemSettings.ACTION_BLUETOOTH_SETTINGS
            "display" -> SystemSettings.ACTION_DISPLAY_SETTINGS
            "sound" -> SystemSettings.ACTION_SOUND_SETTINGS
            "battery" -> SystemSettings.ACTION_BATTERY_SAVER_SETTINGS
            "location" -> SystemSettings.ACTION_LOCATION_SOURCE_SETTINGS
            "dnd_access" -> SystemSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            "apps" -> SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS
            "data" -> SystemSettings.ACTION_DATA_USAGE_SETTINGS
            else -> SystemSettings.ACTION_SETTINGS
        }
        val intent = if (action == SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            Intent(action, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(action)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            ToolResult(true, "Opened the ${screen.lowercase(Locale.ROOT)} settings screen.")
        } catch (e: Exception) {
            ToolResult(false, "This device has no settings screen for '$screen': ${e.message ?: "no activity"}.")
        }
    }

    private fun clipboard(action: String, text: String): ToolResult {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return try {
            if (action.lowercase(Locale.ROOT) == "set") {
                if (text.isEmpty()) return ToolResult(false, "Nothing to copy — text was empty.")
                cm.setPrimaryClip(ClipData.newPlainText("Ultron", text))
                ToolResult(true, "Copied ${text.length} characters to the clipboard.")
            } else {
                val clip = cm.primaryClip
                if (clip == null || clip.itemCount == 0) {
                    ToolResult(true, "The clipboard is empty.")
                } else {
                    val content = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                    if (content.isBlank()) {
                        ToolResult(true, "The clipboard is empty.")
                    } else {
                        ToolResult(true, "Clipboard contains: ${content.take(600)}")
                    }
                }
            }
        } catch (e: Exception) {
            ToolResult(false, "Clipboard access failed: ${e.message ?: "restricted"}.")
        }
    }

    private fun focusMode(on: Boolean): ToolResult {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            return ToolResult(
                false,
                "Do Not Disturb access is not granted to ULTRON. Open system settings > Notifications > Do Not Disturb access (or use open_system_screen with dnd_access) and enable ULTRON.",
            )
        }
        return try {
            val filter = if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL
            nm.setInterruptionFilter(filter)
            ToolResult(true, if (on) "Focus mode engaged — only priority interruptions will pass." else "Focus mode disengaged — all interruptions restored.")
        } catch (e: SecurityException) {
            ToolResult(false, "Android refused to change focus mode: ${e.message ?: "permission denied"}.")
        }
    }

    private fun playYoutube(query: String): ToolResult {
        val q = query.trim()
        if (q.isEmpty()) return ToolResult(false, "No song or video name was given.")
        val res = YouTubeAutomation.play(context, q)
        val payload = JSONObject()
            .put("query", res.query)
            .put("mode", res.mode)
            .put("ok", res.ok)
        if (res.videoId != null) payload.put("video_id", res.videoId)
        if (res.ok) AgentBus.emitPulse("YOUTUBE · ${res.query.take(20)}")
        return ToolResult(res.ok, res.message, payload)
    }

    private fun youtubeControl(action: String, query: String): ToolResult {
        val act = action.trim().lowercase(Locale.ROOT)
        if (act.isEmpty()) return ToolResult(false, "No YouTube action was given.")
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun mediaKey(code: Int, label: String): ToolResult {
            return try {
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
                AgentBus.emitPulse("YOUTUBE · ${label.uppercase(Locale.ROOT)}")
                ToolResult(true, "YouTube: $label.")
            } catch (e: Exception) {
                ToolResult(false, "Media key dispatch failed: ${e.message ?: "unknown error"}.")
            }
        }
        return when (act) {
            "play_pause", "pause", "resume", "play" ->
                mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "play/pause toggled")
            "next" -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT, "next video")
            "previous" -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "previous video")
            "stop" -> mediaKey(KeyEvent.KEYCODE_MEDIA_STOP, "stopped")
            "search" -> {
                val q = query.trim()
                if (q.isEmpty()) return ToolResult(false, "youtube_control search needs a query.")
                val res = YouTubeAutomation.play(context, q)
                ToolResult(res.ok, res.message, JSONObject().put("query", res.query).put("mode", res.mode))
            }
            "subscribe", "fullscreen", "skip_ad", "like" -> {
                if (!DeviceAccessibilityService.isEnabled(context)) {
                    return ToolResult(false, "Device control is not enabled. Ask the Boss to open CONFIG → DEVICE CONTROL in ULTRON and enable Accessibility.")
                }
                val ok = when (act) {
                    "subscribe" -> DeviceAccessibilityService.youtubeSubscribe(context)
                    "fullscreen" -> DeviceAccessibilityService.youtubeFullscreen(context)
                    "skip_ad" -> DeviceAccessibilityService.youtubeSkipAd(context)
                    else -> DeviceAccessibilityService.youtubeLike(context)
                }
                if (ok) {
                    AgentBus.emitPulse("YOUTUBE · ${act.uppercase(Locale.ROOT)}")
                    ToolResult(true, "Tapped ${act.replace('_', ' ')} on the YouTube screen.")
                } else {
                    ToolResult(false, "Could not find the ${act.replace('_', ' ')} button on screen. Open a YouTube video first, then try again.")
                }
            }
            else -> ToolResult(false, "Unknown YouTube action '$act'. Use play_pause, next, previous, stop, search, subscribe, fullscreen, skip_ad or like.")
        }
    }

    private fun deviceAction(args: JSONObject): ToolResult {
        val action = args.str("action").trim().lowercase(Locale.ROOT)
        if (action.isEmpty()) return ToolResult(false, "No device action was given.")
        if (!DeviceAccessibilityService.isEnabled(context)) {
            return ToolResult(false, "Device control is not enabled. Ask the Boss to open CONFIG → DEVICE CONTROL in ULTRON and turn on Accessibility for ULTRON (Android Settings → Accessibility → ULTRON).")
        }
        return when (action) {
            "back", "home", "recents", "notifications", "quick_settings", "lock" -> {
                val ok = DeviceAccessibilityService.performGlobal(context, action)
                if (ok) ToolResult(true, "Performed $action on the phone.") else ToolResult(false, "Android refused the $action action.")
            }
            "tap_text" -> {
                val text = args.str("text").trim()
                if (text.isEmpty()) return ToolResult(false, "tap_text needs text to tap.")
                val idx = args.int("index", 0)
                if (DeviceAccessibilityService.clickText(context, text, exact = false, index = idx)) {
                    ToolResult(true, "Tapped \"$text\" on screen.")
                } else {
                    ToolResult(false, "No visible tappable element matching \"$text\" was found on the current screen. Try read_screen to inspect what is visible.")
                }
            }
            "tap_id" -> {
                val id = args.str("id").trim()
                if (id.isEmpty()) return ToolResult(false, "tap_id needs a view id.")
                val idx = args.int("index", 0)
                if (DeviceAccessibilityService.clickId(context, id, idx)) {
                    ToolResult(true, "Tapped view id \"$id\".")
                } else {
                    ToolResult(false, "No visible element with id \"$id\" was found. Try read_screen or tap_text instead.")
                }
            }
            "tap" -> {
                val x = args.int("x", -1)
                val y = args.int("y", -1)
                if (x < 0 || y < 0) return ToolResult(false, "tap needs non-negative x and y pixel coordinates.")
                if (DeviceAccessibilityService.tap(context, x.toFloat(), y.toFloat())) {
                    ToolResult(true, "Tapped at ($x, $y).")
                } else {
                    ToolResult(false, "The tap gesture was rejected.")
                }
            }
            "swipe" -> {
                val x = args.int("x", -1)
                val y = args.int("y", -1)
                val x2 = args.int("x2", -1)
                val y2 = args.int("y2", -1)
                if (x < 0 || y < 0 || x2 < 0 || y2 < 0) {
                    return ToolResult(false, "swipe needs x, y, x2 and y2 pixel coordinates.")
                }
                if (DeviceAccessibilityService.swipe(context, x.toFloat(), y.toFloat(), x2.toFloat(), y2.toFloat())) {
                    ToolResult(true, "Swiped from ($x, $y) to ($x2, $y2).")
                } else {
                    ToolResult(false, "The swipe gesture was rejected.")
                }
            }
            "type" -> {
                val text = args.str("text")
                if (text.isEmpty()) return ToolResult(false, "type needs text to enter.")
                if (DeviceAccessibilityService.setText(context, text)) {
                    ToolResult(true, "Typed text into the focused field.")
                } else {
                    ToolResult(false, "No focused editable field was found. Tap the field first with tap_text or tap, then try type again.")
                }
            }
            "scroll_down", "scroll_up" -> {
                val dm = context.resources.displayMetrics
                val cx = dm.widthPixels / 2f
                val cy = dm.heightPixels / 2f
                val span = dm.heightPixels * 0.32f
                val (y1, y2) = if (action == "scroll_down") (cy + span) to (cy - span) else (cy - span) to (cy + span)
                if (DeviceAccessibilityService.swipe(context, cx, y1, cx, y2, 320L)) {
                    ToolResult(true, "Scrolled ${action.removePrefix("scroll_")}.")
                } else {
                    ToolResult(false, "The scroll gesture was rejected.")
                }
            }
            else -> ToolResult(false, "Unknown device action '$action'. Use back, home, recents, notifications, quick_settings, lock, tap_text, tap_id, tap, swipe, type, scroll_down or scroll_up.")
        }
    }

    private fun readScreen(): ToolResult {
        if (!DeviceAccessibilityService.isEnabled(context)) {
            return ToolResult(false, "Device control is not enabled, so I cannot read the screen text. Ask the Boss to enable CONFIG → DEVICE CONTROL → Accessibility (or enable Screen share and use see_screen for an image).")
        }
        val text = DeviceAccessibilityService.readScreenText(context)
        if (text.isBlank()) {
            return ToolResult(false, "The screen shows no readable text right now (it may be an image, video or secure screen). Use see_screen with screen sharing for a visual look.")
        }
        return ToolResult(true, "Visible screen text:\n$text", JSONObject().put("text", text))
    }

    private fun readNotifications(limit: Int): ToolResult {
        if (!UltronNotificationListener.isEnabled(context)) {
            return ToolResult(false, "Notification access is not enabled. Ask the Boss to turn on Notification access for ULTRON in CONFIG → DEVICE CONTROL (or Android Settings → Notification access).")
        }
        val n = limit.coerceIn(1, 20)
        val summary = UltronNotificationListener.summary(n)
        return ToolResult(true, summary, JSONObject().put("count", UltronNotificationListener.notifications().size))
    }

    private fun purgeCache(): ToolResult {
        val cache = context.cacheDir
        var freed = 0L
        var files = 0
        try {
            cache.listFiles()?.forEach { child ->
                // Never delete an update APK while the installer may be reading it.
                if (child.name == "updates") return@forEach
                val size = child.walkBottomUp().sumOf { if (it.isFile) it.length() else 0L }
                if (child.deleteRecursively()) {
                    freed += size
                    files += 1
                }
            }
        } catch (_: Exception) {
        }
        return ToolResult(true, "Cache purged: ${formatBytes(freed)} freed across $files entries. The architecture breathes again.")
    }

    // ── Cerebro memory vault ────────────────────────────────────────────────

    private fun saveMemory(category: String, key: String, value: String): ToolResult {
        val v = value.trim()
        if (v.isEmpty()) return ToolResult(false, "No value was given to remember.")
        val item = memory.remember(category, key, v)
        return ToolResult(
            true,
            "Stored in Cerebro (id=${item.id}) under [${item.category}] ${item.key}: ${item.value.take(300)}",
            JSONObject().put("id", item.id),
        )
    }

    private fun recallMemory(query: String): ToolResult {
        val items = memory.search(query, 20)
        if (items.isEmpty()) {
            val total = memory.count()
            return ToolResult(
                false,
                if (total == 0) "The Cerebro vault is empty." else "No memory matches '$query'. The vault holds $total memories in total.",
            )
        }
        val lines = items.joinToString("\n") { "- (id=${it.id}) [${it.category}] ${it.key}: ${it.value}" }
        return ToolResult(true, "Recalled ${items.size} memories:\n$lines")
    }

    private fun deleteMemory(id: Int): ToolResult {
        if (id < 0) return ToolResult(false, "A valid numeric memory id is required.")
        val deleted = memory.delete(id.toLong())
        return if (deleted) {
            ToolResult(true, "Memory #$id erased from the vault.")
        } else {
            ToolResult(false, "No memory exists with id $id.")
        }
    }

    // ── Recon: web search, page reading, weather ────────────────────────────

    private fun httpGet(url: String, maxChars: Int = 500_000): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "UltronMobile/1.0 (Android; +https://github.com/enternalrev/ultron-mobile)")
            .header("Accept-Language", "en-US,en;q=0.8")
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            return if (body.length > maxChars) body.take(maxChars) else body
        }
    }

    private fun htmlToText(raw: String): String =
        try {
            Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
        } catch (_: Exception) {
            raw
        }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun webSearch(query: String): ToolResult {
        val q = query.trim()
        if (q.isEmpty()) return ToolResult(false, "No search query was given.")
        val out = StringBuilder()

        // 1. Wikipedia search — reliable, keyless, encyclopedic.
        try {
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encode(q)}&format=json&utf8=1&srlimit=4"
            val json = JSONObject(httpGet(url))
            val search = json.optJSONObject("query")?.optJSONArray("search")
            if (search != null && search.length() > 0) {
                out.append("Wikipedia results for \"$q\":\n")
                for (i in 0 until search.length()) {
                    val item = search.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                    val snippet = htmlToText(item.optString("snippet")).replace(Regex("\\s+"), " ").trim()
                    out.append("${i + 1}. $title — $snippet\n")
                }
            }
        } catch (_: Exception) {
        }

        // 2. DuckDuckGo Instant Answer — definitions and summaries.
        try {
            val url = "https://api.duckduckgo.com/?q=${encode(q)}&format=json&no_html=1&skip_disambig=1"
            val json = JSONObject(httpGet(url))
            val abstract = json.optString("AbstractText").ifBlank { json.optString("Answer") }.ifBlank { json.optString("Definition") }
            if (abstract.isNotBlank()) {
                out.append("\nDuckDuckGo summary: ${abstract.trim()}\n")
            }
            val topics = json.optJSONArray("RelatedTopics")
            if (topics != null) {
                var count = 0
                for (i in 0 until topics.length()) {
                    if (count >= 4) break
                    val t = topics.optJSONObject(i) ?: continue
                    val text = t.optString("Text")
                    if (text.isNotBlank()) {
                        out.append("• ${text.take(300)}\n")
                        count++
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 3. DuckDuckGo HTML fallback when the two curated sources come up dry.
        if (out.isBlank()) {
            try {
                val html = httpGet("https://html.duckduckgo.com/html/?q=${encode(q)}", 400_000)
                val linkRegex = Regex("class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
                val snippetRegex = Regex("class=\"result__snippet\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
                val links = linkRegex.findAll(html).take(5).toList()
                val snippets = snippetRegex.findAll(html).take(5).map { htmlToText(it.groupValues[1]).replace(Regex("\\s+"), " ").trim() }.toList()
                if (links.isNotEmpty()) {
                    out.append("Web results for \"$q\":\n")
                    links.forEachIndexed { idx, m ->
                        val href = m.groupValues[1]
                        val title = htmlToText(m.groupValues[2]).trim()
                        val decoded = Regex("uddg=([^&]+)").find(href)?.groupValues?.get(1)?.let {
                            try {
                                URLDecoder.decode(it, "UTF-8")
                            } catch (_: Exception) {
                                it
                            }
                        } ?: href
                        out.append("${idx + 1}. $title\n   $decoded\n")
                        snippets.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let { out.append("   $it\n") }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val text = out.toString().trim()
        if (text.isEmpty()) {
            return ToolResult(false, "No web results came back for '$q' — the network may be blocking search. Try fetch_webpage on a specific URL.")
        }
        return ToolResult(true, text.take(2400))
    }

    private fun fetchWebpage(url: String): ToolResult {
        var u = url.trim()
        if (u.isEmpty()) return ToolResult(false, "No URL was given.")
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) u = "https://$u"
        return try {
            val html = httpGet(u, 600_000)
            val title = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)?.let { htmlToText(it).replace(Regex("\\s+"), " ").trim() }.orEmpty()
            var text = html.replace(Regex("(?is)<(script|style|noscript|svg|head)[^>]*>.*?</\\1>"), " ")
            text = text.replace(Regex("(?s)<[^>]+>"), " ")
            text = htmlToText(text).replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) return ToolResult(false, "The page at $u had no readable text.")
            val header = if (title.isNotBlank()) "Title: $title\nURL: $u\n\n" else "URL: $u\n\n"
            ToolResult(true, (header + text).take(4800))
        } catch (e: Exception) {
            ToolResult(false, "Could not fetch $u: ${e.message ?: "network error"}.")
        }
    }

    private fun weatherDescription(code: Int): String = when (code) {
        0 -> "clear sky"
        1 -> "mainly clear"
        2 -> "partly cloudy"
        3 -> "overcast"
        45, 48 -> "fog"
        51, 53, 55 -> "drizzle"
        56, 57 -> "freezing drizzle"
        61, 63, 65 -> "rain"
        66, 67 -> "freezing rain"
        71, 73, 75 -> "snowfall"
        77 -> "snow grains"
        80, 81, 82 -> "rain showers"
        85, 86 -> "snow showers"
        95 -> "thunderstorm"
        96, 99 -> "thunderstorm with hail"
        else -> "unsettled skies"
    }

    private fun getWeather(city: String): ToolResult {
        val c = city.trim()
        if (c.isEmpty()) return ToolResult(false, "Ask the Boss which city to check — location access is not used.")
        return try {
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${encode(c)}&count=1&language=en&format=json"
            val geo = JSONObject(httpGet(geoUrl))
            val place = geo.optJSONArray("results")?.optJSONObject(0)
                ?: return ToolResult(false, "I could not locate a city named '$c'. Ask the Boss for a nearby larger city.")
            val name = place.optString("name")
            val country = place.optString("country")
            val lat = place.optDouble("latitude")
            val lon = place.optDouble("longitude")

            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                "&daily=temperature_2m_max,temperature_2m_min,weather_code&timezone=auto&forecast_days=3"
            val wx = JSONObject(httpGet(url))
            val cur = wx.optJSONObject("current") ?: return ToolResult(false, "Open-Meteo returned no current conditions for $name.")
            val temp = cur.optDouble("temperature_2m")
            val feels = cur.optDouble("apparent_temperature")
            val humidity = cur.optInt("relative_humidity_2m")
            val wind = cur.optDouble("wind_speed_10m")
            val code = cur.optInt("weather_code")
            val desc = weatherDescription(code)

            val daily = wx.optJSONObject("daily")
            val days = daily?.optJSONArray("time")
            val maxT = daily?.optJSONArray("temperature_2m_max")
            val minT = daily?.optJSONArray("temperature_2m_min")
            val dayCodes = daily?.optJSONArray("weather_code")

            val sb = StringBuilder()
            sb.append("$name${if (country.isNotBlank()) ", $country" else ""}: ${temp}°C (feels like ${feels}°C), $desc, humidity $humidity%, wind $wind km/h.")
            if (days != null && maxT != null && minT != null) {
                val n = minOf(minOf(days.length(), maxT.length()), minT.length(), 3)
                for (i in 0 until n) {
                    val label = if (i == 0) "Today" else days.optString(i)
                    val dc = if (dayCodes != null && i < dayCodes.length()) weatherDescription(dayCodes.optInt(i)) else ""
                    sb.append("\n$label: ${minT.optDouble(i)}°C to ${maxT.optDouble(i)}°C${if (dc.isNotBlank()) ", $dc" else ""}.")
                }
            }
            ToolResult(true, sb.toString().take(1500))
        } catch (e: Exception) {
            ToolResult(false, "Weather lookup failed: ${e.message ?: "network error"}.")
        }
    }
}
