package ai.antigem.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Tells a turn error that means "this model's limit is used up" (rate limit, quota, out of credit, provider
 * overloaded) apart from every other failure. The auto model fallback (see ChatViewModel) switches to another model
 * only for these, the way Claude Code in a terminal falls back when its model is limited or overloaded.
 *
 * Transcripts that know the structured error tag their error card with `"errorKind":"limit"`; [isLimitErrorBlock]
 * reads that first and otherwise classifies the card's raw error text (never its localized title).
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

    /** Whether raw error [text] (a provider's message, an error code) means the model's limit is used up. */
    fun isLimitText(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase()
        if (NOT_LIMIT.any { lower.contains(it) }) return false
        return LIMIT_PATTERNS.any { it.containsMatchIn(text) }
    }

    private val ERROR_BLOCK = Regex("""<!-- error(?::[^>]*)? -->(.*?)<!-- /error -->""", RegexOption.DOT_MATCHES_ALL)
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Whether [content] (an assistant message) carries an error card for a used-up model limit: the transcript's
     * `"errorKind":"limit"` tag when it set one, else the card's error code / raw error text.
     */
    fun isLimitErrorBlock(content: String): Boolean {
        for (match in ERROR_BLOCK.findAll(content)) {
            val raw = match.groupValues[1].trim()
            val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            if (obj == null) {
                if (isLimitText(raw)) return true
                continue
            }
            if ((obj["errorKind"] as? JsonPrimitive)?.contentOrNull == "limit") return true
            val code = (obj["errorCode"] as? JsonPrimitive)?.intOrNull
            if (code == 429 || code == 402) return true
            val text = listOf("userMessage", "shortError", "fullError")
                .mapNotNull { (obj[it] as? JsonPrimitive)?.contentOrNull }
                .joinToString("\n")
            if (isLimitText(text)) return true
        }
        return false
    }
}
