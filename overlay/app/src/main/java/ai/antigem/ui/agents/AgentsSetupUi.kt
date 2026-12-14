package ai.antigem.ui.agents

import ai.antigem.ui.components.bouncyVerticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.antigem.domain.model.AgentKind
import ai.antigem.ui.components.accent
import ai.antigem.ui.components.mergedIntoRow
import ai.antigem.ui.components.toggleRowSemantics
import ai.antigem.i18n.L
import ai.antigem.ui.settings.SettingsSection
import ai.antigem.ui.settings.search.SearchableSetting

private data class AgentOption(val agent: AgentKind, val title: String, val description: String)

// Claude Code is the only agent; the other agents' code stays compiled but is never offered.
private val AGENT_OPTIONS get() = listOf(
    AgentOption(
        AgentKind.CLAUDE,
        L.common.claudeCode,
        L.agents.setupUi.anthropicsClaudeCodeCliOnThis
    )
)

/** Why [agent] can't run with this build or where agents run (short label, dialog text), null when it can. */
private class Unavailable(val label: String, val detail: String)

@Composable
private fun unavailable(agent: AgentKind): Unavailable? {
    if (agent != AgentKind.DSH) return null
    val context = androidx.compose.ui.platform.LocalContext.current
    // DeepSeek Harness runs on Termux's Node.js on arm64 phones only (see docs/dsh: chroot and x86_64 are later phases)
    val chroot = remember { ai.antigem.BuildConfig.HAS_CHROOT && ai.antigem.data.preferences.AuthPreferences(context).isChrootModeSync() }
    return when {
        ai.antigem.BuildConfig.TARGET_ABI == "x86_64" -> Unavailable(L.agents.setupUi.notAvailableOnThisDevice, L.agents.setupUi.dshNotOnX86)
        chroot -> Unavailable(L.agents.setupUi.notAvailableInChroot, L.agents.setupUi.dshNotInChroot)
        else -> null
    }
}

/**
 * The agent to run: Claude Code, the only one. Kept for the first-launch setup, which shows it as the single
 * choice; tapping it (re)selects it, it can't be turned off.
 */
@Composable
fun AgentSelector(selected: Set<AgentKind>, onSelect: (Set<AgentKind>) -> Unit, modifier: Modifier = Modifier, allowEmpty: Boolean = false) {
    var explain by remember { mutableStateOf<Pair<String, Unavailable>?>(null) }
    explain?.let { (title, why) ->
        AlertDialog(
            onDismissRequest = { explain = null },
            title = { Text(L.agents.setupUi.notAvailableYetTitle(title), fontWeight = FontWeight.Bold) },
            text = { Text(why.detail, fontSize = 13.5.sp, lineHeight = 19.sp) },
            confirmButton = { TextButton(onClick = { explain = null }) { Text(L.common.ok) } }
        )
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AGENT_OPTIONS.forEach { option ->
            val isOn = option.agent in selected
            val accent = option.agent.accent()
            val blocked = unavailable(option.agent)?.takeIf { !isOn }
            Surface(
                onClick = {
                    if (blocked != null) explain = option.title to blocked
                    else onSelect(setOf(option.agent))
                },
                shape = RoundedCornerShape(16.dp),
                color = if (isOn) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (isOn) 1.5.dp else 1.dp, if (isOn) accent.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth().semantics {
                    this.role = Role.Checkbox
                    toggleableState = ToggleableState(isOn)
                }
            ) {
                Row(Modifier.padding(14.dp).alpha(if (blocked != null) 0.5f else 1f), verticalAlignment = Alignment.CenterVertically) {
                    AgentMark(option.agent, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(option.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(blocked?.label ?: option.description, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.5.dp, if (isOn) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                            .background(if (isOn) accent else Color.Transparent)
                            .clearAndSetSemantics { },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isOn) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (selected.size > 1) {
            Text(
                L.agents.setupUi.withSeveralAgentsOnPickThe,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/** Settings → Agents. Claude Code is the only agent, so there is no selection to change: just the shared rows. */
@Composable
fun AgentsSettingsPage(
    enabled: Set<AgentKind>,
    isApplying: Boolean,
    onApply: (Set<AgentKind>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenGlobalContext: (() -> Unit)? = null,
    onOpenAgentMemory: (() -> Unit)? = null,
    onOpenEgm: (() -> Unit)? = null
) {
    Column(modifier.fillMaxSize().bouncyVerticalScroll(rememberScrollState()).padding(16.dp)) {
        if (onOpenGlobalContext != null) {
            ai.antigem.ui.settings.GlobalContextEntryRow(onClick = onOpenGlobalContext)
        }
        if (onOpenAgentMemory != null) {
            Spacer(Modifier.height(12.dp))
            ai.antigem.ui.settings.AgentMemoryEntryRow(onClick = onOpenAgentMemory)
        }
        if (onOpenEgm != null) {
            Spacer(Modifier.height(12.dp))
            ai.antigem.ui.settings.EgmEntryRow(onClick = onOpenEgm)
        }
        Spacer(Modifier.height(12.dp))
        val vibrateOnDone by ai.antigem.data.agent.ChatCompletionMonitor.vibrate.collectAsState()
        val vibrateNeedsYou by ai.antigem.data.attention.AgentNotifier.vibrateNeedsYou.collectAsState()
        ai.antigem.data.agent.ModelFallback.init(androidx.compose.ui.platform.LocalContext.current)
        val autoSwitchModel by ai.antigem.data.agent.ModelFallback.enabled.collectAsState()
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                SearchableSetting(
                    SettingsSection.AGENTS, L.agents.setupUi.autoSwitchModelOnLimit, hint = L.agents.setupUi.whenAModelsLimitIsUsed,
                    keywords = "fallback limit quota rate switch model retry working unavailable provider error"
                ) {
                    VibrateRow(
                        L.agents.setupUi.autoSwitchModelOnLimit, L.agents.setupUi.whenAModelsLimitIsUsed,
                        autoSwitchModel, { ai.antigem.data.agent.ModelFallback.setEnabled(it) }
                    )
                }
                SearchableSetting(
                    SettingsSection.AGENTS, L.agents.setupUi.vibrateWhenAChatFinishes, hint = L.agents.setupUi.oneLightBuzzWhenAChat,
                    keywords = "buzz haptic done", jarvis = "vibrate_when_chat_done"
                ) {
                    VibrateRow(
                        L.agents.setupUi.vibrateWhenAChatFinishes, L.agents.setupUi.oneLightBuzzWhenAChat,
                        vibrateOnDone, { ai.antigem.data.agent.ChatCompletionMonitor.setVibrate(it) }
                    )
                }
                SearchableSetting(
                    SettingsSection.AGENTS, L.agents.setupUi.vibrateWhenAChatNeedsYou, hint = L.agents.setupUi.twoShortBuzzesWhenAChat,
                    keywords = "buzz haptic question approval"
                ) {
                    VibrateRow(
                        L.agents.setupUi.vibrateWhenAChatNeedsYou, L.agents.setupUi.twoShortBuzzesWhenAChat,
                        vibrateNeedsYou, { ai.antigem.data.attention.AgentNotifier.setVibrateNeedsYou(it) }
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ai.antigem.ui.attention.ChatAlertsSettings()
    }
}

/** Shown while the server stops before the app restarts for a new agent selection. */
@Composable
fun AgentsApplyingDialog() {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp).clearAndSetSemantics { }, strokeWidth = 2.5.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(L.agents.setupUi.applyingAgents, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(L.agents.setupUi.stoppingTheLocalServerThenRestarting, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
}

/** One switch row of the Settings → Agents vibration card. */
@Composable
private fun VibrateRow(title: String, info: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .toggleRowSemantics(checked, onChange)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(info, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.mergedIntoRow())
    }
}
