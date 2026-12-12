package ai.antigem.data.agent

import android.content.Context
import android.content.SharedPreferences
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.AiModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Auto model fallback: when a reply fails because the model/provider could not serve it (limit used up, dead or
 * unknown model, unavailable provider, timeout, invalid response), the chat switches to another model and asks
 * again by itself until one works (the state machine lives in ChatViewModel; this holds the setting and the model
 * order). The walk tries the same provider's other models first, then the other providers' — that is the cheapest
 * move, and crossing providers (a process restart in Claude Code, a thread copy in Codex) is the last resort.
 */
/**
 * A backend saw its agent schedule an internal retry for a model/provider failure (Claude Code's `api_retry`,
 * OpenCode's `session.retry.scheduled`, Codex's `error` with `willRetry`, DSH's `llm/retry`). ChatViewModel's
 * fallback reads this to switch models at once instead of waiting out the agent's retry backoff. [sequence]
 * grows with every signal from that backend, so a stale value replayed to a new collector is easy to ignore;
 * [modelId] is the model that failed, so a late signal from an interrupted turn cannot be mistaken for the
 * retry turn's failure after the switch.
 */
data class ModelRetrySignal(
    val chatId: String,
    val modelId: String,
    val modelFailure: Boolean,
    val sequence: Long
)

object ModelFallback {

    /** Most switches for one prompt, so a provider with hundreds of models cannot walk forever. */
    const val MAX_ATTEMPTS = 10

    private const val PREFS = "model_fallback"
    private const val KEY_ENABLED = "auto_switch_on_limit"

    private var prefs: SharedPreferences? = null

    private val _enabled = MutableStateFlow(true)
    /** Switch to a working model and retry by itself when a model fails (Settings → Agents). */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = prefs?.getBoolean(KEY_ENABLED, true) ?: true
    }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
    }

    /** The provider a model id belongs to ("" for an agent's own models, and for Antigravity / Local). */
    fun providerKey(agent: AgentKind, modelId: String): String = when (agent) {
        // "@provider/model" for a custom provider, the plain id for the agent's own models
        AgentKind.CLAUDE, AgentKind.CODEX ->
            if (modelId.startsWith("@") && modelId.indexOf('/') > 1) modelId.substring(1, modelId.indexOf('/')) else ""
        // "provider/model"
        AgentKind.OPENCODE, AgentKind.DSH -> modelId.substringBefore('/', "")
        AgentKind.AGY, AgentKind.LOCAL -> ""
    }

    /**
     * The models to try after [currentId], in order: the same provider's remaining models first (list order), then
     * the other providers'. [tried] models and [skip]ped ones (Antigravity's exhausted quota groups) are left out.
     */
    fun candidates(
        agent: AgentKind,
        models: List<AiModel>,
        currentId: String,
        tried: Set<String>,
        skip: (AiModel) -> Boolean = { false }
    ): List<AiModel> {
        val provider = providerKey(agent, currentId)
        val usable = models.filter { it.id.isNotBlank() && it.id != currentId && it.id !in tried && !skip(it) }
            .distinctBy { it.id }
        return usable.filter { providerKey(agent, it.id) == provider } +
            usable.filter { providerKey(agent, it.id) != provider }
    }
}
