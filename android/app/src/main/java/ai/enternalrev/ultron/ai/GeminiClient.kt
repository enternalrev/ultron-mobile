package ai.enternalrev.ultron.ai

import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.ToolEvent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Gemini REST client with streaming text and a local function-calling loop.
 *
 * A "turn" may span several model round-trips: the model requests tools, the
 * tools execute on-device, their responses are fed back, and the loop repeats
 * until the model delivers its final answer (or [MAX_ROUNDS] is reached).
 */
class GeminiClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class TurnResult(
        val text: String,
        val toolEvents: List<ToolEvent>,
        val cancelled: Boolean = false,
    )

    fun runTurn(
        apiKey: String,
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
    ): TurnResult {
        if (apiKey.isBlank()) {
            throw IOException("No Gemini API key is set. Open CONFIG → UPLINK and paste a key from aistudio.google.com/apikey.")
        }
        val model = settings.model.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        val contents = JSONArray()
        history.forEach { m ->
            if (m.role != "user" && m.role != "model") return@forEach
            if (m.text.isBlank()) return@forEach
            contents.put(
                content(
                    if (m.role == "model") "model" else "user",
                    JSONArray().put(JSONObject().put("text", m.text)),
                ),
            )
        }
        contents.put(content("user", JSONArray().put(JSONObject().put("text", userText))))

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
        val text = StringBuilder()
        val events = mutableListOf<ToolEvent>()
        var rounds = 0

        while (rounds < MAX_ROUNDS) {
            if (isCancelled()) return TurnResult(text.toString().trim(), events, cancelled = true)
            rounds++

            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))),
                )
                .put("contents", contents)
                .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", settings.temperature.toDouble())
                        .put("maxOutputTokens", 2048),
                )

            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .post(body.toString().toRequestBody(jsonType))
                .build()

            val modelParts = JSONArray()
            val calls = mutableListOf<Pair<String, JSONObject>>()
            var emittedThisRound = false

            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw httpError(resp.code, resp.body?.string().orEmpty())
                val source = resp.body?.source() ?: throw IOException("Empty response from Gemini.")
                while (true) {
                    if (isCancelled()) return TurnResult(text.toString().trim(), events, cancelled = true)
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data.isEmpty() || data == "[DONE]") continue
                    val chunk = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }
                    val blockReason = chunk.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
                    if (blockReason.isNotBlank()) throw IOException("Gemini blocked the prompt ($blockReason).")
                    val candidates = chunk.optJSONArray("candidates") ?: continue
                    if (candidates.length() == 0) continue
                    val parts = candidates.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts") ?: continue
                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        val fc = part.optJSONObject("functionCall")
                        if (fc != null) {
                            val name = fc.optString("name")
                            if (name.isNotBlank()) {
                                val args = fc.optJSONObject("args") ?: JSONObject()
                                calls.add(name to args)
                                // Echo the raw part back, preserving thoughtSignature when present.
                                val echoed = JSONObject(part.toString())
                                echoed.remove("text")
                                modelParts.put(echoed)
                            }
                        } else if (!part.optBoolean("thought", false)) {
                            val piece = part.optString("text", "")
                            if (piece.isNotEmpty()) {
                                text.append(piece)
                                emittedThisRound = true
                                onDelta(piece)
                            }
                        }
                    }
                }
            }

            if (calls.isEmpty()) {
                if (!emittedThisRound && text.isEmpty() && events.isEmpty()) {
                    throw IOException("Gemini returned an empty response. Try again, Boss.")
                }
                break
            }

            // Feed the function calls back, execute them locally, then continue the loop.
            contents.put(content("model", modelParts))
            val responseParts = JSONArray()
            for ((name, args) in calls) {
                if (isCancelled()) return TurnResult(text.toString().trim(), events, cancelled = true)
                onMode(modeFor(name))
                val result = try {
                    executor(name, args)
                } catch (e: Exception) {
                    ToolResult(false, "Tool failed: ${e.message ?: e.javaClass.simpleName}.")
                }
                val event = ToolEvent(name, result.summary, result.ok)
                events.add(event)
                onTool(event)
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", name)
                            .put("response", result.response()),
                    ),
                )
            }
            contents.put(content("user", responseParts))
        }

        return TurnResult(text.toString().trim(), events)
    }

    /**
     * Validates a key and model with one tiny non-streaming request.
     * Returns the model's reply on success and throws a readable error otherwise.
     */
    fun testKey(apiKey: String, model: String): String {
        if (apiKey.isBlank()) throw IOException("No API key was provided.")
        val m = model.trim().removePrefix("models/").ifBlank { "gemini-2.5-flash" }
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(content("user", JSONArray().put(JSONObject().put("text", "Reply with OK.")))),
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 8).put("temperature", 0.0))
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent")
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw httpError(resp.code, raw)
            val text = try {
                JSONObject(raw)
                    .optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                    ?.optString("text").orEmpty()
            } catch (_: Exception) {
                ""
            }
            return text.ifBlank { "OK" }
        }
    }

    private fun content(role: String, parts: JSONArray): JSONObject =
        JSONObject().put("role", role).put("parts", parts)

    private fun httpError(code: Int, raw: String): IOException {
        val message = try {
            val json = JSONObject(raw)
            when (val err = json.opt("error")) {
                is JSONObject -> err.optString("message", raw)
                is String -> err
                else -> raw
            }
        } catch (_: Exception) {
            raw
        }
        val hint = when (code) {
            400 -> " (check the model name and API key)"
            401, 403 -> " (the API key was rejected)"
            404 -> " (model not found — pick another in CONFIG → UPLINK)"
            429 -> " (rate limit or quota reached — wait a moment)"
            503 -> " (Gemini is busy — try again)"
            else -> ""
        }
        return IOException("HTTP $code: ${message.take(300)}$hint")
    }

    companion object {
        private const val MAX_ROUNDS = 6
    }
}
