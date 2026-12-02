package dev.troupe.android.chat.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.agents.AgentProviderIcon
import dev.troupe.android.chat.protocol.SessionControl
import dev.troupe.android.chat.protocol.SessionControls
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.GlassRadius
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.glass
import dev.troupe.android.terminal.UiMessage
import dev.troupe.android.workspace.AgentDescriptor
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun ComposerV2(
    draft: String,
    onDraftChange: (String) -> Unit,
    placeholder: String,
    turnRunning: Boolean,
    enabled: Boolean,
    agents: List<AgentDescriptor>,
    selectedAgentId: String?,
    onSelectAgent: ((String) -> Unit)? = null,
    /** Opens agent setup; with it the pill works even when no agent is ready. */
    onSetUpAgents: (() -> Unit)? = null,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onOpenFiles: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    sessionControls: SessionControls = SessionControls(),
    controlsNotice: UiMessage? = null,
    updatingControl: String? = null,
    onSetControl: ((SessionControl, JsonPrimitive) -> Unit)? = null,
    settingsVisible: Boolean = false,
    onOpenSettings: (() -> Unit)? = null,
    onDismissSettings: (() -> Unit)? = null,
    preparingSettings: Boolean = false,
    preparationError: String? = null,
    onRetryPreparation: (() -> Unit)? = null,
    waitingForDecision: Boolean = false,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var showAddSheet by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    val selectedAgent = agents.firstOrNull { it.id == selectedAgentId }
    val setUpAgents = onSetUpAgents
    val canSend = enabled && draft.isNotBlank() && !turnRunning && !preparingSettings && updatingControl == null
    val canOpenSettings = onSelectAgent != null || selectedAgent != null || sessionControls.available.isNotEmpty() || sessionControls.usage != null
    val launchSettings = {
        showSettings = true
        onOpenSettings?.invoke()
        Unit
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card, RoundedCornerShape(18.dp))
                .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Prompt field (16sp keeps the keyboard from zooming, grows 48dp..160dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp, max = 160.dp)
                    .padding(start = 10.dp, end = 10.dp, top = 10.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = typo.bodyLarge,
                        color = palette.muted,
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    enabled = enabled,
                    textStyle = typo.bodyLarge.copy(color = palette.foreground),
                    cursorBrush = SolidColor(palette.brandText),
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Controls: + | agent pill | spacer | Send or Working… + Stop
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TroupeIconButton(
                    icon = TroupeIcons.Plus,
                    contentDescription = stringResource(R.string.composer_add),
                    onClick = { showAddSheet = true },
                    enabled = enabled,
                    iconSize = 20.dp,
                    shape = RoundedCornerShape(10.dp),
                    containerColor = palette.elevated,
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.elevated)
                            .then(
                                if (canOpenSettings) {
                                    Modifier.clickable(role = Role.Button, onClick = launchSettings)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AgentProviderIcon(selectedAgent?.providerId ?: selectedAgent?.configId, Modifier.size(15.dp), palette.secondary)
                        Text(
                            text = selectedAgent?.name
                                ?: stringResource(if (onSelectAgent != null) R.string.agents_set_up else R.string.composer_default_agent),
                            style = typo.labelLarge,
                            color = palette.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (canOpenSettings) {
                            Icon(
                                imageVector = TroupeIcons.ChevronDown,
                                contentDescription = null,
                                tint = palette.muted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                if (canOpenSettings) {
                    TroupeIconButton(
                        icon = TroupeIcons.Sliders,
                        contentDescription = stringResource(if (onSelectAgent != null) R.string.new_chat_settings else R.string.session_settings),
                        onClick = launchSettings,
                        iconSize = 18.dp,
                    )
                }
                if (turnRunning) {
                    Text(
                        text = stringResource(if (waitingForDecision) R.string.chat_agent_waiting else R.string.chat_agent_working),
                        style = typo.bodySmall,
                        color = if (waitingForDecision) palette.warning else palette.brandText,
                        maxLines = 1,
                    )
                    val cancelDescription = stringResource(R.string.chat_cancel_turn_description)
                    RoundAction(
                        onClick = onCancel,
                        enabled = true,
                        description = cancelDescription,
                        surface = Modifier.background(palette.foreground, CircleShape),
                    ) {
                        // Filled stop square in the canvas color
                        Box(
                            Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.background),
                        )
                    }
                } else {
                    RoundAction(
                        onClick = onSend,
                        enabled = canSend,
                        description = stringResource(R.string.chat_send),
                        surface = Modifier.background(if (canSend) palette.brand else palette.controlFill, CircleShape),
                    ) {
                        Icon(
                            imageVector = TroupeIcons.ArrowUp,
                            contentDescription = null,
                            tint = if (canSend) palette.brandForeground else palette.muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        ComposerAddSheet(
            onDismiss = { showAddSheet = false },
            onInsertTrigger = { trigger ->
                showAddSheet = false
                val sep = if (draft.isEmpty() || draft.endsWith(" ")) "" else " "
                onDraftChange("$draft$sep$trigger")
            },
            onOpenFiles = onOpenFiles?.let { open ->
                {
                    showAddSheet = false
                    open()
                }
            },
        )
    }

    if (showSettings || settingsVisible) {
        SessionSettingsSheet(
            agent = selectedAgent,
            agents = agents,
            controls = sessionControls,
            enabled = enabled,
            preparing = preparingSettings,
            notice = controlsNotice,
            preparationError = preparationError,
            updatingControl = updatingControl,
            onSelectAgent = onSelectAgent,
            onSetUpAgents = setUpAgents,
            onRetryPreparation = onRetryPreparation,
            onSetControl = onSetControl,
            onDismiss = { showSettings = false; onDismissSettings?.invoke() },
        )
    }
}

/** 40dp round control drawn inside a 44dp touch target (Send, Stop). */
@Composable
private fun RoundAction(
    onClick: () -> Unit,
    enabled: Boolean,
    description: String,
    surface: Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .then(surface),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun ComposerAddSheet(
    onDismiss: () -> Unit,
    onInsertTrigger: (String) -> Unit,
    onOpenFiles: (() -> Unit)?,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography

    TroupeMobileSheet(
        title = stringResource(R.string.composer_add_title),
        onDismiss = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AttachTile(
                icon = TroupeIcons.FileText,
                label = stringResource(R.string.composer_mention_file),
                onClick = { onInsertTrigger("@") },
                modifier = Modifier.weight(1f),
            )
            AttachTile(
                icon = TroupeIcons.Wrench,
                label = stringResource(R.string.composer_slash_command),
                onClick = { onInsertTrigger("/") },
                modifier = Modifier.weight(1f),
            )
            if (onOpenFiles != null) {
                AttachTile(
                    icon = TroupeIcons.Folder,
                    label = stringResource(R.string.shell_files),
                    onClick = onOpenFiles,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        SheetGroup {
            SheetRow(
                title = stringResource(R.string.composer_mention_row),
                subtitle = stringResource(R.string.composer_mention_row_sub),
                leading = {
                    Text("@", style = typo.titleMedium, color = palette.brandText)
                },
                onClick = { onInsertTrigger("@") },
            )
            SheetRowDivider(hasIcon = true)
            SheetRow(
                title = stringResource(R.string.composer_commands_row),
                subtitle = stringResource(R.string.composer_commands_row_sub),
                leading = {
                    Text("/", style = typo.titleMedium, color = palette.brandText)
                },
                onClick = { onInsertTrigger("/") },
            )
        }
    }
}

@Composable
private fun AttachTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    Column(
        modifier = modifier
            .height(76.dp)
            .glass(GlassRadius.Row)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = palette.foreground, modifier = Modifier.size(18.dp))
        Text(text = label, style = typo.labelLarge, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
