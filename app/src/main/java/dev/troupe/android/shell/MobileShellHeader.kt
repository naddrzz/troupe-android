package dev.troupe.android.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.core.net.ConnectionFailure
import dev.troupe.android.core.net.ConnectionState
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.FadeEndText
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeIcons

@Composable
fun MobileShellHeader(
    title: String,
    subtitle: String,
    contextIcon: ImageVector,
    attentionCount: Int,
    isTerminal: Boolean,
    connectionState: ConnectionState,
    viewOnly: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenAttention: () -> Unit,
    onOpenProjectSheet: () -> Unit,
    onOpenMore: () -> Unit,
    onRetryConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography

    Column(modifier.fillMaxWidth().background(palette.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TroupeIconButton(
                icon = TroupeIcons.Menu,
                contentDescription = stringResource(R.string.shell_open_menu),
                onClick = onOpenDrawer,
                shape = RoundedCornerShape(12.dp),
                contentColor = palette.foreground,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onOpenProjectSheet)
                    .padding(horizontal = 3.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                FadeEndText(title, style = typo.titleMedium, color = palette.foreground)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(contextIcon, contentDescription = null, tint = palette.muted, modifier = Modifier.size(12.dp))
                    FadeEndText(subtitle, style = typo.bodySmall, color = palette.muted)
                }
            }
            if (attentionCount > 0) {
                val description = pluralStringResource(R.plurals.needs_you, attentionCount, attentionCount)
                Row(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = description }
                        .clickable(role = Role.Button, onClick = onOpenAttention)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(TroupeIcons.Bell, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                    Text(attentionCount.toString(), style = typo.labelLarge, color = palette.warning)
                }
            }
            TroupeIconButton(
                icon = TroupeIcons.MoreHorizontal,
                contentDescription = stringResource(R.string.shell_more_actions),
                onClick = onOpenMore,
                contentColor = palette.muted,
            )
        }
        HorizontalDivider(color = palette.hairline)

        val status = if (isTerminal) ConnectionState.Connected else connectionState
        val bannerText = when (status) {
            ConnectionState.Connecting -> stringResource(R.string.connection_connecting)
            is ConnectionState.Reconnecting -> stringResource(R.string.connection_reconnecting, status.attempt)
            is ConnectionState.ServerOffline -> stringResource(R.string.connection_offline)
            is ConnectionState.Failed -> status.message ?: stringResource(R.string.connection_disconnected)
            else -> if (viewOnly) stringResource(R.string.view_only_badge) else null
        }
        if (bannerText != null) {
            val canRetry = status is ConnectionState.Reconnecting || status is ConnectionState.ServerOffline ||
                (status is ConnectionState.Failed && status.reason == ConnectionFailure.Unreachable)
            val warning = canRetry || status is ConnectionState.Failed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .background(if (warning) palette.warningTint else palette.card)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = bannerText,
                    style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = if (warning) palette.warning else palette.muted,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                if (canRetry) {
                    TroupeButton(
                        text = stringResource(R.string.connection_retry),
                        variant = TroupeButtonVariant.Ghost,
                        onClick = onRetryConnection,
                        shape = RoundedCornerShape(8.dp),
                    )
                }
            }
        }
    }
}
