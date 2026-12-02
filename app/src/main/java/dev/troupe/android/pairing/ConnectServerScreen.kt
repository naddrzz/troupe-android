package dev.troupe.android.pairing

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.shell.WorkspaceActionDock
import dev.troupe.android.shell.WorkspacePageHeader
import dev.troupe.android.terminal.protocol.PROTOCOL_VERSION
import kotlinx.coroutines.launch
import okhttp3.HttpUrl

/** Where the link being connected came from, for the "Server found" sheet's source chip. */
private enum class LinkSource { Paste, Qr, Manual }

/**
 * Troupe V2 universal Connect / Paste-Link screen.
 * Launching with no paired servers lands directly here: paste any Troupe Server link
 * (`https://.../#token=...`, `http://192.168.1.5:8080`, `?setup=...`, or console output)
 * and tap once to connect. QR scanning and manual entry open as native bottom sheets.
 * A server paired without a chosen name gets the "Name this server" sheet before leaving.
 */
@Composable
fun ConnectServerScreen(
    viewModel: ConnectServerViewModel,
    canNavigateBack: Boolean,
    onBack: () -> Unit,
    onConnected: (serverId: String, chatSessionId: String?) -> Unit,
    onNeedsSetup: (address: ServerAddress, setupToken: String?) -> Unit,
) {
    val ui by viewModel.ui.collectAsState()
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Keep pasted link in memory only (may carry #token= or ?setup=).
    var linkText by remember { mutableStateOf("") }
    var replacementHost by remember { mutableStateOf("") }
    var clipboardEmpty by remember { mutableStateOf(false) }
    var showQrSheet by remember { mutableStateOf(false) }
    var showManualSheet by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf(LinkSource.Paste) }
    var naming by remember { mutableStateOf<ConnectUiState.Connected?>(null) }

    fun finish(state: ConnectUiState.Connected) {
        naming = null
        onConnected(state.serverId, state.chatSessionId)
        viewModel.reset()
    }

    LaunchedEffect(ui) {
        when (val state = ui) {
            is ConnectUiState.Connected -> {
                // Offer a name only when none was chosen (the saved name is still the bare host).
                val address = state.address
                if (address != null && state.name == address.host) naming = state else finish(state)
            }
            is ConnectUiState.NeedsSetup -> {
                onNeedsSetup(state.address, state.setupToken)
                viewModel.reset()
            }
            else -> Unit
        }
    }

    // If server responded 401/unauthorized, switch seamlessly into the 1:1 TokenGateScreen.
    val tokenGate = ui as? ConnectUiState.NeedsToken
    if (tokenGate != null) {
        TokenGateScreen(
            serverHost = tokenGate.address.host,
            rejected = tokenGate.rejected,
            checking = tokenGate.checking,
            onSubmitToken = viewModel::submitGateToken,
            onSwitchServer = viewModel::reset,
        )
        return
    }

    val checking = ui is ConnectUiState.Checking
    val needsHost = ui as? ConnectUiState.NeedsHost

    if (showQrSheet) {
        BackHandler { showQrSheet = false }
        Column(
            Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding(),
        ) {
            WorkspacePageHeader(
                title = stringResource(R.string.connect_scan_qr),
                icon = TroupeIcons.QrCode,
                subtitle = stringResource(R.string.connect_title),
                onBack = { showQrSheet = false },
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                QrScanner(
                    onResult = { scanned ->
                        showQrSheet = false
                        linkText = scanned
                        source = LinkSource.Qr
                        viewModel.connectLink(scanned)
                    },
                    onUsePaste = { showQrSheet = false },
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        WorkspacePageHeader(
            title = stringResource(R.string.connect_title),
            icon = TroupeIcons.Server,
            onBack = onBack.takeIf { canNavigateBack },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.size(48.dp)
                        .background(palette.brandText.copy(alpha = .14f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TroupeIcons.Server, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(24.dp))
                }
                Text(
                    text = stringResource(R.string.connect_title),
                    style = typo.headlineSmall,
                    color = palette.foreground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.connect_subtitle),
                    style = typo.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 300.dp),
                )
            }
            PairingField(
                value = linkText,
                onValueChange = {
                    linkText = it
                    clipboardEmpty = false
                    if (ui is ConnectUiState.Error || ui is ConnectUiState.NeedsHost) {
                        viewModel.reset()
                    }
                },
                label = stringResource(R.string.connect_link_label),
                placeholder = stringResource(R.string.connect_link_hint),
                singleLine = false,
                minHeight = 66.dp,
                enabled = !checking,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (linkText.isNotBlank() && !checking) {
                            source = LinkSource.Paste
                            viewModel.connectLink(linkText)
                        }
                    },
                ),
            )
            if (needsHost != null) {
                PairingNotice(text = stringResource(R.string.connect_wildcard_notice), warning = true)
                PairingField(
                    value = replacementHost,
                    onValueChange = { replacementHost = it },
                    label = stringResource(R.string.connect_wildcard_host_label),
                    placeholder = stringResource(R.string.connect_wildcard_host_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                )
            }
            if (clipboardEmpty) {
                Text(stringResource(R.string.pair_paste_empty), style = typo.bodySmall, color = palette.muted)
            }
            val error = ui as? ConnectUiState.Error
            if (error != null) {
                val message = if (error.arg != null) stringResource(error.message, error.arg) else stringResource(error.message)
                PairingNotice(
                    text = message,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            SheetGroup(label = stringResource(R.string.connect_other_ways)) {
                SheetRow(
                    title = stringResource(R.string.connect_scan_qr),
                    leading = { Icon(TroupeIcons.QrCode, contentDescription = null) },
                    enabled = !checking,
                    showChevron = true,
                    onClick = { showQrSheet = true },
                )
                SheetRowDivider()
                SheetRow(
                    title = stringResource(R.string.connect_manual),
                    leading = { Icon(TroupeIcons.Server, contentDescription = null) },
                    enabled = !checking,
                    showChevron = true,
                    onClick = { showManualSheet = true },
                )
            }
        }
        WorkspaceActionDock {
            val paste = needsHost == null && linkText.isBlank()
            TroupeButton(
                text = stringResource(
                    when {
                        needsHost != null -> R.string.connect_continue
                        paste -> R.string.connect_paste_and_connect
                        else -> R.string.connect_submit
                    },
                ),
                icon = if (paste) TroupeIcons.Clipboard else null,
                loading = checking,
                enabled = needsHost == null || replacementHost.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (needsHost != null) {
                        viewModel.submitReplacementHost(replacementHost)
                    } else {
                        val link = if (paste) {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                        } else {
                            linkText
                        }
                        clipboardEmpty = link.isBlank()
                        if (link.isNotBlank()) {
                            linkText = link
                            source = LinkSource.Paste
                            viewModel.connectLink(link)
                        }
                    }
                },
            )
        }
    }

    if (showManualSheet) {
        ManualConnectSheet(
            checking = checking,
            onDismiss = { showManualSheet = false },
            onSubmit = { url, token, name ->
                showManualSheet = false
                source = LinkSource.Manual
                viewModel.connectManual(url, token, name)
            },
        )
    }

    naming?.let { found ->
        NameServerSheet(
            found = found,
            source = source,
            onDismiss = { finish(found) },
            onConfirm = { name ->
                scope.launch {
                    viewModel.rename(found.serverId, name)
                    finish(found)
                }
            },
        )
    }
}

@Composable
private fun ManualConnectSheet(
    checking: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (url: String, token: String, name: String) -> Unit,
) {
    var address by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    TroupeMobileSheet(
        title = stringResource(R.string.connect_manual),
        subtitle = stringResource(R.string.connect_title),
        onDismiss = onDismiss,
        icon = TroupeIcons.Server,
        footer = {
            TroupeButton(
                text = stringResource(R.string.connect_submit),
                onClick = { onSubmit(address, token, name) },
                enabled = address.isNotBlank(),
                loading = checking,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        PairingField(
            value = address,
            onValueChange = { address = it },
            label = stringResource(R.string.pair_address_label),
            placeholder = stringResource(R.string.pair_address_hint),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        PairingField(
            value = token,
            onValueChange = { token = it },
            label = stringResource(R.string.connect_token_optional_label),
            password = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        )
        PairingField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.pair_name_label),
            placeholder = stringResource(R.string.pair_name_hint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(
                onDone = { if (address.isNotBlank() && !checking) onSubmit(address, token, name) },
            ),
        )
        PairingNotice(text = stringResource(R.string.connect_manual_notice), warning = true)

    }
}

/**
 * "Server found" sheet: the server is already paired under its host name; this offers a
 * friendlier name (random two-word suggestion, shuffle, chips) before opening the workspace.
 * Closing it keeps the host name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameServerSheet(
    found: ConnectUiState.Connected,
    source: LinkSource,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val address = found.address ?: return
    val hostLabel = remember(address) { ServerNames.fromHost(address.host) }
    var name by remember { mutableStateOf(ServerNames.random()) }
    val suggestions = remember(address) {
        val first = ServerNames.random(avoid = listOf(name))
        listOf(hostLabel, first, ServerNames.random(avoid = listOf(name, first)))
    }
    val url = address.baseUrl
    val shownAddress = if (url.port == HttpUrl.defaultPort(url.scheme)) url.host else "${url.host}:${url.port}"
    val sourceText = stringResource(
        R.string.name_server_source,
        stringResource(
            when (source) {
                LinkSource.Qr -> R.string.name_server_from_qr
                LinkSource.Paste -> R.string.name_server_from_link
                LinkSource.Manual -> R.string.name_server_from_manual
            },
        ),
        stringResource(if (found.hasToken) R.string.name_server_token_included else R.string.name_server_no_token),
    )

    TroupeMobileSheet(
        title = stringResource(R.string.name_server_title),
        subtitle = stringResource(R.string.name_server_address, shownAddress, PROTOCOL_VERSION),
        onDismiss = onDismiss,
        icon = TroupeIcons.Server,
        footer = {
            TroupeButton(
                text = stringResource(R.string.name_server_connect, name.trim().ifEmpty { address.host }),
                onClick = { onConfirm(name) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Row(
            modifier = Modifier
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.glass.fill)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (source == LinkSource.Qr) TroupeIcons.QrCode else TroupeIcons.Server,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(13.dp),
            )
            Text(text = sourceText, style = typo.labelMedium, color = palette.secondary)
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PairingField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.name_server_label),
                placeholder = hostLabel,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(name) }),
                trailing = {
                    TroupeIconButton(
                        icon = ShuffleIcon,
                        contentDescription = stringResource(R.string.name_server_shuffle),
                        onClick = { name = ServerNames.random(avoid = listOf(name)) },
                        iconSize = 18.dp,
                        contentColor = palette.secondary,
                    )
                },
            )
            Text(
                text = stringResource(R.string.name_server_helper),
                style = typo.bodySmall,
                color = palette.muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            suggestions.forEach { suggestion ->
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .pairingChip()
                        .clickable(role = Role.Button) { name = suggestion }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = suggestion,
                        style = typo.labelLarge.copy(fontWeight = FontWeight.Normal),
                        color = palette.secondary,
                    )
                }
            }
        }


    }
}
