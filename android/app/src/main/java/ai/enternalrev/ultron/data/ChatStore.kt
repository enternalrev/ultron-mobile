package ai.enternalrev.ultron.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Persists the transmission log as JSON in SharedPreferences (capped at [MAX_MESSAGES]). */
class ChatStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("chat_history", Context.MODE_PRIVATE)

    fun load(): List<ChatMessage> {
        val raw = prefs.getString("messages", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val toolsArr = o.optJSONArray("tools")
                val tools = if (toolsArr == null) emptyList() else (0 until toolsArr.length()).mapNotNull { j ->
                    val t = toolsArr.optJSONObject(j) ?: return@mapNotNull null
                    ToolEvent(
                        name = t.optString("name"),
                        summary = t.optString("summary"),
                        ok = t.optBoolean("ok", true),
                    )
                }
                ChatMessage(
                    id = o.optLong("id"),
                    role = o.optString("role", "model"),
                    text = o.optString("text", ""),
                    tools = tools,
                    time = o.optLong("time", System.currentTimeMillis()),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(messages: List<ChatMessage>) {
        try {
            val trimmed = if (messages.size > MAX_MESSAGES) messages.takeLast(MAX_MESSAGES) else messages
            val arr = JSONArray()
            trimmed.forEach { m ->
                val o = JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("text", m.text)
                    .put("time", m.time)
                val toolsArr = JSONArray()
                m.tools.forEach { t ->
                    toolsArr.put(
                        JSONObject()
                            .put("name", t.name)
                            .put("summary", t.summary)
                            .put("ok", t.ok),
                    )
                }
                o.put("tools", toolsArr)
                arr.put(o)
            }
            prefs.edit().putString("messages", arr.toString()).apply()
        } catch (_: Exception) {
            // History is best-effort; never crash on a bad write.
        }
    }

    fun clear() {
        prefs.edit().remove("messages").apply()
    }

    companion object {
        const val MAX_MESSAGES = 120
    }
}
