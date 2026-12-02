package dev.troupe.android.chat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.troupe.android.R
import dev.troupe.android.agents.AgentProviderIcon
import dev.troupe.android.chat.ChatItem
import dev.troupe.android.chat.ChatViewModel
import dev.troupe.android.chat.PendingRequest
import dev.troupe.android.chat.PermissionOption
import dev.troupe.android.chat.PlanEntry
import dev.troupe.android.chat.composer.ComposerV2
import dev.troupe.android.chat.markdown.MarkdownText
import dev.troupe.android.chat.net.ChatConnections
import dev.troupe.android.core.net.ConnectionState
import dev.troupe.android.core.net.ViewOnlyRegistry
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.GlassRadius
import dev.troupe.android.core.ui.StatusDot
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.core.ui.glass
import dev.troupe.android.workspace.AgentDescriptor
import kotlinx.coroutines.flow.collect

/** Embeddable Agent Chat for [dev.troupe.android.shell.MobileWorkspaceShellScreen]. */
@Composable
fun EmbeddedChatPane(
    serverId: String,
    sessionId: String,
    agents: List<AgentDescriptor>,
    connections: ChatConnections,
    viewOnlyRegistry: ViewOnlyRegistry,
    onOpenGitChanges: (() -> Unit)? = null,
    onOpenFiles: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    settingsVisible: Boolean = false,
    onDismissSettings: (() -> Unit)? = null,
) {
    val storeOwner = remember(serverId, sessionId) {
        object : androidx.lifecycle.ViewModelStoreOwner {
            override val viewModelStore = androidx.lifecycle.ViewModelStore()
        }
    }
    androidx.compose.runtime.DisposableEffect(storeOwner) {
        onDispose { storeOwner.viewModelStore.clear() }
    }
    val factory = remember(serverId, sessionId, connections, viewOnlyRegistry) {
        object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    savedState = SavedStateHandle(mapOf("serverId" to serverId, "sessionId" to sessionId)),
                    connections = connections,
                    viewOnlyRegistry = viewOnlyRegistry,
                ) as T
            }
        }
    }
    val viewModel: ChatViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        viewModelStoreOwner = storeOwner,
        key = "chat:$serverId:$sessionId",
        factory = factory,
    )
    key(serverId, sessionId) {
        ChatPaneV2Content(
            viewModel = viewModel,
            agents = agents,
            onOpenGitChanges = onOpenGitChanges,
            onOpenFiles = onOpenFiles,
            modifier = modifier,
            settingsVisible = settingsVisible,
            onDismissSettings = onDismissSettings,
        )
    }
}

@Composable
fun ChatPaneV2Content(
    viewModel: ChatViewModel,
    agents: List<AgentDescriptor>,
    onOpenGitChanges: (() -> Unit)? = null,
    onOpenFiles: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    settingsVisible: Boolean = false,
    onDismissSettings: (() -> Unit)? = null,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val viewOnly by viewModel.viewOnly.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val listState = rememberLazyListState()
    val timeline = remember(ui.items) { groupTimeline(ui.items) }
    val showWorking = ui.turnRunning && ui.requests.isEmpty()
    val activeAgent = agents.firstOrNull { ui.agentConfigId != null && it.configId == ui.agentConfigId }
        ?: ui.agentName?.let { AgentDescriptor(ui.agentConfigId ?: ui.agentId.orEmpty(), it) }

    var followTail by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow {
            val hasItems = listState.layoutInfo.totalItemsCount > 0
            val hasMore = listState.canScrollForward
            when {
                hasItems && !hasMore -> true
                listState.isScrollInProgress -> false
                else -> null
            }
        }.collect { following -> if (following != null) followTail = following }
    }
    LaunchedEffect(timeline.lastOrNull(), showWorking, ui.loading) {
        val last = timeline.lastIndex + if (showWorking) 1 else 0
        if (last >= 0 && followTail && !listState.isScrollInProgress && !ui.loading) {
            listState.scrollToItem(last)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        val decisionDockLimit = maxHeight * 0.55f
        Column(Modifier.fillMaxSize()) {
            if (ui.plan.isNotEmpty()) {
                PlanProgressStrip(entries = ui.plan)
            }

            // Transcript list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    ui.loading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TroupeSpinner(size = 22.dp)
                            Text(
                                text = stringResource(R.string.chat_loading),
                                style = typo.bodyMedium,
                                color = palette.muted,
                            )
                        }
                    }
                    ui.error != null && ui.items.isEmpty() -> {
                        val err = ui.error!!
                        val msg = if (err.arg != null) stringResource(err.text, err.arg) else stringResource(err.text)
                        Text(
                            text = msg,
                            style = typo.bodyMedium,
                            color = palette.error,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    timeline.isEmpty() && !showWorking -> {
                        Text(
                            text = stringResource(R.string.chat_empty),
                            style = typo.bodyMedium,
                            color = palette.muted,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(timeline, key = { it.key }) { row ->
                                when (row) {
                                    is TimelineRow.Tools -> ToolActivityGroup(row.calls)
                                    is TimelineRow.Item -> when (val item = row.item) {
                                        is ChatItem.UserPrompt -> UserPromptBubble(item.text)
                                        is ChatItem.AgentMessage -> if (item.thought) {
                                            ThinkingBlock(item.text)
                                        } else {
                                            AgentReply(item.text, activeAgent)
                                        }
                                        is ChatItem.TurnComplete -> TurnCompleteChip(item.stopReason)
                                        is ChatItem.ToolCall -> Unit
                                    }
                                }
                            }

                            if (showWorking) {
                                item(key = "streaming-indicator") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    ) {
                                        TroupeSpinner(size = 14.dp, color = palette.brandText)
                                        Text(
                                            text = stringResource(R.string.chat_agent_working),
                                            style = typo.bodySmall,
                                            color = palette.muted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating status chip shortcut (e.g., Changes -> Open Git Changes sheet)
            val hasToolEdits = ui.items.any { it is ChatItem.ToolCall && (it.kind == "edit" || it.title.contains("edit", true) || it.title.contains("write", true)) }
            if (hasToolEdits && onOpenGitChanges != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .glass(CircleShape, highlight = false)
                            .clickable(role = Role.Button, onClick = onOpenGitChanges)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(TroupeIcons.FileDiff, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.shell_git_changes),
                            style = typo.labelMedium,
                            color = palette.foreground,
                        )
                    }
                }
            }

            // Approval Dock (Permission requests & AskUserQuestion cards pinned above composer)
            if (ui.requests.isNotEmpty()) {
                ApprovalDock(
                    requests = ui.requests,
                    answering = ui.answering,
                    enabled = !viewOnly && connection == ConnectionState.Connected,
                    onRespondPermission = viewModel::respond,
                    onAnswerQuestion = viewModel::answer,
                    modifier = Modifier.heightIn(max = decisionDockLimit),
                )
            }

            // Notice banner (e.g. already answered / busy / view-only)
            ui.notice?.let { notice ->
                val msg = if (notice.arg != null) stringResource(notice.text, notice.arg) else stringResource(notice.text)
                Text(
                    text = msg,
                    style = typo.bodySmall,
                    color = palette.warning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.glass.warningTint)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            ComposerV2(
                draft = draft,
                onDraftChange = viewModel::onDraftChange,
                placeholder = when {
                    viewOnly -> stringResource(R.string.view_only_badge)
                    activeAgent != null -> stringResource(R.string.chat_composer_agent, activeAgent.name)
                    else -> stringResource(R.string.chat_composer_label)
                },
                turnRunning = ui.turnRunning,
                enabled = !viewOnly && connection == ConnectionState.Connected,
                agents = listOfNotNull(activeAgent),
                selectedAgentId = activeAgent?.id,
                onSelectAgent = null,
                onSend = viewModel::send,
                onCancel = viewModel::cancel,
                onOpenFiles = onOpenFiles,
                sessionControls = ui.controls,
                controlsNotice = ui.controlsNotice,
                updatingControl = ui.updatingControl,
                onSetControl = viewModel::setSessionControl,
                settingsVisible = settingsVisible,
                onDismissSettings = onDismissSettings,
                waitingForDecision = ui.requests.isNotEmpty(),
            )
        }
    }
}

private sealed interface TimelineRow {
    val key: String

    data class Item(val item: ChatItem) : TimelineRow {
        override val key: String get() = item.key
    }

    data class Tools(val calls: List<ChatItem.ToolCall>) : TimelineRow {
        override val key: String get() = calls.first().key
    }
}

private fun groupTimeline(items: List<ChatItem>): List<TimelineRow> = buildList {
    var group = mutableListOf<ChatItem.ToolCall>()
    for (item in items) {
        if (item is ChatItem.ToolCall) {
            group.add(item)
        } else {
            if (group.isNotEmpty()) {
                add(TimelineRow.Tools(group))
                group = mutableListOf()
            }
            add(TimelineRow.Item(item))
        }
    }
    if (group.isNotEmpty()) add(TimelineRow.Tools(group))
}

private val UserBubbleShape = RoundedCornerShape(topStart = 16.dp, topEnd = 6.dp, bottomEnd = 16.dp, bottomStart = 16.dp)

/** Thinking and tool rows: `glass/fill`, 14dp corners. */
private val TranscriptRowShape = RoundedCornerShape(16.dp)

@Composable
private fun UserPromptBubble(text: String) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    Box(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .clip(UserBubbleShape)
                .background(palette.brand.copy(alpha = 0.17f).compositeOver(palette.background), UserBubbleShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text = text, style = typo.bodyMedium.copy(lineHeight = 21.sp), color = palette.foreground)
        }
    }
}

@Composable
private fun AgentReply(message: String, agent: AgentDescriptor?) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (agent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(24.dp).background(palette.elevated, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    AgentProviderIcon(
                        providerId = agent.providerId,
                        modifier = Modifier.size(15.dp),
                        tint = if (agent.providerId == null) palette.brandText else Color.Unspecified,
                    )
                }
                Text(agent.name, color = palette.foreground, style = typography.labelLarge)
            }
        }
        MarkdownText(markdown = message, modifier = Modifier.fillMaxWidth(), textColor = palette.foreground)
    }
}

@Composable
private fun ThinkingBlock(text: String) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TranscriptRowShape)
            .background(palette.card, TranscriptRowShape)
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(ChatGlyphs.Brain, contentDescription = null, tint = palette.muted, modifier = Modifier.size(15.dp))
            Text(
                text = stringResource(R.string.chat_thinking),
                style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = palette.muted,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) TroupeIcons.ChevronDown else TroupeIcons.ChevronRight,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(14.dp),
            )
        }
        if (expanded) {
            Text(
                text = text,
                style = typo.bodySmall.copy(fontStyle = FontStyle.Italic),
                color = palette.secondary,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun ToolActivityGroup(calls: List<ChatItem.ToolCall>) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }
    val count = calls.size
    val title = pluralStringResource(
        if (calls.all { it.status == "completed" }) R.plurals.chat_tool_group_completed else R.plurals.chat_tool_group_count,
        count,
        count,
    )
    val disclosureLabel = stringResource(if (expanded) R.string.chat_tool_group_collapse else R.string.chat_tool_group_expand)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TranscriptRowShape)
            .background(palette.card)
            .border(1.dp, palette.border, TranscriptRowShape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = disclosureLabel) { expanded = !expanded }
                .padding(horizontal = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(ChatGlyphs.Layers, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(16.dp))
                Text(title, color = palette.foreground, style = typography.labelLarge, modifier = Modifier.weight(1f))
                if (calls.any { it.status == "failed" }) ToolStatus("failed")
                if (calls.any { it.status == "in_progress" }) TroupeSpinner(size = 14.dp, color = palette.brandText)
                Icon(
                    TroupeIcons.ChevronDown,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(16.dp).rotate(if (expanded) 180f else 0f),
                )
            }
            if (!expanded) {
                val untitled = stringResource(R.string.chat_tool_untitled)
                Text(
                    text = calls.joinToString(" / ", limit = 3, truncated = "…") { it.title.ifBlank { untitled } },
                    style = typography.bodySmall.copy(fontFamily = MonoFamily),
                    color = palette.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        }
        if (expanded) {
            calls.forEach { call ->
                HorizontalDivider(color = palette.hairline)
                ToolCallCard(call)
            }
        }
    }
}

@Composable
private fun ToolCallCard(tool: ChatItem.ToolCall) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val verb = when (tool.kind) {
        "read" -> R.string.chat_tool_kind_read
        "edit" -> R.string.chat_tool_kind_edit
        "delete" -> R.string.chat_tool_kind_delete
        "move" -> R.string.chat_tool_kind_move
        "search" -> R.string.chat_tool_kind_search
        "execute" -> R.string.chat_tool_kind_execute
        "fetch" -> R.string.chat_tool_kind_fetch
        else -> null
    }?.let { stringResource(it) }
    val glyph = when (tool.kind) {
        "read", "move" -> TroupeIcons.FileText
        "edit" -> TroupeIcons.Edit
        "delete" -> TroupeIcons.Trash
        "search" -> TroupeIcons.Search
        "execute" -> TroupeIcons.Terminal
        "fetch" -> TroupeIcons.Link
        else -> TroupeIcons.Wrench
    }
    val title = tool.title.ifBlank { stringResource(R.string.chat_tool_untitled) }
    // ACP titles often repeat the verb ("Read Backoff.kt"): show it bold once, the rest as the mono target.
    val target = when {
        verb == null -> null
        title.startsWith("$verb ", ignoreCase = true) -> title.substring(verb.length).trim()
        title.equals(verb, ignoreCase = true) -> ""
        else -> title
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(glyph, contentDescription = null, tint = palette.muted, modifier = Modifier.size(15.dp))
        if (verb != null && target != null) {
            Text(
                text = verb,
                style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = palette.foreground,
                maxLines = 1,
            )
            Text(
                text = target,
                style = typo.labelMedium.copy(fontFamily = MonoFamily, fontWeight = FontWeight.Normal),
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                text = title,
                style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = palette.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        ToolStatus(tool.status)
    }
}

/** Trailing tool status: green "✓ Done", a brand "Running" pill with a spinner, red "Failed" or muted text. */
@Composable
private fun ToolStatus(status: String?) {
    val palette = TroupeTheme.palette
    val style = TroupeTheme.typography.labelMedium
    when (status) {
        "completed" -> Row(
            modifier = Modifier.heightIn(min = 24.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(TroupeIcons.Check, contentDescription = null, tint = palette.success, modifier = Modifier.size(12.dp))
            Text(stringResource(R.string.chat_tool_completed), style = style, color = palette.success, maxLines = 1)
        }
        "in_progress" -> Row(
            modifier = Modifier
                .heightIn(min = 24.dp)
                .clip(CircleShape)
                .background(palette.glass.fillStrong, CircleShape)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TroupeSpinner(size = 12.dp, color = palette.brandText)
            Text(stringResource(R.string.chat_tool_running), style = style, color = palette.brandText, maxLines = 1)
        }
        "failed" -> Text(
            stringResource(R.string.chat_tool_failed),
            style = style,
            color = palette.error,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        else -> {
            val label = if (status == null || status == "pending") stringResource(R.string.chat_tool_pending) else status
            Text(label, style = style, color = palette.muted, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
        }
    }
}

@Composable
private fun TurnCompleteChip(stopReason: String) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val label = if (stopReason == "end_turn") {
        stringResource(R.string.chat_turn_done)
    } else {
        stringResource(R.string.chat_turn_ended, stopReason)
    }
    Text(
        text = label,
        style = typo.labelSmall,
        color = palette.muted,
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
private fun PlanProgressStrip(entries: List<PlanEntry>) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var expanded by rememberSaveable { mutableStateOf(false) }
    val doneCount = entries.count { it.status == "completed" }
    val running = entries.firstOrNull { it.status == "in_progress" }
    val next = entries.firstOrNull { it.status != "completed" }
    val current = running ?: next ?: entries.last()
    val currentStep = if (doneCount == entries.size) entries.size else entries.indexOf(current) + 1
    val countDescription = stringResource(R.string.chat_plan_progress_description, doneCount, entries.size)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(ChatGlyphs.ListChecks, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(15.dp))
            Text(
                text = current.content,
                style = typo.bodySmall,
                color = palette.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier.width(60.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.take(6).forEach { entry ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                when (entry.status) {
                                    "completed" -> palette.success
                                    "in_progress" -> palette.brandText
                                    else -> palette.border
                                },
                            ),
                    )
                }
            }
            Text(
                text = "$currentStep / ${entries.size}",
                style = typo.labelMedium.copy(fontFamily = MonoFamily),
                color = palette.muted,
                modifier = Modifier.semantics { contentDescription = countDescription },
            )
        }
        HorizontalDivider(color = palette.border)
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .glass(GlassRadius.Group, highlight = false)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                entries.forEach { entry ->
                    val color = when (entry.status) {
                        "completed" -> palette.success
                        "in_progress" -> palette.brandText
                        else -> palette.muted
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusDot(color = color, size = 6.dp)
                        Text(text = entry.content, style = typo.bodySmall, color = palette.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalDock(
    requests: List<PendingRequest>,
    answering: Set<String>,
    enabled: Boolean,
    onRespondPermission: (request: PendingRequest.Permission, optionId: String) -> Unit,
    onAnswerQuestion: (question: PendingRequest.Question, values: List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    val typo = TroupeTheme.typography
    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        requests.forEach { req ->
            key(req.id) {
                val busy = req.id in answering
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(glass.warningTint.compositeOver(palette.card))
                        .border(1.dp, glass.warningEdge, cardShape)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (req is PendingRequest.Permission) ChatGlyphs.ShieldAlert else TroupeIcons.MessageSquare,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(
                                if (req is PendingRequest.Permission) R.string.chat_permission_label else R.string.chat_question_label,
                            ),
                            style = typo.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.warning,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        if (busy) {
                            TroupeSpinner(size = 14.dp, color = palette.warning)
                        } else {
                            Text(
                                text = stringResource(R.string.chat_permission_awaiting),
                                style = typo.labelSmall,
                                color = palette.muted,
                            )
                        }
                    }
                    when (req) {
                        is PendingRequest.Permission -> PermissionRequestContent(req, enabled, busy) { optionId ->
                            onRespondPermission(req, optionId)
                        }

                        is PendingRequest.Question -> {
                            Text(
                                text = req.question.ifBlank { stringResource(R.string.chat_question_title) },
                                style = typo.bodyMedium,
                                color = palette.foreground,
                            )
                            var selectedValue by rememberSaveable { mutableStateOf("") }
                            if (req.options.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    req.options.forEach { opt ->
                                        val picked = selectedValue == opt.value
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 44.dp)
                                                .glass(
                                                    GlassRadius.Row,
                                                    fill = if (picked) glass.fillPressed else glass.fill,
                                                    edge = if (picked) palette.brandText else glass.edge,
                                                    highlight = picked,
                                                )
                                                .selectable(selected = picked, enabled = enabled && !busy, role = Role.RadioButton) {
                                                    selectedValue = opt.value
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column {
                                                Text(opt.label, style = typo.labelLarge, color = palette.foreground)
                                                if (!opt.description.isNullOrBlank()) {
                                                    Text(opt.description, style = typo.bodySmall, color = palette.muted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            if (req.allowFreeText || req.options.isEmpty()) {
                                OutlinedTextField(
                                    value = selectedValue,
                                    onValueChange = { selectedValue = it },
                                    label = { Text(stringResource(R.string.chat_answer_label)) },
                                    singleLine = false,
                                    textStyle = typo.bodyLarge,
                                    shape = GlassRadius.Field,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = palette.brandText,
                                        unfocusedBorderColor = glass.edge,
                                        focusedTextColor = palette.foreground,
                                        unfocusedTextColor = palette.foreground,
                                        focusedLabelColor = palette.brandText,
                                        unfocusedLabelColor = palette.muted,
                                    ),
                                )
                            }
                            TroupeButton(
                                text = stringResource(R.string.chat_answer_send),
                                onClick = { onAnswerQuestion(req, listOf(selectedValue)) },
                                enabled = enabled && !busy && selectedValue.isNotBlank(),
                                loading = busy,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRequestContent(
    request: PendingRequest.Permission,
    enabled: Boolean,
    busy: Boolean,
    onRespond: (String) -> Unit,
) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    Text(
        text = request.title.ifBlank { stringResource(R.string.chat_permission_title) },
        style = typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        color = palette.foreground,
    )
    request.command?.takeUnless { it == request.title }?.let { command ->
        Text(
            text = command,
            style = typography.bodySmall.copy(fontFamily = MonoFamily, lineHeight = 19.sp),
            color = palette.foreground,
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }

    val options = remember(request.options) {
        request.options.sortedBy { option ->
            when (option.kind) {
                "reject_once" -> 0
                "allow_once" -> 1
                "allow_always" -> 2
                else -> 3
            }
        }
    }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (options.size <= 3 && maxWidth >= 280.dp && fontScale <= 1.3f) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { option ->
                    DecisionButton(
                        option = option,
                        enabled = enabled && !busy,
                        onClick = { onRespond(option.optionId) },
                        modifier = Modifier.weight(if (option.kind == "reject_once") 0.8f else 1.1f),
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { option ->
                    DecisionButton(
                        option = option,
                        enabled = enabled && !busy,
                        onClick = { onRespond(option.optionId) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DecisionButton(option: PermissionOption, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TroupeButton(
        onClick = onClick,
        modifier = modifier,
        variant = if (option.kind == "allow_once") TroupeButtonVariant.Default else TroupeButtonVariant.Secondary,
        enabled = enabled,
        minHeight = 48.dp,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Text(
            text = option.name,
            style = TroupeTheme.typography.labelLarge,
            color = LocalContentColor.current,
            textAlign = TextAlign.Center,
        )
    }
}

/** Lucide glyphs the chat screens need that `TroupeIcons` does not carry (24x24, stroke 2, round caps). */
internal object ChatGlyphs {
    private fun lucide(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Brain: ImageVector by lazy {
        lucide(
            "Brain",
            "M12 5a3 3 0 1 0-5.997.125 4 4 0 0 0-2.526 5.77 4 4 0 0 0 .556 6.588A4 4 0 1 0 12 18Z",
            "M12 5a3 3 0 1 1 5.997.125 4 4 0 0 1 2.526 5.77 4 4 0 0 1-.556 6.588A4 4 0 1 1 12 18Z",
            "M15 13a4.5 4.5 0 0 1-3-4 4.5 4.5 0 0 1-3 4",
            "M17.599 6.5a3 3 0 0 0 .399-1.375",
            "M6.003 5.125A3 3 0 0 0 6.401 6.5",
            "M3.477 10.896a4 4 0 0 1 .585-.396",
            "M19.938 10.5a4 4 0 0 1 .585.396",
            "M6 18a4 4 0 0 1-1.967-.516",
            "M19.967 17.484A4 4 0 0 1 18 18",
        )
    }

    val ListChecks: ImageVector by lazy {
        lucide("ListChecks", "m3 17 2 2 4-4", "m3 7 2 2 4-4", "M13 6h8", "M13 12h8", "M13 18h8")
    }

    val Layers: ImageVector by lazy {
        lucide("Layers", "M12 2 22 7 12 12 2 7Z", "m2 12 10 5 10-5", "m2 17 10 5 10-5")
    }

    val ShieldAlert: ImageVector by lazy {
        lucide(
            "ShieldAlert",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            "M12 8v4",
            "M12 16h.01",
        )
    }

    val Monitor: ImageVector by lazy {
        lucide("Monitor", "M4 3h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M8 21h8", "M12 17v4")
    }
}
