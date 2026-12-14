package ai.antigem.data.agent

import android.content.Context
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which agents the app runs: Claude Code only. The other agents' code stays compiled but unreachable — every read
 * returns just Claude Code, whatever an older install stored, and the bridge is started with the matching flags
 * (see [bridgeFlags]). The stored keys are kept so nothing else has to change.
 */
class AgentPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(read(prefs))
    val enabled: StateFlow<Set<AgentKind>> = _enabled.asStateFlow()

    private val _hasChosen = MutableStateFlow(true)
    /** The first-launch agent choice was made. */
    val hasChosen: StateFlow<Boolean> = _hasChosen.asStateFlow()

    /** Saves the agent selection, coerced to Claude Code only. */
    fun setEnabled(agents: Set<AgentKind>) {
        val coerced = setOf(AgentKind.CLAUDE)
        prefs.edit().apply {
            AgentKind.entries.forEach { putBoolean(key(it), it in coerced) }
            putBoolean(KEY_CHOSEN, true)
        }.apply()
        _enabled.value = coerced
        _hasChosen.value = true
    }

    companion object {
        private const val PREFS = "agent_prefs"
        private const val KEY_CHOSEN = "agents_chosen"

        private fun key(agent: AgentKind) = "enabled_" + agent.name.lowercase()

        private fun read(prefs: android.content.SharedPreferences): Set<AgentKind> = setOf(AgentKind.CLAUDE)

        /** The first-launch agent choice was made, read synchronously: always true, Claude Code is the only agent. */
        fun hasChosenSync(context: Context): Boolean = true

        /** Enabled agents, read synchronously (bridge launch). */
        fun enabledSync(context: Context): Set<AgentKind> =
            read(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

        /** Bridge flags that keep a disabled agent from running at all. */
        fun bridgeFlags(context: Context): String {
            val enabled = enabledSync(context)
            return buildString {
                if (AgentKind.AGY !in enabled) append(" --no-hub")
                if (AgentKind.CLAUDE !in enabled) append(" --no-claude")
                if (AgentKind.OPENCODE !in enabled) append(" --no-opencode")
                if (AgentKind.CODEX !in enabled) append(" --no-codex")
                if (AgentKind.DSH !in enabled) append(" --no-dsh")
            }
        }
    }
}
