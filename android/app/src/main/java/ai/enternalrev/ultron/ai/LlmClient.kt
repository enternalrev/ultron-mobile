package ai.enternalrev.ultron.ai

import ai.enternalrev.ultron.data.ChatMessage
import ai.enternalrev.ultron.data.CustomProvider
import ai.enternalrev.ultron.data.PROVIDER_GEMINI
import ai.enternalrev.ultron.data.Settings
import ai.enternalrev.ultron.data.ToolEvent
import org.json.JSONArray
import org.json.JSONObject

data class LlmTurnResult(
    val text: String,
    val toolEvents: List<ToolEvent>,
    val cancelled: Boolean = false,
)

/** The active provider after resolving settings. */
data class ResolvedProvider(
    val id: String,
    val name: String,
    /** "gemini" or "openai" protocol family. */
    val protocol: String,
    val baseUrl: String,
    val model: String,
    val builtIn: Boolean,
    val models: List<String> = emptyList(),
)

/** Routes turns, key tests and model listings to Gemini or an OpenAI-compatible provider. */
class LlmClient {
    private val gemini = GeminiClient()
    private val openai = OpenAiClient()

    fun resolve(settings: Settings): ResolvedProvider {
        if (settings.activeProviderId != PROVIDER_GEMINI) {
            val p = settings.customProviders.firstOrNull { it.id == settings.activeProviderId }
            if (p != null) {
                return ResolvedProvider(
                    id = p.id,
                    name = p.name,
                    protocol = p.protocol,
                    baseUrl = p.baseUrl,
                    model = p.model,
                    builtIn = false,
                    models = p.models,
                )
            }
        }
        return ResolvedProvider(
            id = PROVIDER_GEMINI,
            name = "Google Gemini",
            protocol = "gemini",
            baseUrl = GeminiClient.DEFAULT_BASE,
            model = settings.model,
            builtIn = true,
        )
    }

    fun runTurn(
        apiKey: String,
        provider: ResolvedProvider,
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
        return if (provider.protocol == "gemini") {
            gemini.runTurn(
                apiKey = apiKey,
                settings = settings.copy(model = provider.model),
                systemPrompt = systemPrompt,
                history = history,
                userText = userText,
                declarations = declarations,
                executor = executor,
                isCancelled = isCancelled,
                onDelta = onDelta,
                onTool = onTool,
                onMode = onMode,
                modeFor = modeFor,
                baseUrl = provider.baseUrl,
            )
        } else {
            openai.runTurn(
                apiKey = apiKey,
                baseUrl = provider.baseUrl,
                model = provider.model,
                settings = settings,
                systemPrompt = systemPrompt,
                history = history,
                userText = userText,
                declarations = declarations,
                executor = executor,
                isCancelled = isCancelled,
                onDelta = onDelta,
                onTool = onTool,
                onMode = onMode,
                modeFor = modeFor,
            )
        }
    }

    fun test(apiKey: String, provider: ResolvedProvider): String {
        return if (provider.protocol == "gemini") {
            gemini.testKey(apiKey, provider.model, provider.baseUrl)
        } else {
            openai.testKey(apiKey, provider.baseUrl, provider.model)
        }
    }

    fun listModels(apiKey: String, protocol: String, baseUrl: String): List<String> {
        return if (protocol == "gemini") {
            gemini.listModels(apiKey, baseUrl)
        } else {
            openai.listModels(apiKey, baseUrl)
        }
    }

    companion object {
        const val KEY_GEMINI = "gemini_api_key"

        fun keyName(providerId: String): String =
            if (providerId == PROVIDER_GEMINI) KEY_GEMINI else "provider_key_$providerId"

        fun resolveForSettings(settings: Settings): ResolvedProvider {
            if (settings.activeProviderId != PROVIDER_GEMINI) {
                val p = settings.customProviders.firstOrNull { it.id == settings.activeProviderId }
                if (p != null) {
                    return ResolvedProvider(p.id, p.name, p.protocol, p.baseUrl, p.model, false, p.models)
                }
            }
            return ResolvedProvider(
                id = PROVIDER_GEMINI,
                name = "Google Gemini",
                protocol = "gemini",
                baseUrl = GeminiClient.DEFAULT_BASE,
                model = settings.model,
                builtIn = true,
            )
        }
    }
}
