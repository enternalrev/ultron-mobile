package ai.enternalrev.ultron.automation

import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.service.DeviceAccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * YouTube voice automation, adapted from the JARVIS tutorial by Tech GPTx
 * (https://github.com/techgptx/Playlist) under TAMCL v1.0:
 * cleans the spoken query, scrapes the top-ranked video id with zero API
 * quota, deep-links straight into playback, and falls back to opening the
 * YouTube search results and tapping the first video via accessibility.
 */
object YouTubeAutomation {
    data class PlayResult(
        val ok: Boolean,
        val message: String,
        val query: String,
        /** "direct" = deep-linked into the video, "accessibility" = results + auto-tap, "search" = results only. */
        val mode: String,
        val videoId: String? = null,
    )

    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    private val http = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    /** Strips command noise: "play Tadipar song on YouTube" -> "Tadipar". */
    fun cleanQuery(rawQuery: String): String {
        var clean = rawQuery.trim()
        val patterns = listOf(
            Regex("""\b(on|in|from|or|and)\s+(youtube|yt)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(youtube|yt)\s+(pe|par|mein|video|song|songs|audio)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(youtube|yt)\b""", RegexOption.IGNORE_CASE),
            Regex("""^\s*(play|open|search|listen\s+to|bajao|chalao|sunao)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(chalao|chala\s+do|karo|kar\s+do|lagao|laga\s+do|sunao|suna\s+do|bajao|baja\s+do|dikhao|dikha\s+do)\b""", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) clean = p.replace(clean, " ")
        clean = clean.replace(Regex("""(?i)\s+(song|songs|video|videos|gana|gane|track)$"""), "")
        val result = clean.replace(Regex("""\s+"""), " ").trim()
        return result.ifBlank { rawQuery.trim() }
    }

    /** Scrapes YouTube's public results page for the best matching video id. */
    fun scrapeTopVideoId(query: String): String? {
        val q = query.trim()
        if (q.isBlank()) return null
        return try {
            val url = "https://www.youtube.com/results?search_query=${Uri.encode(q)}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+1; PREF=tz=UTC")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string() ?: return null
                val words = q.lowercase(Locale.ROOT).split(Regex("\\s+"))
                    .filter { it.length > 1 && it !in setOf("song", "songs", "video", "videos", "gana", "track", "music", "play", "part") }
                val pattern = Regex(""""videoRenderer"\s*:\s*\{"videoId"\s*:\s*"([a-zA-Z0-9_-]{11})".*?"title"\s*:\s*\{"runs"\s*:\s*\[\{"text"\s*:\s*"([^"]+)"""")
                val matches = pattern.findAll(html).take(12).toList()
                var bestId: String? = null
                var bestScore = -1
                for (m in matches) {
                    val vid = m.groupValues[1]
                    val title = m.groupValues[2].lowercase(Locale.ROOT)
                    var score = words.count { title.contains(it) }
                    if (title.contains("1 hour") || title.contains("jukebox") || title.contains("playlist")) score -= 1
                    if (score > bestScore) {
                        bestScore = score
                        bestId = vid
                    }
                }
                if (bestScore > 0 && bestId != null) return bestId
                if (matches.isNotEmpty()) return matches.first().groupValues[1]
                val generic = Regex(""""videoRenderer"\s*:\s*\{[^}]*"videoId"\s*:\s*"([a-zA-Z0-9_-]{11})"""")
                generic.find(html)?.groupValues?.getOrNull(1)
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Opens the exact video in the YouTube app (or browser fallback). */
    fun playVideoId(context: Context, videoId: String): Boolean {
        val attempts = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")).setPackage(YOUTUBE_PACKAGE),
            Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")).setPackage(YOUTUBE_PACKAGE),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$videoId")),
        )
        for (i in attempts) {
            try {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    /** Opens YouTube search results; optionally arms the accessibility auto-tap. */
    fun searchYouTube(context: Context, rawQuery: String, armAutoPlay: Boolean): Boolean {
        val q = cleanQuery(rawQuery)
        val web = "https://www.youtube.com/results?search_query=${Uri.encode(q)}&gl=IN&hl=en"
        var openedInApp = false
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(web))
                    .setPackage(YOUTUBE_PACKAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
            openedInApp = true
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                return false
            }
        }
        if (armAutoPlay && DeviceAccessibilityService.isEnabled(context)) {
            DeviceAccessibilityService.triggerYouTubeAutoPlay()
        }
        return openedInApp
    }

    /** Full "play X on YouTube": scrape + direct play, else search + auto-tap. */
    fun play(context: Context, rawQuery: String): PlayResult {
        val q = cleanQuery(rawQuery)
        if (q.isBlank()) return PlayResult(false, "No song or video name was given.", rawQuery, "none")
        AgentBus.emitPulse("SEARCHING YOUTUBE · ${q.take(22)}")
        val videoId = scrapeTopVideoId(q)
        if (!videoId.isNullOrBlank() && playVideoId(context, videoId)) {
            AgentBus.emitPulse("PLAYING · ${q.take(22)}")
            return PlayResult(
                true,
                "Playing \"$q\" on YouTube now.",
                q,
                "direct",
                videoId,
            )
        }
        val opened = searchYouTube(context, q, armAutoPlay = true)
        if (!opened) {
            return PlayResult(false, "Could not open YouTube or a browser for \"$q\".", q, "none")
        }
        return if (DeviceAccessibilityService.isEnabled(context)) {
            PlayResult(
                true,
                "Opened YouTube results for \"$q\" and tapping the first video to play it.",
                q,
                "accessibility",
            )
        } else {
            PlayResult(
                true,
                "YouTube is open with search results for \"$q\". Enable CONFIG → DEVICE CONTROL → Accessibility and I can tap the first result to play automatically.",
                q,
                "search",
            )
        }
    }
}
