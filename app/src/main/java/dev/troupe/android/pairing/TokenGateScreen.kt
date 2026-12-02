package dev.troupe.android.pairing

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.shell.WorkspaceActionDock
import dev.troupe.android.shell.WorkspacePageHeader

/**
 * 1:1 port of Troupe's `WebTokenGateScreen.tsx`, in Lyrebird glass.
 * Shown when a gated Troupe Server rejects a missing, expired, or rotated bearer token.
 * Token text is kept in memory only (never `rememberSaveable`).
 */
@Composable
fun TokenGateScreen(
    serverHost: String,
    rejected: Boolean,
    checking: Boolean,
    onSubmitToken: (String) -> Unit,
    onSwitchServer: (() -> Unit)? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val context = LocalContext.current

    // Never rememberSaveable: tokens must not enter savedInstanceState Bundle.
    var token by remember { mutableStateOf("") }
    var clipboardEmpty by remember { mutableStateOf(false) }

    BackHandler(enabled = onSwitchServer != null && !checking) { onSwitchServer?.invoke() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        WorkspacePageHeader(
            title = stringResource(R.string.token_gate_title),
            icon = TroupeIcons.Key,
            subtitle = serverHost,
            onBack = onSwitchServer.takeUnless { checking },
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(16.dp),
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
                    Icon(TroupeIcons.Lock, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(24.dp))
                }
                Text(
                    text = stringResource(R.string.token_gate_enter),
                    style = typo.headlineSmall,
                    color = palette.foreground,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.token_gate_subtitle, serverHost),
                    style = typo.bodyMedium,
                    color = palette.muted,
                    textAlign = TextAlign.Center,
                )
            }

            PairingField(
                value = token,
                onValueChange = {
                    token = it
                    clipboardEmpty = false
                },
                label = stringResource(R.string.token_gate_title),
                placeholder = stringResource(R.string.token_gate_placeholder),
                enabled = !checking,
                error = rejected,
                password = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { if (token.isNotBlank() && !checking) onSubmitToken(token) },
                ),
            )
            if (rejected) {
                PairingNotice(
                    text = stringResource(R.string.token_gate_rejected),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (clipboardEmpty) {
                Text(stringResource(R.string.pair_paste_empty), style = typo.bodySmall, color = palette.muted)
            }
            if (onSwitchServer != null) {
                TroupeButton(
                    text = stringResource(R.string.token_gate_switch_server),
                    onClick = onSwitchServer,
                    variant = TroupeButtonVariant.Link,
                    enabled = !checking,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        WorkspaceActionDock {
            TroupeButton(
                text = stringResource(R.string.token_gate_paste),
                onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    val pasted = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                    clipboardEmpty = pasted.isNullOrEmpty()
                    if (!pasted.isNullOrEmpty()) {
                        token = pasted
                        onSubmitToken(pasted)
                    }
                },
                variant = TroupeButtonVariant.Secondary,
                icon = TroupeIcons.Clipboard,
                enabled = !checking,
                modifier = Modifier.weight(1f),
            )
            TroupeButton(
                text = stringResource(R.string.connect_submit),
                onClick = { onSubmitToken(token) },
                enabled = token.isNotBlank(),
                loading = checking,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
