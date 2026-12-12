package ai.antigem.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Tells a turn error that means "this model/provider could not serve the request" apart from failures switching
 * models cannot fix. The auto model fallback (see ChatViewModel) switches for a used-up limit, a dead or unknown
 * model, an unavailable provider, a provider timeout/connection failure, an empty or invalid provider response,
 * and generic provider errors. It does not switch for the user stopping the turn, a too-long conversation,
 * max-turn/output-token endings, or permission-mode failures.
 *
 * Transcripts that know the structured error tag their error card with `"errorKind":"model_failure"` (older cards
 * may say `"limit"`); local/app failures that must not trigger a switch are tagged `"not_model_failure"`.
 * [isModelFailureErrorBlock] reads those tags first and otherwise classifies the card's error code and raw text.
 * An untagged final error card with no recognizable signal is treated as a model failure: with routers such as
 * FreeLLMAPI, whose catalogs contain dead endpoints and models without keys, leaving the user stuck is worse than
 * one extra switch and retry of a tool-free turn.
 */
object LimitErrors {

    /** Failures that mention a limit but switching models cannot fix. Checked before [LIMIT_PATTERNS]. */
    private val NOT_LIMIT = listOf(
        "context window", "context length", "contextwindowexceeded", "conversation is too long",
        "turn limit", "error_max_turns", "max_tokens", "max tokens", "output token",
        "reply cut off", "cancelled", "canceled", "stopped by user", "interrupted"
    )

    private val LIMIT_PATTERNS = listOf(
        Regex("""\b429\b"""),
        Regex("""\b402\b"""),
        Regex("""rate[ _-]?limit""", RegexOption.IGNORE_CASE),
        Regex("""usage[ _-]?limit""", RegexOption.IGNORE_CASE),
        Regex("""quota""", RegexOption.IGNORE_CASE),
        Regex("""too many requests""", RegexOption.IGNORE_CASE),
        // a router (FreeLLMAPI and the like) whose every endpoint for the pinned model is used up
        Regex("""no available (models?|providers?|endpoints?|routes?)""", RegexOption.IGNORE_CASE),
        Regex("""no (models?|providers?|endpoints?) available""", RegexOption.IGNORE_CASE),
        Regex("""all (providers?|endpoints?|models?).{0,40}(exhausted|rate|limit|unavailable)""", RegexOption.IGNORE_CASE),
        Regex("""(endpoints?|providers?|models?).{0,30}exhausted""", RegexOption.IGNORE_CASE),
        Regex("""(daily|monthly|free[ _-]?tier)\s+limit""", RegexOption.IGNORE_CASE),
        Regex("""overloaded""", RegexOption.IGNORE_CASE),
        Regex("""\bthrottl""", RegexOption.IGNORE_CASE),
        Regex("""insufficient\s+(balance|credits?|funds|quota)""", RegexOption.IGNORE_CASE),
        Regex("""out of (credits?|balance)""", RegexOption.IGNORE_CASE),
        Regex("""credit balance""", RegexOption.IGNORE_CASE),
        Regex("""payment required""", RegexOption.IGNORE_CASE),
        Regex("""limit\s+(reached|exceeded|exhausted)""", RegexOption.IGNORE_CASE),
        Regex("""exceeded.{0,40}\blimit\b""", RegexOption.IGNORE_CASE),
        Regex("""at capacity|over capacity""", RegexOption.IGNORE_CASE)
    )

    /**
     * Failures another model cannot fix. These win over every model-failure signal, including a structured tag:
     * retrying them on the next model would only repeat the same ending (or undo the user's stop).
     */
    private val NOT_MODEL_FAILURE_PATTERNS = listOf(
        // the conversation itself is too long for the context window
        Regex("""context[ _-]?(window|length)""", RegexOption.IGNORE_CASE),
        Regex("""contextwindowexceeded|context_window_exceeded|context_length_exceeded""", RegexOption.IGNORE_CASE),
        Regex("""(conversation|prompt|input|request) is too long""", RegexOption.IGNORE_CASE),
        Regex("""(prompt|input|request) too long""", RegexOption.IGNORE_CASE),
        Regex("""too many (input )?tokens""", RegexOption.IGNORE_CASE),
        Regex("""(request|payload) too large""", RegexOption.IGNORE_CASE),
        // the turn hit its own turn/output-token ceiling
        Regex("""error_max_turns|max[ _-]?turns|turn limit|maximum turns""", RegexOption.IGNORE_CASE),
        Regex("""max[ _-]?tokens|maximum output tokens|output[ _-]?token""", RegexOption.IGNORE_CASE),
        Regex("""reply cut off|finish[ _-]?reason[": ]+length""", RegexOption.IGNORE_CASE),
        // the user stopped it (a provider's aborted/interrupted connection is handled below, before this check)
        Regex("""\b(cancelled|canceled|cancellation)\b""", RegexOption.IGNORE_CASE),
        Regex("""(stopped|interrupted|aborted) by (the )?user""", RegexOption.IGNORE_CASE),
        Regex("""user (stopped|interrupted|aborted|cancelled|canceled)""", RegexOption.IGNORE_CASE),
        Regex("""generation stopped|turn (was )?interrupted|request (was )?aborted""", RegexOption.IGNORE_CASE),
        // permission-mode failures: the model may be fine, its actions simply were not checked/allowed
        Regex("""auto_mode_unchecked""", RegexOption.IGNORE_CASE),
        Regex("""auto mode could not check""", RegexOption.IGNORE_CASE),
        Regex("""permission mode""", RegexOption.IGNORE_CASE),
        Regex("""permission (check|safety check) (failed|unavailable|could not)""", RegexOption.IGNORE_CASE),
        Regex("""safety check unavailable""", RegexOption.IGNORE_CASE),
        // a sandbox failure is the agent's environment, not this model (account/local failures are tagged
        // "not_model_failure" by their transcripts, where the distinction is known)
        Regex("""\bsandbox error\b|sandboxerror""", RegexOption.IGNORE_CASE)
    )

    /** A model/provider that failed to serve the request, beyond the limit cases in [LIMIT_PATTERNS]. */
    private val MODEL_FAILURE_PATTERNS = listOf(
        // dead, unknown, or unusable catalog entries (the FreeLLMAPI case)
        Regex("""model (not found|unknown|unavailable|not available|does not exist|is not supported)""", RegexOption.IGNORE_CASE),
        Regex("""unknown model|no such model|invalid model|unsupported model""", RegexOption.IGNORE_CASE),
        Regex("""model_not_found|unknown_model|modelnotfound""", RegexOption.IGNORE_CASE),
        Regex("""(endpoint|route) not found|no route (found|available)""", RegexOption.IGNORE_CASE),
        Regex("""no available (models?|providers?|endpoints?|routes?)""", RegexOption.IGNORE_CASE),
        Regex("""no (models?|providers?|endpoints?) available""", RegexOption.IGNORE_CASE),
        // provider/server side failures
        Regex("""provider (error|unavailable|failed|failure|is having problems|kept failing)""", RegexOption.IGNORE_CASE),
        Regex("""upstream (error|unavailable|failed|failure)""", RegexOption.IGNORE_CASE),
        Regex("""service unavailable|temporarily unavailable|bad gateway|gateway timeout""", RegexOption.IGNORE_CASE),
        Regex("""internal server error|server error|provider had an error""", RegexOption.IGNORE_CASE),
        Regex("""gave up after \d+ retries""", RegexOption.IGNORE_CASE),
        // timeouts and connection failures to the provider
        Regex("""\b(timeout|timed out|deadline exceeded|request timeout)\b""", RegexOption.IGNORE_CASE),
        Regex("""connection (refused|reset|closed|failed|failure|error|aborted|interrupted|problem)""", RegexOption.IGNORE_CASE),
        Regex("""(network|socket|dns) (error|failed|failure|unreachable)""", RegexOption.IGNORE_CASE),
        Regex("""\b(econnrefused|econnreset|econnaborted|enotfound|etimedout|eai_again)\b""", RegexOption.IGNORE_CASE),
        Regex("""socket hang up|fetch failed|failed to fetch|cannot reach the provider""", RegexOption.IGNORE_CASE),
        Regex("""stream (disconnected|closed|interrupted|aborted|failed)""", RegexOption.IGNORE_CASE),
        Regex("""response stream (connection failed|disconnected|closed)""", RegexOption.IGNORE_CASE),
        // empty or invalid provider responses
        Regex("""empty (response|completion|reply|output)""", RegexOption.IGNORE_CASE),
        Regex("""invalid (response|completion|json)""", RegexOption.IGNORE_CASE),
        Regex("""malformed (response|json)|unexpected response|no (response|completion|answer|output) from""", RegexOption.IGNORE_CASE),
        Regex("""no answer from the model|model did not answer|did not answer for""", RegexOption.IGNORE_CASE),
        Regex("""provider returned (an? )?(empty|invalid|malformed)""", RegexOption.IGNORE_CASE),
        // a provider key/credential that cannot serve this model (another provider may)
        Regex("""invalid (api[ _-]?key|credential|token)|incorrect api[ _-]?key""", RegexOption.IGNORE_CASE),
        Regex("""missing (api[ _-]?key|credential)|api[ _-]?key problem""", RegexOption.IGNORE_CASE),
        Regex("""\bunauthorized\b|authentication (failed|error)""", RegexOption.IGNORE_CASE),
        // HTTP statuses in prose ("API Error: 404 …", "status 503", a leading "502 …")
        Regex("""(?:api error:?|http|status|error code|code)\D{0,16}(400|401|402|403|404|408|409|422|425|429|5\d\d)\b""", RegexOption.IGNORE_CASE),
        Regex("""^\s*(400|401|402|403|404|408|409|422|425|429|5\d\d)\b""", RegexOption.MULTILINE)
    )

    /** HTTP statuses that mean this model/provider could not serve the request. */
    private fun isModelFailureCode(code: Int?): Boolean =
        code != null && (code in setOf(400, 401, 402, 403, 404, 408, 409, 422, 425, 429) || code in 500..599)

    /** Whether raw error [text] (a provider's message, an error code) means the model's limit is used up. */
    fun isLimitText(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        if (NOT_LIMIT.any { lower.contains(it) }) return false
        return LIMIT_PATTERNS.any { it.containsMatchIn(text) }
    }

    /**
     * Whether [text]/[errorCode] is a failure switching models cannot fix. A provider connection that was
     * aborted/interrupted is a connection failure, not the user stopping the turn, so those phrases are removed
     * before the cancellation patterns run.
     */
    fun isExcludedModelFailure(text: String, errorCode: Int? = null): Boolean {
        if (errorCode == 413) return true
        val cleaned = text
            .replace(Regex("""(connection|stream) (aborted|interrupted)""", RegexOption.IGNORE_CASE), "connection failed")
        return NOT_MODEL_FAILURE_PATTERNS.any { it.containsMatchIn(cleaned) }
    }

    /**
     * Whether [text]/[errorCode] means this model/provider failed to serve the request. With [assumeUnknown], a
     * final turn error with no recognizable signal also counts (unless excluded): the caller knows it came from
     * the model/provider, and an unrecognized dead endpoint must not leave the user stuck.
     */
    fun isModelFailureText(text: String, errorCode: Int? = null, assumeUnknown: Boolean = false): Boolean {
        if (isExcludedModelFailure(text, errorCode)) return false
        if (isModelFailureCode(errorCode)) return true
        if (isLimitText(text)) return true
        if (MODEL_FAILURE_PATTERNS.any { it.containsMatchIn(text) }) return true
        return assumeUnknown
    }

    private val ERROR_BLOCK = Regex("""<!-- error(?::[^>]*)? -->(.*?)<!-- /error -->""", RegexOption.DOT_MATCHES_ALL)
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Whether [content] (an assistant message) carries a final error card the auto model fallback may switch and
     * retry: a transcript's `"errorKind":"model_failure"`/`"limit"` tag, a model/provider error code or text, or
     * an untagged card with no recognizable signal. An explicit `"not_model_failure"` tag or an excluded failure
     * (user stop, too-long conversation, max turns/output tokens, permission mode) anywhere in the message wins.
     */
    fun isModelFailureErrorBlock(content: String): Boolean {
        var sawErrorCard = false
        for (match in ERROR_BLOCK.findAll(content)) {
            sawErrorCard = true
            val raw = match.groupValues[1].trim()
            val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            if (obj == null) {
                if (isExcludedModelFailure(raw)) return false
                continue
            }
            val kind = (obj["errorKind"] as? JsonPrimitive)?.contentOrNull
            if (kind == "not_model_failure") return false
            val codePrimitive = obj["errorCode"] as? JsonPrimitive
            val code = codePrimitive?.intOrNull ?: codePrimitive?.contentOrNull?.trim()?.toIntOrNull()
            val text = listOf("title", "userMessage", "shortError", "fullError")
                .mapNotNull { (obj[it] as? JsonPrimitive)?.contentOrNull }
                .joinToString("\n")
            if (isExcludedModelFailure(text, code)) return false
            if (kind == "model_failure" || kind == "limit") return true
            if (isModelFailureText(text, code)) return true
            // untagged and unrecognized: fall through to the unknown-card rule below
        }
        return sawErrorCard
    }
}
