package ai.enternalrev.ultron.ai

import ai.enternalrev.ultron.data.AgentBus
import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.ToolEvent
import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OpenAI-compatible client (works with FreeLLMAPI, OpenAI, OpenRouter, Groq,
 * Ollama and most /v1 gateways). Supports streaming text and function calling.
 */
class OpenAiClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private data class ToolCall(val id: String, val name: String, val arguments: String)

    private data class RoundOutcome(
        val content: String,
        val calls: List<ToolCall>,
        val cancelled: Boolean = false,
    )

    fun runTurn(
        apiKey: String,
        baseUrl: String,
        model: String,
        settings: Settings,
        systemPrompt: String,
        history: List<ChatMessage>,
        userText: String,
        declarations: JSONArray,
        executor: (String, JSONObject) -> ToolResult,
        isCancelled: () -> Boolean,
        onDelta: (String) -> Unit,
        onTool: (ToolEvent) -> Unit,
        onMode: (String) -> Unit,
        modeFor: (String) -> String,
    ): LlmTurnResult {
        val url = chatUrl(baseUrl)
        val m = model.trim().removePrefix("models/").ifBlank {
            throw IOException("No model is set for this provider. Open CONFIG → UPLINK and choose or fetch a model.")
        }
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        history.forEach { msg ->
            if (msg.role != "user" && msg.role != "model") return@forEach
            if (msg.text.isBlank()) return@forEach
            messages.put(
                JSONObject()
                    .put("role", if (msg.role == "model") "assistant" else "user")
                    .put("content", msg.text),
            )
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))

        val tools = toOpenAiTools(declarations)
        val text = StringBuilder()
        val events = mutableListOf<ToolEvent>()
        val pendingImages = mutableListOf<ByteArray>()
        var useTools = tools.length() > 0
        var rounds = 0
        var callCounter = 0

        while (rounds < MAX_ROUNDS) {
            if (isCancelled()) return LlmTurnResult(text.toString().trim(), events, cancelled = true)
            rounds++

            val outcome: RoundOutcome
            while (true) {
                val body = JSONObject()
                    .put("model", m)
                    .put("messages", messages)
                    .put("stream", true)
                    .put("temperature", settings.temperature.toDouble())
                    .put("max_tokens", if (settings.fastMode) 1024 else 2048)
                if (useTools) {
                    body.put("tools", tools)
                    body.put("tool_choice", "auto")
                }
                val request = Request.Builder()
                    .url(url)
                    .header("Content-Type", "application/json")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                    .post(body.toString().toRequestBody(jsonType))
                    .build()
                val resp = http.newCall(request).execute()
                if (!resp.isSuccessful) {
                    val raw = resp.use { it.body?.string().orEmpty() }
                    if (useTools && resp.code == 400 && looksLikeToolRejection(raw)) {
                        // Some free gateways reject the tools field; retry the round without tools.
                        useTools = false
                        continue
                    }
                    throw httpError(resp.code, raw)
                }
                outcome = resp.use { parseResponse(it, text, onDelta, isCancelled) }
                break
            }
            if (outcome.cancelled) return LlmTurnResult(text.toString().trim(), events, cancelled = true)

            if (outcome.calls.isEmpty()) {
                if (outcome.content.isBlank() && text.isEmpty() && events.isEmpty()) {
                    throw IOException("The provider returned an empty response. Try again, Boss.")
                }
                break
            }

            val assistant = JSONObject().put("role", "assistant")
            if (outcome.content.isNotBlank()) {
                assistant.put("content", outcome.content)
            } else {
                assistant.put("content", JSONObject.NULL)
            }
            val callArray = JSONArray()
            val normalizedCalls = outcome.calls.map { c ->
                val id = c.id.ifBlank { "call_${++callCounter}" }
                ToolCall(id, c.name, c.arguments.ifBlank { "{}" })
            }
            normalizedCalls.forEach { c ->
                callArray.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("type", "function")
                        .put("function", JSONObject().put("name", c.name).put("arguments", c.arguments)),
                )
            }
            assistant.put("tool_calls", callArray)
            messages.put(assistant)

            for (c in normalizedCalls) {
                if (isCancelled()) return LlmTurnResult(text.toString().trim(), events, cancelled = true)
                val args = try {
                    JSONObject(c.arguments)
                } catch (_: Exception) {
                    JSONObject()
                }
                onMode(modeFor(c.name))
                val result = try {
                    executor(c.name, args)
                } catch (e: Exception) {
                    ToolResult(false, "Tool failed: ${e.message ?: e.javaClass.simpleName}.")
                }
                val event = ToolEvent(c.name, result.summary, result.ok, AgentBus.labelFor(c.name, args))
                events.add(event)
                onTool(event)
                result.imageJpeg?.let { pendingImages.add(it) }
                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", c.id)
                        .put("content", result.response().toString()),
                )
            }
            if (pendingImages.isNotEmpty()) {
                val parts = JSONArray()
                parts.put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", "Screen frame captured from the Boss's phone at the moment see_screen ran. Base your answer on what is actually visible in the image."),
                )
                pendingImages.forEach { bytes ->
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    parts.put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")),
                    )
                }
                messages.put(JSONObject().put("role", "user").put("content", parts))
                pendingImages.clear()
            }
        }

        return LlmTurnResult(text.toString().trim(), events)
    }

    private fun parseResponse(
        resp: Response,
        fullText: StringBuilder,
        onDelta: (String) -> Unit,
        isCancelled: () -> Boolean,
    ): RoundOutcome {
        val source = resp.body?.source() ?: throw IOException("Empty response from provider.")
        val raw = StringBuilder()
        val roundText = StringBuilder()
        val calls = LinkedHashMap<Int, MutableCall>()
        var sawSse = false

        while (true) {
            if (isCancelled()) return RoundOutcome(roundText.toString(), emptyList(), cancelled = true)
            val line = source.readUtf8Line() ?: break
            raw.append(line).append('\n')
            val trimmed = line.trim()
            if (trimmed.startsWith("data:")) {
                sawSse = true
                val data = trimmed.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val chunk = try {
                    JSONObject(data)
                } catch (_: Exception) {
                    continue
                }
                chunk.optJSONObject("error")?.let {
                    throw IOException(it.optString("message", "Provider stream error."))
                }
                val choices = chunk.optJSONArray("choices") ?: continue
                if (choices.length() == 0) continue
                val choice = choices.optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta") ?: choice.optJSONObject("message")
                if (delta != null) {
                    val piece = extractContent(delta)
                    if (piece.isNotEmpty()) {
                        roundText.append(piece)
                        fullText.append(piece)
                        onDelta(piece)
                    }
                    collectToolCalls(delta.optJSONArray("tool_calls"), calls)
                }
            }
        }

        if (!sawSse) {
            val body = raw.toString().trim()
            if (body.isNotEmpty()) {
                val json = try {
                    JSONObject(body)
                } catch (_: Exception) {
                    throw IOException("The provider returned an unreadable response. Check the base URL.")
                }
                json.optJSONObject("error")?.let {
                    throw IOException(it.optString("message", "Provider error."))
                }
                val choices = json.optJSONArray("choices")
                val choice = if (choices != null && choices.length() > 0) choices.optJSONObject(0) else null
                val message = choice?.optJSONObject("message")
                if (message != null) {
                    val piece = extractContent(message)
                    if (piece.isNotEmpty()) {
                        roundText.append(piece)
                        fullText.append(piece)
                        onDelta(piece)
                    }
                    collectToolCalls(message.optJSONArray("tool_calls"), calls)
                } else if (json.has("error")) {
                    throw IOException(json.opt("error").toString())
                }
            }
        }

        val finished = calls.entries.sortedBy { it.key }.mapNotNull { (_, c) ->
            if (c.name.isBlank()) null else ToolCall(c.id, c.name, c.args.toString())
        }
        return RoundOutcome(roundText.toString(), finished)
    }

    private class MutableCall(
        var id: String = "",
        var name: String = "",
        val args: StringBuilder = StringBuilder(),
    )

    private fun collectToolCalls(array: JSONArray?, into: MutableMap<Int, MutableCall>) {
        if (array == null) return
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val index = o.optInt("index", i)
            val acc = into.getOrPut(index) { MutableCall() }
            val id = o.optString("id")
            if (id.isNotBlank()) acc.id = id
            val fn = o.optJSONObject("function") ?: continue
            val name = fn.optString("name")
            if (name.isNotBlank()) acc.name = name
            val args = fn.opt("arguments")
            when (args) {
                is String -> acc.args.append(args)
                is JSONObject -> acc.args.append(args.toString())
                else -> {}
            }
        }
    }

    private fun extractContent(obj: JSONObject): String {
        val content = obj.opt("content") ?: return ""
        return when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    val t = part.optString("text")
                    if (t.isNotEmpty()) append(t)
                }
            }
            else -> ""
        }
    }

    fun testKey(apiKey: String, baseUrl: String, model: String): String {
        val url = chatUrl(baseUrl)
        val m = model.trim().removePrefix("models/").ifBlank {
            throw IOException("No model is set for this provider.")
        }
        val body = JSONObject()
            .put("model", m)
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", "Reply with OK.")),
            )
            .put("stream", false)
            .put("temperature", 0.0)
            .put("max_tokens", 8)
        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
            .post(body.toString().toRequestBody(jsonType))
            .build()
        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw httpError(resp.code, raw)
            val json = try {
                JSONObject(raw)
            } catch (_: Exception) {
                throw IOException("The provider returned an unreadable response. Check the base URL.")
            }
            json.optJSONObject("error")?.let {
                throw IOException(it.optString("message", "Provider error."))
            }
            val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val content = if (message != null) extractContent(message) else ""
            return content.ifBlank { "OK" }
        }
    }

    fun listModels(apiKey: String, baseUrl: String): List<String> {
        val url = modelsUrl(baseUrl)
        val request = Request.Builder()
            .url(url)
            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
            .get()
            .build()
        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw httpError(resp.code, raw)
            val names = mutableListOf<String>()
            try {
                val trimmed = raw.trim()
                if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        when (val item = arr.opt(i)) {
                            is String -> if (item.isNotBlank()) names.add(item)
                            is JSONObject -> {
                                val id = item.optString("id").ifBlank { item.optString("name") }
                                if (id.isNotBlank()) names.add(id)
                            }
                        }
                    }
                } else {
                    val json = JSONObject(trimmed)
                    json.optJSONObject("error")?.let {
                        throw IOException(it.optString("message", "Provider error."))
                    }
                    val arr = json.optJSONArray("data") ?: json.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id").ifBlank { o.optString("name") }
                        if (id.isNotBlank()) names.add(id.removePrefix("models/"))
                    }
                }
            } catch (e: IOException) {
                throw e
            } catch (_: Exception) {
                throw IOException("Could not read the model list from this provider.")
            }
            val distinct = names.distinct().sorted()
            if (distinct.isEmpty()) throw IOException("This provider returned no models.")
            return distinct
        }
    }

    private fun httpError(code: Int, raw: String): IOException {
        val message = try {
            val json = JSONObject(raw)
            when (val err = json.opt("error")) {
                is JSONObject -> err.optString("message", raw)
                is String -> err
                else -> json.optString("message", raw)
            }
        } catch (_: Exception) {
            raw
        }
        val lower = raw.lowercase()
        val modelIssue = code == 404 ||
            (lower.contains("model") && (lower.contains("not found") || lower.contains("does not exist") ||
                lower.contains("no longer available") || lower.contains("not supported") ||
                lower.contains("unknown model") || lower.contains("invalid model")))
        val hint = when {
            modelIssue -> " (model unavailable — check the model id or fetch the provider's model list)"
            code == 401 || code == 403 || lower.contains("invalid api key") || lower.contains("invalid_api_key") ->
                " (the API key was rejected or invalid)"
            code == 429 -> " (rate limit or quota reached — wait a moment)"
            code == 400 -> " (check the model id, base URL and request parameters)"
            code == 503 -> " (provider busy — try again)"
            else -> ""
        }
        return IOException("HTTP $code: ${message.take(300)}$hint")
    }

    private fun looksLikeToolRejection(raw: String): Boolean {
        val lower = raw.lowercase()
        val mentions = lower.contains("tool") || lower.contains("function")
        val rejected = lower.contains("not support") || lower.contains("unsupported") ||
            lower.contains("unknown") || lower.contains("not allowed") || lower.contains("invalid")
        return mentions && rejected
    }

    private fun toOpenAiTools(declarations: JSONArray): JSONArray {
        val tools = JSONArray()
        for (i in 0 until declarations.length()) {
            val decl = declarations.optJSONObject(i) ?: continue
            val fn = JSONObject()
                .put("name", decl.optString("name"))
                .put("description", decl.optString("description"))
                .put("parameters", convertSchema(decl.optJSONObject("parameters")))
            tools.put(JSONObject().put("type", "function").put("function", fn))
        }
        return tools
    }

    private fun convertSchema(schema: JSONObject?): JSONObject {
        if (schema == null) return JSONObject().put("type", "object").put("properties", JSONObject())
        val out = JSONObject()
        val type = schema.optString("type").lowercase()
        out.put("type", if (type.isBlank()) "object" else type)
        val desc = schema.optString("description")
        if (desc.isNotBlank()) out.put("description", desc)
        val enum = schema.optJSONArray("enum")
        if (enum != null) out.put("enum", enum)
        val props = schema.optJSONObject("properties")
        if (props != null) {
            val newProps = JSONObject()
            val keys = props.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                newProps.put(key, convertSchema(props.optJSONObject(key)))
            }
            out.put("properties", newProps)
        } else if (out.optString("type") == "object") {
            out.put("properties", JSONObject())
        }
        val required = schema.optJSONArray("required")
        if (required != null) out.put("required", required)
        val items = schema.optJSONObject("items")
        if (items != null) out.put("items", convertSchema(items))
        return out
    }

    companion object {
        private const val MAX_ROUNDS = 6

        fun chatUrl(baseUrl: String): String {
            val b = baseUrl.trim().trimEnd('/')
            if (b.isBlank()) throw IOException("No base URL is set for this provider. Open CONFIG → UPLINK and add one.")
            if (b.endsWith("/chat/completions")) return b
            val afterScheme = b.substringAfter("://", b)
            val hasPath = afterScheme.contains('/')
            return if (hasPath) "$b/chat/completions" else "$b/v1/chat/completions"
        }

        fun modelsUrl(baseUrl: String): String {
            var b = baseUrl.trim().trimEnd('/')
            if (b.isBlank()) throw IOException("No base URL is set for this provider.")
            if (b.endsWith("/chat/completions")) b = b.removeSuffix("/chat/completions")
            val afterScheme = b.substringAfter("://", b)
            val hasPath = afterScheme.contains('/')
            return if (hasPath) "$b/models" else "$b/v1/models"
        }
    }
}
