package dev.troupe.android.chat.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.troupe.android.R
import dev.troupe.android.agents.AgentProviderIcon
import dev.troupe.android.agents.AgentConfig
import dev.troupe.android.agents.AgentSetupState
import dev.troupe.android.agents.ChatLaunchFailure
import dev.troupe.android.agents.LaunchResult
import dev.troupe.android.agents.PreparedChat
import dev.troupe.android.agents.launchChat
import dev.troupe.android.agents.prepareChat
import dev.troupe.android.chat.composer.ComposerV2
import dev.troupe.android.chat.net.ChatConnection
import dev.troupe.android.chat.protocol.ChatFrame
import dev.troupe.android.chat.protocol.ChatErrorCodes
import dev.troupe.android.chat.protocol.SessionControl
import dev.troupe.android.chat.protocol.SessionControlKind
import dev.troupe.android.chat.protocol.SessionControls
import dev.troupe.android.core.net.ApiResult
import dev.troupe.android.core.net.ConnectionState
import dev.troupe.android.core.protocol.Project
import dev.troupe.android.core.theme.TroupeColors
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeEaseOut
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.servers.PairedServer
import dev.troupe.android.terminal.UiMessage
import dev.troupe.android.workspace.AgentDescriptor
import dev.troupe.android.worktree.WorktreeApi
import dev.troupe.android.worktree.WorktreeInfo
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.util.UUID

private data class LauncherControlWrite(val id: String, val control: SessionControl, val value: JsonPrimitive)

private class LauncherOptions {
    var chat by mutableStateOf<PreparedChat?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<UiMessage?>(null)
    var write by mutableStateOf<LauncherControlWrite?>(null)
    val updating get() = write?.control?.id
    var active = true
}

/**
 * Starts a Session in a Project worktree or opens a Quick Chat if no Project is selected.
 */
@Composable
fun ChatStartView(
    server: PairedServer?,
    project: Project?,
    activeWorktreePath: String?,
    agentSetup: AgentSetupState,
    viewOnly: Boolean,
    connection: ChatConnection?,
    worktreeApi: WorktreeApi,
    tokenProvider: suspend () -> String?,
    onSelectWorktree: (projectId: String, path: String) -> Unit,
    onSelectAgent: (configId: String) -> Unit,
    onSaveAgent: suspend (AgentConfig) -> Boolean,
    onSetUpAgents: () -> Unit,
    onSessionCreated: (sessionId: String, title: String) -> Unit,
    onOpenFiles: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    settingsVisible: Boolean = false,
    onDismissSettings: (() -> Unit)? = null,
    onWriteRefusal: (String?) -> Unit = {},
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val unsupportedPreparation = stringResource(R.string.chat_launch_settings_unsupported)
    val scope = rememberCoroutineScope()

    var draft by remember(server?.id, project?.id) { mutableStateOf("") }
    var worktrees by remember(project?.id) { mutableStateOf<List<WorktreeInfo>>(emptyList()) }
    /** Null until `worktree/list` answered; a failed call other than "not a repository" counts as a repository. */
    var isGitProject by remember(project?.id) { mutableStateOf<Boolean?>(null) }
    var creating by remember { mutableStateOf(false) }
    var launchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showNewWorktreeSheet by remember { mutableStateOf(false) }
    var worktreePickerOpen by remember(project?.id) { mutableStateOf(false) }
    var localAgentId by remember(server?.id, project?.id) { mutableStateOf<String?>(null) }
    var launchSettingsFromLauncher by remember { mutableStateOf(false) }
    var inspectOptions by remember { mutableStateOf(false) }
    var retryPreparation by remember { mutableStateOf(0) }
    val agents = agentSetup.launchable.map { AgentDescriptor(it.id, it.name, it.configId, it.templateId) }
    val selectedAgent = agentSetup.launchable.firstOrNull { it.id == localAgentId } ?: agentSetup.selected
    val cwd = (activeWorktreePath ?: project?.path)?.takeIf { it.isNotBlank() }
    val options = remember(connection, selectedAgent, project?.id, cwd, viewOnly) { LauncherOptions() }
    val connectionState = connection?.state?.collectAsStateWithLifecycle()?.value

    DisposableEffect(options) {
        onDispose {
            options.active = false
            options.chat?.let { connection?.disposePreparation(it) }
        }
    }

    LaunchedEffect(settingsVisible, launchSettingsFromLauncher) {
        if (settingsVisible || launchSettingsFromLauncher) inspectOptions = true
    }

    LaunchedEffect(options, inspectOptions, retryPreparation) {
        if (!inspectOptions || viewOnly || options.chat != null || options.loading) return@LaunchedEffect
        val conn = connection ?: return@LaunchedEffect
        val config = selectedAgent ?: return@LaunchedEffect
        options.loading = true
        options.error = null
        options.notice = null
        try {
            if (!onSaveAgent(config)) throw ChatLaunchFailure("Could not save ${config.name} on the server.")
            withContext(NonCancellable) {
                val chat = prepareChat(conn.socket, config, project?.id.takeIf { cwd != null }, cwd)
                if (options.active) options.chat = chat else conn.disposePreparation(chat)
            }
        } catch (e: IOException) {
            options.error = e.message
            if (e is ChatLaunchFailure) onWriteRefusal(e.code)
        } finally {
            options.loading = false
        }
    }

    val preparedId = options.chat?.sessionId
    LaunchedEffect(connection, options, preparedId) {
        val conn = connection ?: return@LaunchedEffect
        if (preparedId == null) return@LaunchedEffect
        var lastSeq = 0L
        var logEpoch: String? = null
        launch(start = CoroutineStart.UNDISPATCHED) {
            conn.socket.frames.collect { frame ->
                val chat = options.chat ?: return@collect
                when (frame) {
                    is ChatFrame.Event -> if (frame.sid == preparedId && frame.seq > lastSeq) {
                        lastSeq = frame.seq
                        options.chat = chat.copy(controls = chat.controls.apply(frame))
                    }
                    is ChatFrame.Reply -> {
                        val write = options.write?.takeIf { it.id == frame.commandId } ?: return@collect
                        if (frame.ok) {
                            options.chat = chat.copy(controls = chat.controls.acknowledged(write.control, write.value, frame.payload))
                        } else {
                            onWriteRefusal(frame.code)
                            options.notice = frame.message?.let { UiMessage(R.string.chat_action_failed, it) }
                                ?: UiMessage(R.string.session_control_update_failed)
                        }
                        options.write = null
                    }
                    else -> Unit
                }
            }
        }
        conn.generation.collect { generation ->
            if (generation <= 0) return@collect
            try {
                val replay = conn.socket.request("subscribe", buildJsonObject {
                    put("sessionId", preparedId)
                    put("lastSeq", lastSeq)
                    logEpoch?.let { put("logEpoch", it) }
                })
                // Ephemeral sessions can accept live subscriptions before the
                // server has a replayable log or a durable snapshot for them.
                val reply = if (!replay.ok && replay.code == ChatErrorCodes.STALE) {
                    conn.socket.request("subscribe", buildJsonObject { put("sessionId", preparedId) })
                } else replay
                if (reply.ok) {
                    logEpoch = ((reply.payload as? JsonObject)
                        ?.get("logEpoch") as? JsonPrimitive)?.content
                } else if (reply.code == ChatErrorCodes.NOT_FOUND) {
                    options.chat?.let(conn::disposePreparation)
                    options.chat = null
                    options.write = null
                    options.error = reply.message
                }
            } catch (_: IOException) {
                // The next connection generation renews the subscription.
            }
        }
    }

    fun setControl(control: SessionControl, value: JsonPrimitive) {
        val conn = connection ?: return
        val chat = options.chat ?: return
        val current = chat.controls.available.firstOrNull { it.id == control.id && it.source == control.source } ?: return
        if (viewOnly || connectionState != ConnectionState.Connected || options.updating != null ||
            current.current == value || current.choices.none { it.value == value }
        ) return
        val write = LauncherControlWrite(UUID.randomUUID().toString(), current, value)
        options.write = write
        options.notice = null
        scope.launch {
            try {
                conn.socket.requestOrdered(
                    current.source.command,
                    current.payload(chat.agent.id, chat.sessionId, value),
                    write.id,
                )
            } catch (_: IOException) {
                if (options.write == write) {
                    options.write = null
                    options.notice = UiMessage(R.string.session_control_update_failed)
                }
            }
        }
    }

    LaunchedEffect(server?.id, project?.path) {
        val srv = server ?: return@LaunchedEffect
        val path = project?.path ?: return@LaunchedEffect
        val token = tokenProvider()
        val res = worktreeApi.list(srv.address, token, path)
        when (res) {
            is ApiResult.Ok -> {
                worktrees = res.value
                isGitProject = res.value.isNotEmpty()
            }
            is ApiResult.ServerError -> isGitProject = res.code != "NOT_A_GIT_REPO"
            else -> isGitProject = true
        }
    }

    fun cancelLaunch() {
        launchJob?.cancel()
        launchJob = null
        creating = false
    }

    fun launchNewChat() {
        val conn = connection ?: return
        val prompt = draft.trim()
        if (prompt.isEmpty() || creating || viewOnly || options.loading || options.updating != null) return
        val config = selectedAgent ?: return onSetUpAgents()
        creating = true
        error = null
        launchJob = scope.launch {
            try {
                val prepared = options.chat
                val result = if (prepared != null) {
                    prepared.promote(conn.socket)
                    val acknowledged = options.chat ?: prepared
                    acknowledged.send(conn.socket, prompt)
                    conn.handOffLaunch(acknowledged)
                    options.chat = null
                    LaunchResult.Started(acknowledged.sessionId, acknowledged.agent.id)
                } else if (onSaveAgent(config)) {
                    launchChat(conn.socket, config, if (cwd != null) project?.id else null, cwd, prompt)
                } else {
                    LaunchResult.Failed("Could not save ${config.name} on the server.")
                }
                when (result) {
                    is LaunchResult.Started -> {
                        draft = ""
                        onSessionCreated(result.sessionId, prompt.take(48))
                    }
                    is LaunchResult.Failed -> error = result.message
                }
            } catch (e: IOException) {
                error = e.message ?: "Could not reach server."
                if (e is ChatLaunchFailure) {
                    onWriteRefusal(e.code)
                    if (e.code == ChatErrorCodes.NOT_FOUND || e.code == ChatErrorCodes.STALE) {
                        options.chat?.let(conn::disposePreparation)
                        options.chat = null
                    } else if (e.code == ChatErrorCodes.UNSUPPORTED && options.chat != null) {
                        options.chat?.let(conn::disposePreparation)
                        options.chat = null
                        options.error = unsupportedPreparation
                        error = unsupportedPreparation
                    }
                }
            } finally {
                creating = false
                launchJob = null
            }
        }
    }

    val needsAgent = agentSetup.loaded && selectedAgent == null && !viewOnly
    Column(
        // Transparent: the workspace shell paints the ambient light field behind this pane.
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ChatLaunchHero(project)
            if (viewOnly) {
                Text(stringResource(R.string.chat_view_only), style = typo.bodySmall, color = palette.mutedForeground)
            }
            error?.let { Text(it, style = typo.bodySmall, color = palette.destructive) }

            if (needsAgent) {
                val shape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier.fillMaxWidth().background(palette.card, shape)
                        .border(1.dp, palette.hairline, shape).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.chat_launcher_agent_required), style = typo.titleMedium, color = palette.foreground)
                        Text(stringResource(R.string.agents_none_ready), style = typo.bodySmall, color = palette.mutedForeground)
                    }
                    TroupeButton(
                        text = stringResource(R.string.agents_set_up),
                        onClick = onSetUpAgents,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }

            val canPickWorktree = project?.path != null && !viewOnly && isGitProject == true
            if (canPickWorktree || selectedAgent != null) {
                SheetGroup(label = stringResource(R.string.chat_launcher_context), surface = palette.card) {
                    if (canPickWorktree) {
                        val current = worktrees.firstOrNull { it.path == cwd }
                        SheetRow(
                            title = stringResource(R.string.chat_launcher_worktree),
                            subtitle = current?.branch ?: current?.name?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.worktree_local),
                            icon = { Icon(TroupeIcons.GitBranch, contentDescription = null) },
                            showChevron = true,
                            onClick = { worktreePickerOpen = true },
                        )
                    }
                    if (selectedAgent != null) {
                        if (canPickWorktree) SheetRowDivider(hasIcon = true)
                        SheetRow(
                            title = stringResource(R.string.session_settings_agent),
                            subtitle = selectedAgent.name,
                            value = options.chat?.controls?.available
                                ?.firstOrNull { it.kind == SessionControlKind.Model }?.selection?.name,
                            icon = { AgentProviderIcon(selectedAgent.templateId ?: selectedAgent.configId) },
                            enabled = !viewOnly && connection != null,
                            showChevron = true,
                            onClick = { launchSettingsFromLauncher = true },
                        )
                    }
                }
            }
            if (needsAgent && onOpenFiles != null) {
                TroupeButton(
                    text = stringResource(R.string.shell_browse_files),
                    icon = TroupeIcons.Folder,
                    variant = TroupeButtonVariant.Ghost,
                    onClick = onOpenFiles,
                )
            }
        }

        AnimatedVisibility(
            visible = !needsAgent || settingsVisible || launchSettingsFromLauncher,
            enter = fadeIn(tween(180, easing = TroupeEaseOut)) +
                slideInVertically(tween(180, easing = TroupeEaseOut)) { it / 6 },
            exit = fadeOut(tween(110)),
        ) {
            ComposerV2(
                draft = draft,
                onDraftChange = { draft = it },
                placeholder = stringResource(R.string.chat_composer_label),
                turnRunning = creating,
                enabled = !needsAgent && !viewOnly && connection != null,
                agents = agents,
                selectedAgentId = selectedAgent?.id,
                onSelectAgent = { id ->
                    localAgentId = id
                    onSelectAgent(id)
                },
                onSetUpAgents = onSetUpAgents,
                onSend = { launchNewChat() },
                onCancel = { cancelLaunch() },
                onOpenFiles = onOpenFiles,
                sessionControls = options.chat?.controls ?: SessionControls(),
                controlsNotice = options.notice,
                updatingControl = options.updating,
                onSetControl = ::setControl,
                settingsVisible = settingsVisible || launchSettingsFromLauncher,
                onDismissSettings = {
                    launchSettingsFromLauncher = false
                    inspectOptions = false
                    onDismissSettings?.invoke()
                },
                onOpenSettings = { inspectOptions = true },
                preparingSettings = options.loading,
                preparationError = options.error,
                onRetryPreparation = { retryPreparation++ },
            )
        }
    }

    if (worktreePickerOpen && project?.path != null) {
        val mainPath = project.path
        TroupeMobileSheet(
            title = stringResource(R.string.chat_launcher_worktree),
            subtitle = project.name,
            icon = TroupeIcons.GitBranch,
            onDismiss = { worktreePickerOpen = false },
        ) {
            SheetGroup {
                SheetRow(
                    title = stringResource(R.string.worktree_local),
                    subtitle = worktrees.firstOrNull { it.isMain || it.path == mainPath }?.branch,
                    selected = cwd == mainPath,
                    icon = { Icon(TroupeIcons.GitBranch, contentDescription = null) },
                    onClick = {
                        worktreePickerOpen = false
                        onSelectWorktree(project.id, mainPath)
                    },
                )
                worktrees.filterNot { it.isMain || it.path == mainPath }.forEach { worktree ->
                    SheetRowDivider(hasIcon = true)
                    SheetRow(
                        title = worktree.name.ifBlank { worktree.branch ?: worktree.path.substringAfterLast('/') },
                        subtitle = worktree.branch?.takeIf { it != worktree.name },
                        selected = cwd == worktree.path,
                        icon = { Icon(TroupeIcons.GitBranch, contentDescription = null) },
                        onClick = {
                            worktreePickerOpen = false
                            onSelectWorktree(project.id, worktree.path)
                        },
                    )
                }
                SheetRowDivider(hasIcon = true)
                SheetRow(
                    title = stringResource(R.string.worktree_new),
                    icon = { Icon(TroupeIcons.Plus, contentDescription = null) },
                    showChevron = true,
                    onClick = {
                        worktreePickerOpen = false
                        showNewWorktreeSheet = true
                    },
                )
            }
        }
    }

    if (showNewWorktreeSheet && server != null && project?.path != null) {
        CreateWorktreeSheet(
            server = server,
            project = project,
            worktreeApi = worktreeApi,
            tokenProvider = tokenProvider,
            onDismiss = { showNewWorktreeSheet = false },
            onCreated = { created ->
                showNewWorktreeSheet = false
                worktrees = worktrees + WorktreeInfo(path = created.path, branch = created.branch)
                onSelectWorktree(project.id, created.path)
            },
        )
    }
}

@Composable
private fun ChatLaunchHero(project: Project?) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val accent = project?.color?.let(TroupeColors::project) ?: palette.brand
    val shape = RoundedCornerShape(20.dp)
    val tint = lerp(palette.card, accent, if (palette.isDark) 0.22f else 0.12f)
    Box(Modifier.fillMaxWidth().heightIn(min = 178.dp)
        .background(Brush.horizontalGradient(listOf(palette.card, tint)), shape)
        .border(1.dp, lerp(palette.border, accent, 0.20f), shape)) {
        WorktreeIllustration(accent, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(112.dp, 125.dp))
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (project == null) TroupeIcons.MessageSquare else TroupeIcons.Folder,
                    contentDescription = null,
                    tint = palette.brandText,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = project?.name ?: stringResource(R.string.chat_launcher_quick_chat),
                    style = typo.labelLarge,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.chat_launcher_heading),
                style = typo.headlineSmall.copy(fontSize = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
                color = palette.foreground,
            )
            Text(
                text = stringResource(if (project == null) R.string.chat_launcher_quick_hint else R.string.chat_launcher_project_hint),
                style = typo.bodySmall,
                color = palette.mutedForeground,
                modifier = Modifier.fillMaxWidth(0.74f),
            )
        }
    }
}

@Composable
private fun WorktreeIllustration(accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val trunk = size.width * 0.47f
        val branch = size.width * 0.80f
        val top = size.height * 0.16f
        val fork = size.height * 0.60f
        val bottom = size.height * 0.85f
        val stroke = 2.dp.toPx()
        drawLine(accent.copy(alpha = 0.34f), Offset(trunk, top), Offset(trunk, bottom), stroke, StrokeCap.Round)
        val limb = Path().apply {
            moveTo(trunk, fork)
            cubicTo(trunk, fork - size.height * 0.20f, branch, fork - size.height * 0.14f, branch, top + size.height * 0.09f)
        }
        drawPath(limb, accent.copy(alpha = 0.55f), style = Stroke(stroke, cap = StrokeCap.Round))
        listOf(Offset(trunk, top), Offset(trunk, bottom), Offset(branch, top + size.height * 0.09f)).forEach { node ->
            drawCircle(accent.copy(alpha = 0.14f), 9.dp.toPx(), node)
            drawCircle(accent.copy(alpha = 0.78f), 3.dp.toPx(), node)
        }
    }
}

@Composable
private fun CreateWorktreeSheet(
    server: PairedServer,
    project: Project,
    worktreeApi: WorktreeApi,
    tokenProvider: suspend () -> String?,
    onDismiss: () -> Unit,
    onCreated: (dev.troupe.android.worktree.WorktreeCreateResult) -> Unit,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val scope = rememberCoroutineScope()
    var branch by remember { mutableStateOf("") }
    var baseBranch by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    TroupeMobileSheet(
        title = stringResource(R.string.worktree_create_title),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = branch,
                onValueChange = { branch = it },
                label = { Text(stringResource(R.string.worktree_branch_label)) },
                placeholder = { Text("feat/my-task") },
                singleLine = true,
                textStyle = typo.bodyLarge,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.ring,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.foreground,
                    unfocusedTextColor = palette.foreground,
                ),
            )
            OutlinedTextField(
                value = baseBranch,
                onValueChange = { baseBranch = it },
                label = { Text(stringResource(R.string.worktree_base_branch_label)) },
                placeholder = { Text("main") },
                singleLine = true,
                textStyle = typo.bodyLarge,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.ring,
                    unfocusedBorderColor = palette.border,
                    focusedTextColor = palette.foreground,
                    unfocusedTextColor = palette.foreground,
                ),
            )
            if (err != null) {
                Text(text = err!!, style = typo.bodySmall, color = palette.destructive)
            }
            TroupeButton(
                text = stringResource(R.string.worktree_create_action),
                onClick = {
                    val path = project.path ?: return@TroupeButton
                    submitting = true
                    err = null
                    scope.launch {
                        val token = tokenProvider()
                        when (val res = worktreeApi.create(server.address, token, path, branch.trim(), baseBranch.trim().ifEmpty { null })) {
                            is ApiResult.Ok -> onCreated(res.value)
                            is ApiResult.ServerError -> {
                                err = res.message
                                submitting = false
                            }
                            else -> {
                                err = "Failed to create worktree."
                                submitting = false
                            }
                        }
                    }
                },
                enabled = branch.isNotBlank(),
                loading = submitting,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
