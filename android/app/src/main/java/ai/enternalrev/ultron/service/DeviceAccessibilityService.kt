package ai.enternalrev.ultron.service

import ai.enternalrev.ultron.data.AgentBus
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Optional accessibility service that lets ULTRON actually operate the phone:
 * global navigation, tapping visible text / resource ids, typing, swiping,
 * reading the screen's text, and auto-playing the first YouTube result.
 * Disabled until the Boss enables it in Android's accessibility settings.
 */
class DeviceAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    // ── Instance operations (main thread) ───────────────────────────────────

    private fun globalAction(action: String): Boolean {
        val code = when (action.lowercase(Locale.ROOT)) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "lock" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else -1
            "power" -> GLOBAL_ACTION_POWER_DIALOG
            else -> -1
        }
        if (code < 0) return false
        val ok = performGlobalAction(code)
        if (ok) AgentBus.emitPulse("KEY · ${action.lowercase(Locale.ROOT).replace('_', ' ')}")
        return ok
    }

    private fun collectNodes(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> {
        if (root == null) return emptyList()
        val out = ArrayList<AccessibilityNodeInfo>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && out.size < 700) {
            val n = queue.removeFirst()
            out.add(n)
            val count = try {
                n.childCount
            } catch (_: Exception) {
                0
            }
            for (i in 0 until count) {
                val c = try {
                    n.getChild(i)
                } catch (_: Exception) {
                    null
                }
                if (c != null) queue.add(c)
            }
        }
        return out
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var cur = node
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur.isClickable && cur.isEnabled) return cur
            cur = try {
                cur.parent
            } catch (_: Exception) {
                null
            }
            depth++
        }
        return null
    }

    private fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        val clickable = clickableAncestor(node)
        if (clickable != null) {
            val ok = try {
                clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } catch (_: Exception) {
                false
            }
            if (ok) return true
        }
        return try {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } catch (_: Exception) {
            false
        }
    }

    private fun clickTextInternal(text: String, exact: Boolean, index: Int): Boolean {
        val target = text.trim().lowercase(Locale.ROOT)
        if (target.isEmpty()) return false
        val nodes = collectNodes(rootInActiveWindow).filter { it.isVisibleToUser }
        val matches = nodes.filter { n ->
            val fields = listOfNotNull(
                n.text?.toString()?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
                n.contentDescription?.toString()?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
            )
            if (exact) fields.any { it == target } else fields.any { it.contains(target) }
        }
        val pick = matches.getOrNull(index.coerceAtLeast(0)) ?: return false
        val ok = clickNode(pick)
        if (ok) emitNodeTap("TAP · ${text.take(18)}", pick)
        return ok
    }

    private fun clickIdInternal(id: String, index: Int): Boolean {
        val target = id.trim()
        if (target.isEmpty()) return false
        val nodes = collectNodes(rootInActiveWindow).filter { it.isVisibleToUser }
        val matches = nodes.filter { n ->
            val vid = n.viewIdResourceName ?: return@filter false
            vid == target || vid.endsWith(":id/$target")
        }
        val pick = matches.getOrNull(index.coerceAtLeast(0)) ?: return false
        val ok = clickNode(pick)
        if (ok) emitNodeTap("TAP · ${id.take(18)}", pick)
        return ok
    }

    private fun setTextInternal(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = collectNodes(root)
        val focused = try {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        } catch (_: Exception) {
            null
        }
        val editable = focused?.takeIf { it.isEditable }
            ?: nodes.firstOrNull { it.isEditable && it.isVisibleToUser && it.isFocused }
            ?: nodes.firstOrNull { it.isEditable && it.isVisibleToUser }
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return try {
            editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (_: Exception) {
            false
        }
    }

    private fun gesture(path: Path, durationMs: Long): Boolean {
        return try {
            val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(30L, 3000L))
            val gd = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gd, null, null)
        } catch (_: Exception) {
            false
        }
    }

    private fun tapInternal(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val ok = gesture(path, 60L)
        if (ok) AgentBus.emitTap("TAP", x, y)
        return ok
    }

    private fun swipeInternal(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val ok = gesture(path, durationMs)
        if (ok) AgentBus.emitSwipe("SWIPE", x1, y1, x2, y2)
        return ok
    }

    private fun emitNodeTap(label: String, node: AccessibilityNodeInfo?) {
        try {
            val rect = android.graphics.Rect()
            node?.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                AgentBus.emitTap(label, rect.exactCenterX(), rect.exactCenterY())
            } else {
                AgentBus.emitPulse(label)
            }
        } catch (_: Exception) {
            AgentBus.emitPulse(label)
        }
    }

    /** Clicks the first visible node matching any label (text/contentDescription) or view id. */
    private fun clickMatching(labels: List<String>, ids: List<String>): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = collectNodes(root).filter { it.isVisibleToUser }
        val lowered = labels.map { it.lowercase(Locale.ROOT) }
        val pick = nodes.firstOrNull { n ->
            val vid = n.viewIdResourceName ?: ""
            val idMatch = ids.any { vid == it || vid.endsWith(":id/$it") }
            val t = n.text?.toString()?.lowercase(Locale.ROOT).orEmpty()
            val d = n.contentDescription?.toString()?.lowercase(Locale.ROOT).orEmpty()
            idMatch || lowered.any { l -> t.contains(l) || d.contains(l) }
        } ?: return false
        val ok = clickNode(pick)
        if (ok) emitNodeTap("TAP · ${labels.firstOrNull().orEmpty().take(18)}", pick)
        return ok
    }

    private fun dumpScreenText(): String {
        val root = rootInActiveWindow ?: return ""
        val nodes = collectNodes(root)
        val seen = LinkedHashSet<String>()
        for (n in nodes) {
            if (!n.isVisibleToUser) continue
            val t = n.text?.toString()?.trim().orEmpty()
            val d = n.contentDescription?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) seen.add(t)
            if (d.isNotEmpty() && d != t) seen.add("[$d]")
            if (seen.size >= 160) break
        }
        return seen.joinToString("\n").take(6500)
    }

    private fun clickFirstVideoResult(): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = collectNodes(root).filter { it.isVisibleToUser }
        val ids = listOf("thumbnail", "video_title", "compact_video_view", "video_renderer", "item_video")
        val byId = nodes.firstOrNull { n ->
            val vid = n.viewIdResourceName ?: ""
            vid.startsWith("com.google.android.youtube:id/") &&
                ids.any { vid.endsWith(":id/$it") } &&
                clickableAncestor(n) != null
        }
        val target = byId ?: nodes.firstOrNull { n ->
            val d = (n.contentDescription?.toString() ?: "").lowercase(Locale.ROOT)
            d.contains("video") && clickableAncestor(n) != null
        }
        val ok = clickNode(target)
        if (ok) emitNodeTap("PLAY RESULT", target)
        return ok
    }

    companion object {
        @Volatile
        private var instance: DeviceAccessibilityService? = null

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            return try {
                val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
                @Suppress("DEPRECATION")
                val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                enabled.any { info ->
                    val si = info.resolveInfo?.serviceInfo
                    si != null && si.packageName == context.packageName &&
                        si.name.endsWith("DeviceAccessibilityService")
                }
            } catch (_: Exception) {
                false
            }
        }

        private fun <T> runOnService(timeoutMs: Long = 1800L, block: (DeviceAccessibilityService) -> T): T? {
            val svc = instance ?: return null
            if (Looper.myLooper() == Looper.getMainLooper()) {
                return try {
                    block(svc)
                } catch (_: Exception) {
                    null
                }
            }
            var result: T? = null
            val latch = CountDownLatch(1)
            Handler(Looper.getMainLooper()).post {
                try {
                    result = block(svc)
                } catch (_: Exception) {
                } finally {
                    latch.countDown()
                }
            }
            return try {
                if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) result else null
            } catch (_: InterruptedException) {
                null
            }
        }

        fun performGlobal(context: Context, action: String): Boolean =
            runOnService { it.globalAction(action) } ?: false

        fun clickText(context: Context, text: String, exact: Boolean = false, index: Int = 0): Boolean =
            runOnService { it.clickTextInternal(text, exact, index) } ?: false

        fun clickId(context: Context, id: String, index: Int = 0): Boolean =
            runOnService { it.clickIdInternal(id, index) } ?: false

        fun setText(context: Context, text: String): Boolean =
            runOnService { it.setTextInternal(text) } ?: false

        fun tap(context: Context, x: Float, y: Float): Boolean =
            runOnService { it.tapInternal(x, y) } ?: false

        fun swipe(context: Context, x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 300L): Boolean =
            runOnService { it.swipeInternal(x1, y1, x2, y2, durationMs) } ?: false

        fun readScreenText(context: Context): String =
            runOnService { it.dumpScreenText() } ?: ""

        /** Alias used by the YouTube automation pipeline. */
        fun triggerYouTubeAutoPlay(delayMs: Long = 2600L) = schedulePlayFirstResult(delayMs)

        fun youtubeSubscribe(context: Context): Boolean =
            runOnService { it.clickMatching(listOf("subscribe", "subscribed"), listOf("subscribe_button", "subscribe")) } ?: false

        fun youtubeFullscreen(context: Context): Boolean =
            runOnService { it.clickMatching(listOf("fullscreen", "full screen"), listOf("fullscreen_button", "fullscreen")) } ?: false

        fun youtubeSkipAd(context: Context): Boolean =
            runOnService { it.clickMatching(listOf("skip ad", "skip ads", "skip"), listOf("skip_ad_button", "skip_button", "ad_skip")) } ?: false

        fun youtubeLike(context: Context): Boolean =
            runOnService { it.clickMatching(listOf("like this video", "like"), listOf("like_button", "like")) } ?: false

        fun youtubeSearchInApp(context: Context, query: String): Boolean =
            runOnService { svc ->
                if (!svc.clickMatching(listOf("search", "search youtube"), listOf("search_button", "search"))) return@runOnService false
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try {
                        svc.setTextInternal(query)
                        svc.clickMatching(listOf("search", "go"), listOf("search_button", "search"))
                    } catch (_: Exception) {
                    }
                }, 450L)
                true
            } ?: false

        /** Taps the WhatsApp send button if the chat screen is open. */
        fun sendWhatsApp(context: Context): Boolean =
            runOnService { it.clickMatching(listOf("send"), listOf("send", "send_button")) } ?: false

        /** Retries tapping the WhatsApp send button while the chat screen settles. */
        fun scheduleWhatsAppSend(delayMs: Long = 2400L) {
            val handler = Handler(Looper.getMainLooper())
            var attempts = 0
            val maxAttempts = 6
            val runnable = object : Runnable {
                override fun run() {
                    val svc = instance ?: return
                    val ok = try {
                        svc.clickMatching(listOf("send"), listOf("send", "send_button"))
                    } catch (_: Exception) {
                        false
                    }
                    if (!ok && attempts < maxAttempts) {
                        attempts++
                        handler.postDelayed(this, 700L)
                    }
                }
            }
            handler.postDelayed(runnable, delayMs.coerceAtLeast(600L))
        }

        /** After opening YouTube search, tap the first video result once results render. */
        fun schedulePlayFirstResult(delayMs: Long = 2600L) {
            val handler = Handler(Looper.getMainLooper())
            var attempts = 0
            val maxAttempts = 6
            val runnable = object : Runnable {
                override fun run() {
                    val svc = instance ?: return
                    val ok = try {
                        svc.clickFirstVideoResult()
                    } catch (_: Exception) {
                        false
                    }
                    if (!ok && attempts < maxAttempts) {
                        attempts++
                        handler.postDelayed(this, 650L)
                    }
                }
            }
            handler.postDelayed(runnable, delayMs.coerceAtLeast(500L))
        }
    }
}
