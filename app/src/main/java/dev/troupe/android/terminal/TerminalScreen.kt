package dev.troupe.android.terminal

import android.content.ClipboardManager
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.troupe.android.R
import dev.troupe.android.core.net.ConnectionFailure
import dev.troupe.android.core.net.ConnectionState
import dev.troupe.android.core.theme.LocalTroupePalette
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.core.ui.TroupeTopBar
import dev.troupe.android.terminal.net.TerminalConnections
import dev.troupe.android.terminal.render.KeyBar
import dev.troupe.android.terminal.render.TerminalView
import dev.troupe.android.terminal.render.TroupeTerminalWebView
import dev.troupe.android.terminal.render.XtermWebViewRenderer

/** Standalone Terminal screen (kept for deep links & backward compatibility). */
@Composable
fun TerminalScreen(onBack: () -> Unit, viewModel: TerminalViewModel = hiltViewModel()) {
    val viewOnly by viewModel.viewOnly.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TroupeTopBar(
            stringResource(R.string.terminal_title),
            onBack = onBack,
            viewOnly = viewOnly,
        )
    }) { padding ->
        TerminalPaneContent(
            viewModel = viewModel,
            fontSizePx = 14,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        )
    }
}

/**
 * Embeddable V2 Terminal pane for [dev.troupe.android.shell.MobileWorkspaceShellScreen].
 * Uses [TroupeTerminalWebView] (soft keyboard Enter fix #16) and live-syncs the active Troupe
 * theme's ANSI palette + `settings/app` terminal font size into xterm.js 6.1.
 */
@Composable
fun EmbeddedTerminalPane(
    serverId: String,
    terminalId: String,
    fontSizePx: Int,
    connections: TerminalConnections,
    cursors: TerminalCursorStore,
    onMetadataChanged: ((cwd: String?, branch: String?, exitCode: Int?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    shell: String? = null,
    serverName: String? = null,
) {
    val storeOwner = remember(serverId, terminalId) {
        object : androidx.lifecycle.ViewModelStoreOwner {
            override val viewModelStore = androidx.lifecycle.ViewModelStore()
        }
    }
    DisposableEffect(storeOwner) {
        onDispose {
            storeOwner.viewModelStore.clear()
        }
    }
    val factory = remember(serverId, terminalId, connections, cursors) {
        object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return TerminalViewModel(
                    savedState = SavedStateHandle(mapOf("serverId" to serverId, "terminalId" to terminalId)),
                    connections = connections,
                    cursors = cursors,
                ) as T
            }
        }
    }
    val viewModel: TerminalViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        viewModelStoreOwner = storeOwner,
        key = "term:$serverId:$terminalId",
        factory = factory,
    )
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    LaunchedEffect(metadata, onMetadataChanged) {
        if (metadata.cwd != null || metadata.gitBranch != null || metadata.lastExitCode != null) {
            onMetadataChanged?.invoke(metadata.cwd, metadata.gitBranch, metadata.lastExitCode)
        }
    }
    TerminalPaneContent(
        viewModel = viewModel,
        fontSizePx = fontSizePx,
        modifier = modifier,
        shell = shell,
        serverName = serverName,
    )
}

@Composable
private fun TerminalPaneContent(
    viewModel: TerminalViewModel,
    fontSizePx: Int,
    modifier: Modifier = Modifier,
    shell: String? = null,
    serverName: String? = null,
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val viewOnly by viewModel.viewOnly.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val palette = LocalTroupePalette.current

    // A WebView whose renderer process died is replaced by a fresh one, which the log is replayed into.
    // Key on viewModel too so switching Terminal tabs gives each terminal its own WebView.
    var webViews by remember(viewModel) { mutableIntStateOf(0) }
    val renderer = remember(viewModel, webViews) {
        XtermWebViewRenderer(
            webView = TroupeTerminalWebView(context),
            initialPalette = palette.terminal,
            initialFontSizePx = fontSizePx,
            onGone = { webViews++ },
        )
    }
    LaunchedEffect(renderer, palette.terminal) {
        renderer.updateTheme(palette.terminal)
    }
    LaunchedEffect(renderer, fontSizePx) {
        renderer.updateFontSize(fontSizePx)
    }
    DisposableEffect(renderer, viewModel) {
        viewModel.bind(renderer)
        onDispose {
            viewModel.unbind(renderer)
            renderer.destroy()
        }
    }
    val canType = state == TerminalUi.Live && connection == ConnectionState.Connected && !viewOnly
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val runnerBackground = remember(palette.terminal) { Color(android.graphics.Color.parseColor(palette.terminal.background)) }
    val runnerShape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxSize().imePadding().background(palette.background)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TerminalConnectionNotice(
                connection = connection,
                state = state,
                serverName = serverName,
                onRetry = {
                    if (connection == ConnectionState.Connected) viewModel.reattach() else viewModel.retryConnection()
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(runnerShape)
                    .background(runnerBackground)
                    .border(1.dp, palette.border, runnerShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                TerminalRunnerHeader(
                    shell = shell,
                    replaying = state != TerminalUi.Connecting && connection != ConnectionState.Connected,
                )
                HorizontalDivider(color = palette.border, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
                key(renderer) { TerminalView(renderer, Modifier.fillMaxSize()) }
            }
        }
        HorizontalDivider(color = palette.border)
        KeyBar(
            enabled = canType,
            onKey = viewModel::onKey,
            onToggleKeyboard = {
                val keyboard = context.getSystemService(InputMethodManager::class.java)
                if (keyboardVisible) {
                    keyboard?.hideSoftInputFromWindow(renderer.webView.windowToken, 0)
                } else {
                    renderer.focus()
                    renderer.webView.post { keyboard?.showSoftInput(renderer.webView, InputMethodManager.SHOW_IMPLICIT) }
                }
            },
            onPaste = {
                val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                if (clip != null && clip.itemCount > 0) clip.getItemAt(0).text?.let { viewModel.paste(it.toString()) }
            },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun TerminalRunnerHeader(shell: String?, replaying: Boolean) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(TroupeIcons.Terminal, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
        Text(
            text = shell?.substringAfterLast('/')?.substringAfterLast('\\')?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.terminal_title),
            style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (replaying) Text(
            text = stringResource(R.string.terminal_last_received_output),
            style = typography.labelSmall,
            color = palette.muted,
        )
    }
}

@Composable
private fun TerminalConnectionNotice(
    connection: ConnectionState,
    state: TerminalUi,
    serverName: String?,
    onRetry: () -> Unit,
) {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    when {
        connection is ConnectionState.Reconnecting -> {
            val detail = if (serverName.isNullOrBlank()) {
                stringResource(R.string.terminal_reconnect_attempt, connection.attempt)
            } else {
                stringResource(R.string.terminal_reconnect_attempt_server, connection.attempt, serverName)
            }
            PaneNotice(
                title = stringResource(R.string.terminal_reconnecting),
                detail = detail,
                color = palette.warning,
                fill = glass.warningTint,
                edge = glass.warningEdge,
                icon = TroupeIcons.Refresh,
                onRetry = onRetry,
            )
        }
        connection == ConnectionState.ServerOffline || connection == ConnectionState.Closed -> PaneNotice(
            title = stringResource(
                if (connection == ConnectionState.ServerOffline) R.string.connection_offline else R.string.connection_disconnected,
            ),
            detail = serverName,
            color = palette.warning,
            fill = glass.warningTint,
            edge = glass.warningEdge,
            icon = TroupeIcons.Refresh,
            onRetry = onRetry.takeIf { connection == ConnectionState.ServerOffline },
        )
        state is TerminalUi.Failed -> PaneNotice(
            title = if (state.arg == null) stringResource(state.message) else stringResource(state.message, state.arg),
            color = palette.error,
            fill = glass.errorTint,
            edge = glass.errorEdge,
            onRetry = onRetry.takeIf {
                connection == ConnectionState.Connected ||
                    (connection is ConnectionState.Failed && connection.reason == ConnectionFailure.Unreachable)
            },
        )
        state is TerminalUi.Exited -> PaneNotice(
            title = state.exitCode?.let { stringResource(R.string.terminal_exited, it) }
                ?: stringResource(R.string.terminal_exited_signal),
            color = palette.secondary,
            fill = Color.Transparent,
            edge = palette.border,
        )
        state == TerminalUi.Connecting || connection == ConnectionState.Connecting -> PaneNotice(
            title = stringResource(R.string.terminal_connecting),
            color = palette.secondary,
            fill = Color.Transparent,
            edge = palette.border,
            connecting = true,
        )
    }
}

@Composable
private fun PaneNotice(
    title: String,
    color: Color,
    fill: Color,
    edge: Color,
    detail: String? = null,
    icon: ImageVector? = null,
    connecting: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val palette = TroupeTheme.palette
    val typography = TroupeTheme.typography
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(fill.compositeOver(palette.card))
            .border(1.dp, edge, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (connecting) TroupeSpinner(size = 16.dp)
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(title, style = typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = color)
            if (!detail.isNullOrBlank()) Text(
                text = detail,
                style = typography.labelSmall,
                color = palette.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRetry != null) TroupeButton(
            onClick = onRetry,
            variant = TroupeButtonVariant.Link,
            minHeight = 48.dp,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(stringResource(R.string.connection_retry), style = typography.labelLarge, color = palette.brandText)
        }
    }
}
