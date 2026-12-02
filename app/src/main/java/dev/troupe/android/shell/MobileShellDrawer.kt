package dev.troupe.android.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.attention.chatName
import dev.troupe.android.chat.protocol.SessionSummary
import dev.troupe.android.core.theme.TroupeColors
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.FadeEndText
import dev.troupe.android.core.ui.SheetSearchField
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.workspace.MobileSection
import dev.troupe.android.workspace.SessionLiveState
import dev.troupe.android.workspace.WorkspaceShellState
import dev.troupe.android.workspace.WorkspaceTab
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val DrawerRowShape = RoundedCornerShape(10.dp)
private val DrawerListPadding = PaddingValues(top = 9.dp, bottom = 8.dp)
private val DrawerListGap = Arrangement.spacedBy(2.dp)

@Composable
fun MobileShellDrawer(
    state: WorkspaceShellState,
    initialSection: MobileSection,
    githubContent: @Composable (onNavigate: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenChat: (sessionId: String, title: String?, projectId: String?) -> Unit,
    onNewChat: () -> Unit,
    onNewQuickChat: () -> Unit,
    onOpenTerminal: (terminalId: String, title: String?) -> Unit,
    onNewTerminal: () -> Unit,
    onKillTerminal: (terminalId: String) -> Unit,
    onOpenEditor: (filePath: String) -> Unit,
    onCloseEditor: (tabId: String) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onOpenGitHistory: () -> Unit,
    onOpenAutomations: () -> Unit,
    onSectionChanged: (MobileSection) -> Unit = {},
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var section by remember(initialSection) { mutableStateOf(initialSection) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(section) {
        // Only Chats shows the search field: a query must not go on filtering the others unseen.
        query = ""
        onSectionChanged(section)
    }

    val activeProject = state.activeProject
    val projectAccent = activeProject?.color?.let(TroupeColors::project) ?: palette.brand
    val activeTab = state.workspace.activeTab
    val activeSessionId = (activeTab as? WorkspaceTab.AgentChat)?.sessionId
    TroupeMobileSheet(
        title = stringResource(R.string.workspace_switcher_title),
        onDismiss = onDismiss,
        scrollable = false,
        heightFraction = 0.88f,
    ) {
        Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.elevated)
                        .border(1.dp, palette.hairline, RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) {
                            onDismiss()
                            onOpenProjects()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(projectAccent.copy(alpha = 0.20f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TroupeIcons.Folder, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeProject?.name ?: stringResource(R.string.shell_no_project),
                            style = typo.titleMedium,
                            color = palette.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val server = state.activeServer
                        if (server != null) {
                            Text(
                                text = listOfNotNull(
                                    server.name,
                                    state.activeWorktreePath?.takeUnless { it == activeProject?.path }
                                        ?.trimEnd('/', '\\')?.substringAfterLast('/')?.substringAfterLast('\\'),
                                ).joinToString(" / "),
                                style = typo.bodySmall,
                                color = palette.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = TroupeIcons.ChevronDown,
                        contentDescription = null,
                        tint = palette.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }

            val indicatorPosition by animateFloatAsState(
                targetValue = section.ordinal.toFloat(),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 650f),
                label = "workspace-section-indicator",
            )
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
            ) {
                HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = palette.hairline)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    DrawerSectionTab(
                        icon = TroupeIcons.MessageSquare,
                        contentDescription = stringResource(R.string.project_tab_chats),
                        selected = section == MobileSection.Chats,
                        onClick = { section = MobileSection.Chats },
                    )
                    DrawerSectionTab(
                        icon = TroupeIcons.Terminal,
                        contentDescription = stringResource(R.string.project_tab_terminals),
                        selected = section == MobileSection.Terminals,
                        onClick = { section = MobileSection.Terminals },
                    )
                    DrawerSectionTab(
                        icon = TroupeIcons.FileCode,
                        contentDescription = stringResource(R.string.shell_section_editors),
                        selected = section == MobileSection.Editors,
                        onClick = { section = MobileSection.Editors },
                    )
                    DrawerSectionTab(
                        icon = TroupeIcons.Github,
                        contentDescription = stringResource(R.string.shell_section_github),
                        selected = section == MobileSection.Github,
                        onClick = { section = MobileSection.Github },
                    )
                }
                val slotWidth = maxWidth / MobileSection.entries.size
                val indicatorWidth = 24.dp
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .offset {
                            val center = slotWidth.toPx() * (indicatorPosition + 0.5f)
                            IntOffset((center - indicatorWidth.toPx() / 2).roundToInt(), 0)
                        }
                        .size(width = indicatorWidth, height = 3.dp)
                        .background(palette.brand, RoundedCornerShape(2.dp)),
                )
            }

            // Search box: Troupe has one for Chats only.
            if (section == MobileSection.Chats) {
                SheetSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.shell_search_chats),
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (section) {
                    MobileSection.Chats -> {
                        val resources = LocalResources.current
                        val untitledLabel = stringResource(R.string.chats_untitled)
                        val filteredAttention = if (query.isBlank()) {
                            state.attentionItems
                        } else {
                            state.attentionItems.filter { item ->
                                val displayed = chatName(item.projectName, item.sessionTitle).let {
                                    resources.getString(it.res, *it.args.toTypedArray())
                                }
                                displayed.contains(query, ignoreCase = true) ||
                                    item.sessionTitle.orEmpty().contains(query, ignoreCase = true) ||
                                    item.projectName.orEmpty().contains(query, ignoreCase = true)
                            }
                        }
                        val activeSession = state.sessions.firstOrNull { it.sessionId == activeSessionId }
                            ?: (activeTab as? WorkspaceTab.AgentChat)?.let {
                                SessionSummary(sessionId = it.sessionId, projectId = activeProject?.id, title = it.title)
                            }
                        val projectSessions = state.sessions.filter { s ->
                            val displayedTitle = s.title?.takeIf { it.isNotBlank() } ?: untitledLabel
                            s.sessionId != activeSessionId &&
                                (s.isQuick || activeProject == null || s.projectId == activeProject.id || s.projectId == null) &&
                                (query.isBlank() || displayedTitle.contains(query, ignoreCase = true))
                        }
                        val current = activeSession?.takeIf { session ->
                            filteredAttention.none { it.sessionId == session.sessionId } &&
                                (query.isBlank() || (session.title ?: untitledLabel).contains(query, ignoreCase = true))
                        }
                        val nothingToList = filteredAttention.isEmpty() && current == null && projectSessions.isEmpty()
                        if (nothingToList && query.isNotBlank()) {
                            DrawerEmptyState(text = stringResource(R.string.recents_no_match))
                        } else {
                            // Re-read every minute, so an open drawer follows the day changing.
                            var now by remember { mutableStateOf(System.currentTimeMillis()) }
                            LaunchedEffect(Unit) {
                                while (true) {
                                    delay(60_000)
                                    now = System.currentTimeMillis()
                                }
                            }
                            val (quick, recent) = projectSessions.sortedByDescending { it.recentsAt }.partition { it.isQuick }
                            val newQuickChat: (() -> Unit)? = if (state.viewOnly) {
                                null
                            } else {
                                {
                                    onDismiss()
                                    onNewQuickChat()
                                }
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = DrawerListGap,
                                contentPadding = DrawerListPadding,
                            ) {
                                if (nothingToList) {
                                    item(key = "empty") {
                                        Text(
                                            text = stringResource(R.string.shell_empty_chats),
                                            style = typo.bodyMedium,
                                            color = palette.muted,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                                        )
                                    }
                                }
                                if (filteredAttention.isNotEmpty()) {
                                    item(key = "attention_section") {
                                        dev.troupe.android.attention.AttentionSection(
                                            items = filteredAttention,
                                            onOpen = { item ->
                                                onDismiss()
                                                onOpenChat(item.sessionId, item.sessionTitle, item.projectId)
                                            },
                                        )
                                    }
                                }
                                if (current != null) {
                                    item(key = "group_current") {
                                        RecentsHeader(title = stringResource(R.string.workspace_current_session), onAdd = null)
                                    }
                                    item(key = current.sessionId) {
                                        ChatRecentsRow(
                                            session = current,
                                            time = recentsTime(current.recentsAt, now),
                                            isActive = true,
                                            liveState = state.liveState(current),
                                            agentName = state.agentName(current),
                                            onClick = onDismiss,
                                        )
                                    }
                                }
                                if (recent.isNotEmpty()) item(key = "group_recent") {
                                    RecentsHeader(title = stringResource(R.string.workspace_recent_sessions), onAdd = null)
                                }
                                items(recent, key = { it.sessionId }) { session ->
                                    ChatRecentsRow(session, recentsTime(session.recentsAt, now), false, state.liveState(session), state.agentName(session)) {
                                        onDismiss()
                                        onOpenChat(session.sessionId, session.title, session.projectId)
                                    }
                                }
                                if (quick.isNotEmpty() || query.isBlank()) {
                                    item(key = "group_quick") {
                                        RecentsHeader(title = stringResource(R.string.recents_quick), onAdd = newQuickChat)
                                    }
                                }
                                items(quick, key = { it.sessionId }) { session ->
                                    ChatRecentsRow(session, recentsTime(session.recentsAt, now), false, state.liveState(session), state.agentName(session)) {
                                        onDismiss()
                                        onOpenChat(session.sessionId, session.title, session.projectId)
                                    }
                                }
                            }
                        }
                    }

                    MobileSection.Terminals -> {
                        val terminals = state.terminals.filter { t ->
                            val label = state.terminalNames[t.id] ?: t.shell.substringAfterLast('/')
                            query.isBlank() || label.contains(query, ignoreCase = true) || t.cwd.contains(query, ignoreCase = true)
                        }
                        if (terminals.isEmpty()) {
                            DrawerEmptyState(
                                text = if (state.viewOnly) {
                                    stringResource(R.string.terminals_view_only)
                                } else {
                                    stringResource(R.string.terminals_empty)
                                },
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = DrawerListGap,
                                contentPadding = DrawerListPadding,
                            ) {
                                items(terminals, key = { it.id }) { terminal ->
                                    val label = state.terminalNames[terminal.id] ?: terminal.shell.substringAfterLast('/')
                                    val isCurrent = (activeTab as? WorkspaceTab.Terminal)?.terminalId == terminal.id
                                    DrawerRowCard(
                                        active = isCurrent,
                                        onClick = {
                                            onDismiss()
                                            onOpenTerminal(terminal.id, label)
                                        },
                                    ) {
                                        Icon(
                                            imageVector = TroupeIcons.Terminal,
                                            contentDescription = null,
                                            tint = palette.muted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            FadeEndText(text = label, style = typo.bodyMedium, color = palette.foreground)
                                            FadeEndText(
                                                text = if (terminal.hasLiveAttachment) {
                                                    "${terminal.cwd} · ${stringResource(R.string.terminals_open_elsewhere)}"
                                                } else {
                                                    terminal.cwd
                                                },
                                                style = typo.bodySmall,
                                                color = palette.muted,
                                            )
                                        }
                                        if (!state.viewOnly) {
                                            var confirmKill by remember(terminal.id) { mutableStateOf(false) }
                                            TroupeIconButton(
                                                icon = TroupeIcons.Trash,
                                                contentDescription = stringResource(R.string.terminals_kill),
                                                onClick = { confirmKill = true },
                                                iconSize = 16.dp,
                                                contentColor = palette.muted,
                                            )
                                            if (confirmKill) {
                                                androidx.compose.material3.AlertDialog(
                                                    onDismissRequest = { confirmKill = false },
                                                    containerColor = palette.popover,
                                                    titleContentColor = palette.foreground,
                                                    textContentColor = palette.secondary,
                                                    title = { Text(stringResource(R.string.terminals_kill)) },
                                                    text = { Text(stringResource(R.string.terminals_kill_confirm)) },
                                                    confirmButton = {
                                                        androidx.compose.material3.TextButton(
                                                            onClick = {
                                                                confirmKill = false
                                                                onKillTerminal(terminal.id)
                                                            },
                                                        ) {
                                                            Text(stringResource(R.string.terminals_kill), color = palette.error)
                                                        }
                                                    },
                                                    dismissButton = {
                                                        androidx.compose.material3.TextButton(onClick = { confirmKill = false }) {
                                                            Text(stringResource(R.string.terminals_cancel), color = palette.foreground)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    MobileSection.Editors -> {
                        val editors = state.workspace.tabs.filterIsInstance<WorkspaceTab.Editor>().filter { tab ->
                            query.isBlank() || tab.filePath.contains(query, ignoreCase = true)
                        }
                        if (editors.isEmpty()) {
                            DrawerEmptyState(text = stringResource(R.string.shell_empty_editors))
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = DrawerListGap,
                                contentPadding = DrawerListPadding,
                            ) {
                                items(editors, key = { it.id }) { tab ->
                                    val isCurrent = activeTab?.id == tab.id
                                    val fileName = tab.filePath.substringAfterLast('/')
                                    DrawerRowCard(
                                        active = isCurrent,
                                        onClick = {
                                            onDismiss()
                                            onOpenEditor(tab.filePath)
                                        },
                                    ) {
                                        Icon(
                                            imageVector = TroupeIcons.FileCode,
                                            contentDescription = null,
                                            tint = palette.muted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            FadeEndText(text = fileName, style = typo.bodyMedium, color = palette.foreground)
                                            FadeEndText(text = tab.filePath, style = typo.bodySmall, color = palette.muted)
                                        }
                                        TroupeIconButton(
                                            icon = TroupeIcons.Close,
                                            contentDescription = stringResource(R.string.shell_close_tab),
                                            onClick = { onCloseEditor(tab.id) },
                                            iconSize = 16.dp,
                                            contentColor = palette.muted,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MobileSection.Github -> {
                        githubContent(onDismiss)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                HorizontalDivider(color = palette.hairline)
                val primaryModifier = Modifier.fillMaxWidth()
                when (section) {
                    MobileSection.Chats -> TroupeButton(
                        text = stringResource(R.string.shell_new_chat),
                        icon = TroupeIcons.Plus,
                        onClick = {
                            onDismiss()
                            onNewChat()
                        },
                        enabled = !state.viewOnly,
                        minHeight = 48.dp,
                        modifier = primaryModifier,
                        shape = RoundedCornerShape(12.dp),
                    )
                    MobileSection.Terminals -> TroupeButton(
                        text = stringResource(R.string.terminals_new),
                        icon = TroupeIcons.Plus,
                        onClick = {
                            onDismiss()
                            onNewTerminal()
                        },
                        enabled = activeProject != null && !state.viewOnly,
                        minHeight = 48.dp,
                        modifier = primaryModifier,
                        shape = RoundedCornerShape(12.dp),
                    )
                    MobileSection.Editors -> TroupeButton(
                        text = stringResource(R.string.shell_browse_files),
                        icon = TroupeIcons.Folder,
                        onClick = {
                            onDismiss()
                            onOpenFiles()
                        },
                        enabled = activeProject?.path != null,
                        minHeight = 48.dp,
                        modifier = primaryModifier,
                        shape = RoundedCornerShape(12.dp),
                    )
                    MobileSection.Github -> Unit
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DrawerShortcut(
                        icon = TroupeIcons.Settings,
                        label = stringResource(R.string.shell_footer_settings),
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                    )
                    DrawerShortcut(
                        icon = TroupeIcons.Camera,
                        label = stringResource(R.string.shell_footer_snapshots),
                        onClick = {
                            onDismiss()
                            onOpenSnapshots()
                        },
                        enabled = activeProject != null,
                    )
                    DrawerShortcut(
                        icon = TroupeIcons.History,
                        label = stringResource(R.string.shell_git_history),
                        onClick = {
                            onDismiss()
                            onOpenGitHistory()
                        },
                        enabled = activeProject?.path != null,
                    )
                    DrawerShortcut(
                        icon = ZapIcon,
                        label = stringResource(R.string.shell_automations),
                        onClick = {
                            onDismiss()
                            onOpenAutomations()
                        },
                        enabled = activeProject != null,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.DrawerSectionTab(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = TroupeTheme.palette
    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        val tint = if (selected) palette.brandText else palette.muted
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(contentDescription, color = tint, style = TroupeTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun DrawerRowCard(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = TroupeTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(DrawerRowShape)
            .background(if (active) palette.brand.copy(alpha = 0.14f) else palette.elevated)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun ChatRecentsRow(
    session: SessionSummary,
    time: RecentsTime?,
    isActive: Boolean,
    liveState: SessionLiveState,
    agentName: String?,
    onClick: () -> Unit,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val (status, tint) = when (liveState) {
        SessionLiveState.Running -> R.string.workspace_session_running to palette.success
        SessionLiveState.NeedsYou -> R.string.workspace_needs_attention to palette.warning
        SessionLiveState.Error -> R.string.workspace_session_stopped to palette.error
        SessionLiveState.Idle -> if (session.status == "closed") R.string.workspace_session_stopped to palette.muted
        else if (isActive || session.status == "active") R.string.workspace_session_open to palette.brandText
        else null to palette.muted
    }
    val timestamp = when (time) {
        is RecentsTime.Clock -> time.time
        is RecentsTime.Yesterday -> stringResource(R.string.recents_yesterday_at, time.time)
        is RecentsTime.Date -> time.date
        null -> null
    }
    val identity = listOfNotNull(agentName, timestamp).joinToString(" / ")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(if (isActive) Modifier.clip(DrawerRowShape).background(palette.brand.copy(alpha = 0.12f)) else Modifier)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.selected = isActive }
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(TroupeIcons.MessageSquare, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                FadeEndText(session.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chats_untitled),
                    style = typo.bodyMedium, color = palette.foreground)
                if (identity.isNotEmpty()) {
                    FadeEndText(identity, style = typo.bodySmall, color = palette.muted)
                }
            }
            if (status != null) {
            Text(
                text = stringResource(status),
                style = typo.bodySmall,
                color = tint,
                maxLines = 1,
            )
            }
        }
        if (!isActive) HorizontalDivider(color = palette.hairline)
    }
}

private fun WorkspaceShellState.liveState(session: SessionSummary): SessionLiveState =
    sessionStates[session.sessionId] ?: when {
        attentionItems.any { it.sessionId == session.sessionId } -> SessionLiveState.NeedsYou
        session.turnActive == true -> SessionLiveState.Running
        session.status == "error" -> SessionLiveState.Error
        else -> SessionLiveState.Idle
    }

private fun WorkspaceShellState.agentName(session: SessionSummary): String? {
    val namespace = session.stableAgentNamespace ?: return null
    return agentSetup.launchable.firstOrNull { "config:${it.configId}" == namespace || it.templateId == namespace }?.name
}

/** A group label of the chat list (TODAY, QUICK CHATS…); "Quick chats" carries the button that starts one. */
@Composable
private fun RecentsHeader(title: String, onAdd: (() -> Unit)?) {
    val palette = TroupeTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (onAdd != null) 44.dp else 0.dp)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = TroupeTheme.typography.labelLarge, color = palette.muted, modifier = Modifier.weight(1f))
        if (onAdd != null) {
            TroupeIconButton(
                icon = TroupeIcons.Plus,
                contentDescription = stringResource(R.string.recents_new_quick),
                onClick = onAdd,
                iconSize = 16.dp,
                contentColor = palette.muted,
            )
        }
    }
}

/** A footer shortcut: 18dp icon over a 12sp Medium label, one quarter of the row, 56dp tall. */
@Composable
private fun RowScope.DrawerShortcut(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val tint = if (enabled) palette.secondary else palette.disabledForeground
    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            style = typo.bodySmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DrawerEmptyState(text: String) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    Box(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = typo.bodyMedium,
            color = palette.muted,
        )
    }
}

/** Lucide `zap` (24×24, stroke 2, round caps): the Automations shortcut. */
private val ZapIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Zap", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        addPath(
            pathData = addPathNodes(
                "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 " +
                    ".78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
            ),
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}
