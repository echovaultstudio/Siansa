package app.siansa.net

import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.AiProvider
import app.siansa.data.aiCompletionsUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * One chat completion from the AI service set in Settings › Connections (issue #665: OpenRouter, OpenAI, Anthropic,
 * Google Gemini, Mistral, Groq, Ollama or another with the same API, such as Hetzner's). Only small prompts are ever sent.
 */
class ChatApi(
    private val http: OkHttpClient,
    private val settings: () -> AppSettings,
) {
    suspend fun complete(system: String, user: String): String = withContext(Dispatchers.IO) {
        val s = settings()
        val provider = s.aiProvider
        val url = aiCompletionsUrl(provider, s.aiAddress) ?: throw ApiException("${provider.label}: no address set")
        if (provider.needsKey && s.aiKey.isBlank()) throw ApiException("No ${provider.label} key set")
        fun ask(room: Int, quiet: Boolean): Reply {
            val request = Request.Builder()
                .url(url)
                .apply { if (s.aiKey.isNotBlank()) header("Authorization", "Bearer ${s.aiKey}") }
                .apply { if (provider == AiProvider.OPENROUTER) header("X-Title", "Siansa") }
                .post(payload(s.aiModel, system, user, room, quiet).toRequestBody("application/json".toMediaType()))
                .build()
            return http.newCall(request).execute().use { response ->
                reply(provider, response.code, response.isSuccessful, response.body?.string().orEmpty(), quiet)
            }
        }
        // Models that think first (the owner's Hetzner, 2 Dec: an answer came, the titles didn't): asked not to, again
        // without the request where it isn't understood, and once with room when one thought anyway and ran out.
        var quiet = provider.askNotToThink
        var got = ask(ROOM, quiet)
        if (got.refused) {
            quiet = false
            got = ask(ROOM, false)
        }
        if (got.text.isEmpty() && got.thought) got = ask(ROOM_AFTER_THINKING, quiet)
        got.text.ifEmpty {
            throw ApiException(
                if (got.thought) "${provider.label} only thought and gave no answer: choose a model without thinking, or one that can switch it off"
                else "${provider.label} sent an empty answer",
            )
        }
    }

    /** One answer: its text without thinking, whether the model thought, whether it refused the request not to. */
    internal data class Reply(val text: String, val thought: Boolean = false, val refused: Boolean = false)

    companion object {
        /** Tokens for an answer; and once more, when a model thought anyway and ran out before answering. */
        internal const val ROOM = 300
        internal const val ROOM_AFTER_THINKING = 4000

        /** The request: the model, the two messages, and a short, lively answer; [quiet] asks the model not to think. */
        internal fun payload(model: String, system: String, user: String, room: Int = ROOM, quiet: Boolean = false): String = buildJsonObject {
            put("model", model)
            put("temperature", 0.9)
            put("max_tokens", room)
            // Both ways there are: reasoning_effort, which Hetzner reads (GLM 5.3 Flash doesn't think at "low"), and the
            // template's switch, which vLLM and the like read. A service ignores what it doesn't know.
            if (quiet) {
                put("reasoning_effort", "low")
                put("chat_template_kwargs", buildJsonObject { put("enable_thinking", false); put("thinking", false) })
            }
            putJsonArray("messages") {
                addJsonObject { put("role", "system"); put("content", system) }
                addJsonObject { put("role", "user"); put("content", user) }
            }
        }.toString()

        /** The answer's text from a response, or an [ApiException] saying what went wrong, in the provider's name. */
        internal fun answer(provider: AiProvider, code: Int, ok: Boolean, body: String): String =
            reply(provider, code, ok, body, quiet = false).text.ifEmpty { throw ApiException("${provider.label} sent an empty answer") }

        /** What a response says ([Reply]); an [ApiException] for an error, unless it's the request not to think refused. */
        internal fun reply(provider: AiProvider, code: Int, ok: Boolean, body: String, quiet: Boolean): Reply {
            val json: JsonObject? = runCatching { AppJson.parseToJsonElement(body).jsonObject }.getOrNull()
            // Most send {"error": {"message": …}}; some a plain {"error": "…"}.
            val error = json?.obj("error")?.str("message") ?: (json?.get("error") as? JsonPrimitive)?.content
            if (quiet && (code == 400 || code == 422) && Regex("chat_template_kwargs|enable_thinking|reasoning_effort|extra", RegexOption.IGNORE_CASE).containsMatchIn(error ?: body)) {
                return Reply("", refused = true)
            }
            if (code == 401 && error?.contains("inference error", ignoreCase = true) == true) {
                // Hetzner's way of saying the token works but the model isn't one it has: its console shows names, not ids.
                throw ApiException("${provider.label}: the token works, but not this model: use its id, like zai-org/GLM-5.3-Flash")
            }
            if (!ok || error != null) throw ApiException("${provider.label}: ${error ?: "HTTP $code"}")
            val message = ((json?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject)?.obj("message")
            val (text, inline) = withoutThinking(message?.str("content"))
            val separate = !message?.str("reasoning_content").isNullOrBlank() || !message?.str("reasoning").isNullOrBlank()
            return Reply(text, thought = inline || separate)
        }

        private val THINKING = Regex("<(think|thinking|reasoning)>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val OPENED = Regex("<(think|thinking|reasoning)>", RegexOption.IGNORE_CASE)

        /** [text] without the thinking a model wrote into it, and whether it had some (an unclosed one leaves nothing). */
        internal fun withoutThinking(text: String?): Pair<String, Boolean> {
            if (text == null) return "" to false
            var clean = THINKING.replace(text, "")
            val opened = OPENED.find(clean)
            if (opened != null) clean = clean.substring(0, opened.range.first)
            return clean.trim() to (opened != null || THINKING.containsMatchIn(text))
        }
    }
}
