package dev.troupe.android.chat.composer

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import dev.troupe.android.R
import dev.troupe.android.agents.AgentProviderIcon
import dev.troupe.android.chat.protocol.SessionControl
import dev.troupe.android.chat.protocol.SessionControlKind
import dev.troupe.android.chat.protocol.SessionControls
import dev.troupe.android.chat.protocol.SessionUsage
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.SheetStackContent
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.core.ui.rememberSheetStack
import dev.troupe.android.terminal.UiMessage
import dev.troupe.android.workspace.AgentDescriptor
import kotlinx.serialization.json.JsonPrimitive
import java.text.NumberFormat

private enum class SettingsPage(@StringRes val title: Int, val kind: SessionControlKind? = null) {
    Agent(R.string.session_settings_choose_agent),
    Model(R.string.session_settings_choose_model, SessionControlKind.Model),
    Effort(R.string.session_settings_choose_effort, SessionControlKind.Effort),
    Speed(R.string.session_settings_choose_speed, SessionControlKind.Speed),
    Permissions(R.string.session_settings_choose_permissions, SessionControlKind.Permissions),
    Context(R.string.session_settings_context),
}

@Composable
internal fun SessionSettingsSheet(
    agent: AgentDescriptor?,
    agents: List<AgentDescriptor>,
    controls: SessionControls,
    enabled: Boolean,
    preparing: Boolean,
    notice: UiMessage?,
    preparationError: String?,
    updatingControl: String?,
    onSelectAgent: ((String) -> Unit)?,
    onSetUpAgents: (() -> Unit)?,
    onRetryPreparation: (() -> Unit)?,
    onSetControl: ((SessionControl, JsonPrimitive) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val stack = rememberSheetStack<SettingsPage>()
    val page = stack.top
    val isNew = onSelectAgent != null
    val scope = stringResource(if (isNew) R.string.new_chat_settings_scope else R.string.session_settings_scope)
    val canWrite = enabled && updatingControl == null && onSetControl != null
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    val dismissPage = { if (!stack.pop()) onDismiss() }

    TroupeMobileSheet(
        title = stringResource(page?.title ?: if (isNew) R.string.new_chat_settings else R.string.session_settings),
        subtitle = scope,
        icon = page?.kind?.let(::controlIcon) ?: TroupeIcons.Sliders,
        heightFraction = 0.875f,
        canPop = stack.canPop,
        onPop = { stack.pop() },
        onDismiss = onDismiss,
        footer = {
            TroupeButton(
                text = stringResource(R.string.wonder_done),
                onClick = dismissPage,
                modifier = Modifier.fillMaxWidth(),
                icon = TroupeIcons.Check,
                shape = RoundedCornerShape(12.dp),
            )
        },
    ) {
        if (notice != null) {
            Text(
                text = notice.arg?.let { stringResource(notice.text, it) } ?: stringResource(notice.text),
                color = palette.error,
                style = typography.bodyMedium,
            )
        }
        SheetStackContent(current = page, modifier = Modifier.fillMaxWidth()) { active ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (active) {
                    null -> {
                        if (agent != null || isNew) SheetGroup(surface = palette.background) {
                            SheetRow(
                                title = agent?.name ?: stringResource(R.string.session_settings_choose_agent),
                                subtitle = stringResource(R.string.session_settings_agent_scope),
                                icon = { AgentProviderIcon(agent?.providerId ?: agent?.configId, Modifier.size(20.dp)) },
                                showChevron = isNew,
                                enabled = if (isNew) !preparing && enabled else true,
                                interactive = isNew,
                                onClick = { stack.push(SettingsPage.Agent) },
                            )
                        }
                        if (preparing) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                TroupeSpinner(size = 16.dp)
                                Text(stringResource(R.string.session_settings_preparing), color = palette.muted, style = typography.bodyMedium)
                            }
                        } else if (preparationError != null) {
                            Text(preparationError, color = palette.error, style = typography.bodyMedium)
                            if (onRetryPreparation != null && enabled) {
                                TroupeButton(stringResource(R.string.session_settings_retry), onClick = onRetryPreparation, variant = TroupeButtonVariant.Secondary)
                            }
                        } else if (controls.available.isEmpty() && controls.usage == null && (!isNew || agent != null)) {
                            Text(stringResource(R.string.session_settings_unavailable), color = palette.muted, style = typography.bodyMedium)
                        }
                        val model = controls.available.filter { it.kind != SessionControlKind.Permissions }
                        val permissions = controls.available.filter { it.kind == SessionControlKind.Permissions }
                        listOf(model, permissions).filter { it.isNotEmpty() }.forEach { group ->
                            SheetGroup(
                                label = stringResource(
                                    if (group === permissions) R.string.session_settings_permissions_group
                                    else R.string.session_settings_performance_group,
                                ),
                                surface = palette.background,
                            ) {
                                group.forEachIndexed { index, control ->
                                    if (index > 0) SheetRowDivider(hasIcon = true)
                                    val fast = control.fastSwitch
                                    val switched = fast != null && control.current == fast.second.value
                                    SheetRow(
                                        title = stringResource(if (fast != null) R.string.session_settings_fast else controlLabel(control.kind)),
                                        subtitle = if (fast != null) stringResource(R.string.session_settings_fast_description) else null,
                                        value = control.selection?.name.takeIf { fast == null },
                                        icon = { Icon(controlIcon(control.kind), contentDescription = null, tint = palette.brandText) },
                                        enabled = canWrite,
                                        interactive = fast == null,
                                        onClick = { stack.push(SettingsPage.entries.first { it.kind == control.kind }) },
                                        showChevron = fast == null,
                                        trailing = fast?.let { (off, on) ->
                                            {
                                                Switch(
                                                    checked = switched,
                                                    enabled = canWrite && control.selection != null,
                                                    colors = SwitchDefaults.colors(checkedTrackColor = palette.brand),
                                                    onCheckedChange = { onSetControl?.invoke(control, if (it) on.value else off.value) },
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        controls.usage?.let { usage -> ContextMeter(usage, onOpen = { stack.push(SettingsPage.Context) }) }
                    }
                    SettingsPage.Agent -> {
                        if (agents.isNotEmpty()) SheetGroup {
                            agents.forEachIndexed { index, choice ->
                                if (index > 0) SheetRowDivider(hasIcon = true)
                                SheetRow(
                                    title = choice.name,
                                    icon = { AgentProviderIcon(choice.providerId ?: choice.configId, Modifier.size(20.dp)) },
                                    selected = choice.id == agent?.id,
                                    enabled = enabled,
                                    onClick = { onSelectAgent?.invoke(choice.id); stack.pop() },
                                )
                            }
                        }
                        if (onSetUpAgents != null) {
                            TroupeButton(
                                text = stringResource(R.string.agents_set_up),
                                onClick = { onDismiss(); onSetUpAgents() },
                                variant = TroupeButtonVariant.Outline,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    SettingsPage.Context -> controls.usage?.let { usage ->
                        ContextMeter(usage)
                        SheetGroup {
                            val totals = listOf(
                                R.string.session_settings_context_used to usage.used,
                                R.string.session_settings_context_remaining to usage.remaining,
                                R.string.session_settings_context_limit to usage.limit,
                            )
                            totals.forEachIndexed { index, (label, value) ->
                                if (index > 0) SheetRowDivider()
                                SheetRow(
                                    title = stringResource(label),
                                    value = stringResource(R.string.session_settings_context_units, formatCount(value)),
                                    onClick = {},
                                    interactive = false,
                                )
                            }
                        }
                        Text(stringResource(R.string.session_settings_context_details), color = palette.muted, style = typography.bodyMedium)
                    }
                    else -> {
                        if (active == SettingsPage.Permissions) {
                            Text(stringResource(R.string.session_settings_scope_permission), color = palette.muted, style = typography.bodyMedium)
                        }
                        controls.available.firstOrNull { it.kind == active.kind }?.let { control ->
                            control.choices.groupBy { it.group }.forEach { (group, choices) ->
                                SheetGroup(label = group) {
                                    choices.forEachIndexed { index, choice ->
                                        if (index > 0) SheetRowDivider()
                                        SheetRow(
                                            title = choice.name,
                                            subtitle = choice.description,
                                            selected = choice.value == control.current,
                                            enabled = canWrite,
                                            onClick = { onSetControl?.invoke(control, choice.value) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMeter(usage: SessionUsage, onOpen: (() -> Unit)? = null) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    val progress by animateFloatAsState(usage.fraction, label = "session-context-usage")
    SheetGroup(surface = palette.background) {
        SheetRow(
            title = stringResource(R.string.session_settings_context),
            value = stringResource(R.string.session_settings_context_percent, NumberFormat.getPercentInstance().format(usage.fraction)),
            icon = { Icon(TroupeIcons.History, contentDescription = null) },
            showChevron = onOpen != null,
            interactive = onOpen != null,
            onClick = onOpen ?: {},
        )
        Column(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)).background(palette.border)) {
                Box(Modifier.fillMaxWidth(progress).height(5.dp).background(palette.brand, RoundedCornerShape(4.dp)))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.session_settings_context_used_count, formatCount(usage.used)),
                    color = palette.muted,
                    style = typography.bodySmall,
                )
                Text(
                    stringResource(R.string.session_settings_context_limit_count, formatCount(usage.limit)),
                    color = palette.muted,
                    style = typography.bodySmall,
                )
            }
        }
    }
}

@StringRes
private fun controlLabel(kind: SessionControlKind): Int = when (kind) {
    SessionControlKind.Model -> R.string.session_settings_model
    SessionControlKind.Effort -> R.string.session_settings_effort
    SessionControlKind.Speed -> R.string.session_settings_speed
    SessionControlKind.Permissions -> R.string.session_settings_permissions
}

private fun controlIcon(kind: SessionControlKind) = when (kind) {
    SessionControlKind.Model -> TroupeIcons.Bot
    SessionControlKind.Effort -> TroupeIcons.Sparkles
    SessionControlKind.Speed -> TroupeIcons.History
    SessionControlKind.Permissions -> TroupeIcons.Shield
}

private fun formatCount(value: Long): String = NumberFormat.getIntegerInstance().format(value)
