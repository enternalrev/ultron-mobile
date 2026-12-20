package ai.enternalrev.ultron.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** One step of the live agent task shown by the floating companion overlay. */
data class AgentStep(
    val title: String,
    /** "running" | "done" | "failed" */
    val status: String,
)

/** Live progress of the turn Ultron is executing (goal + tool steps). */
data class AgentTask(
    val id: Long = System.currentTimeMillis(),
    val goal: String,
    val steps: List<AgentStep> = emptyList(),
    /** "working" | "done" | "failed" */
    val status: String = "working",
) {
    val progress: Int
        get() {
            if (steps.isEmpty()) return if (status == "working") 15 else 100
            val finished = steps.count { it.status != "running" }
            val base = (finished.toFloat() / steps.size) * 100f
            val pct = if (status == "working") base * 0.9f + 5f else 100f
            return pct.toInt().coerceIn(5, 100)
        }
}

/**
 * An on-device action Ultron just performed. The floating companion glides to
 * (x, y) — or follows a swipe from (x, y) to (x2, y2) — so it visibly moves
 * whenever Ultron moves the phone.
 */
data class CompanionAction(
    /** "tap" | "swipe" | "pulse" */
    val kind: String,
    val label: String,
    val x: Float? = null,
    val y: Float? = null,
    val x2: Float? = null,
    val y2: Float? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Process-wide event bus linking the tool/accessibility layer with both the
 * in-app companion and the system floating companion overlay.
 */
object AgentBus {
    private val _task = MutableStateFlow<AgentTask?>(null)
    val task: StateFlow<AgentTask?> = _task.asStateFlow()

    private val _actions = MutableSharedFlow<CompanionAction>(extraBufferCapacity = 64)
    val actions: SharedFlow<CompanionAction> = _actions.asSharedFlow()

    @Synchronized
    fun begin(goal: String) {
        val g = goal.trim().replace(Regex("\\s+"), " ").take(90)
        _task.value = AgentTask(goal = g.ifBlank { "Task" }, steps = emptyList(), status = "working")
    }

    @Synchronized
    fun stepStart(title: String) {
        val label = title.trim().take(60)
        if (label.isEmpty()) return
        val cur = _task.value
        if (cur == null) {
            _task.value = AgentTask(goal = label, steps = listOf(AgentStep(label, "running")), status = "working")
            return
        }
        val alreadyRunning = cur.steps.any { it.title == label && it.status == "running" }
        val steps = if (alreadyRunning) cur.steps else cur.steps + AgentStep(label, "running")
        _task.value = cur.copy(steps = steps, status = "working")
    }

    @Synchronized
    fun stepDone(title: String, ok: Boolean) {
        val cur = _task.value ?: return
        val label = title.trim().take(60)
        if (label.isEmpty()) return
        val steps = cur.steps.toMutableList()
        var idx = steps.indexOfFirst { it.title == label && it.status == "running" }
        if (idx < 0) idx = steps.indexOfFirst { it.title == label && it.status != "running" }
        if (idx >= 0) {
            steps[idx] = steps[idx].copy(status = if (ok) "done" else "failed")
        } else {
            steps.add(AgentStep(label, if (ok) "done" else "failed"))
        }
        _task.value = cur.copy(steps = steps)
    }

    @Synchronized
    fun finish(ok: Boolean = true) {
        val cur = _task.value ?: return
        val steps = cur.steps.map {
            if (it.status == "running") it.copy(status = if (ok) "done" else "failed") else it
        }
        _task.value = cur.copy(steps = steps, status = if (ok) "done" else "failed")
    }

    fun clear() {
        _task.value = null
    }

    fun emitAction(action: CompanionAction) {
        _actions.tryEmit(action)
    }

    fun emitTap(label: String, x: Float, y: Float) {
        emitAction(CompanionAction("tap", label, x, y))
    }

    fun emitSwipe(label: String, x1: Float, y1: Float, x2: Float, y2: Float) {
        emitAction(CompanionAction("swipe", label, x1, y1, x2, y2))
    }

    fun emitPulse(label: String) {
        emitAction(CompanionAction("pulse", label))
    }

    /** Compact step title for a tool call, e.g. "play youtube: Tadipar". */
    fun labelFor(tool: String, args: JSONObject): String {
        val detail = when (tool) {
            "play_youtube" -> args.optString("query")
            "youtube_control" -> args.optString("action")
            "device_action" -> {
                val a = args.optString("action")
                val t = args.optString("text")
                if (t.isNotBlank()) "$a $t" else a
            }
            "send_whatsapp", "send_sms" -> args.optString("phone_number")
            "open_app" -> args.optString("app_name")
            "web_search", "get_weather" -> args.optString("query").ifBlank { args.optString("city") }
            "set_torch" -> if (args.optBoolean("on")) "on" else "off"
            "set_timer" -> args.optString("label")
            else -> ""
        }.trim()
        val name = tool.replace('_', ' ')
        return if (detail.isBlank()) name else "$name: ${detail.take(34)}"
    }
}
