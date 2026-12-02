package dev.troupe.android.automations.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.tabularNums
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet

@Composable
internal fun ApprovalSheet(
    title: String,
    subtitle: String?,
    message: String,
    timeLeft: String?,
    pending: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onDismiss: () -> Unit,
    failures: @Composable () -> Unit,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    TroupeMobileSheet(
        title = stringResource(R.string.automations_review_approval),
        subtitle = subtitle,
        icon = AutomationIcons.Shield,
        heightFraction = .72f,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TroupeButton(
                    text = stringResource(R.string.automations_reject),
                    variant = TroupeButtonVariant.Destructive,
                    enabled = !pending,
                    onClick = onReject,
                    modifier = Modifier.weight(1f),
                )
                TroupeButton(
                    text = stringResource(R.string.automations_approve),
                    icon = TroupeIcons.Check,
                    enabled = !pending,
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .background(palette.warning.copy(alpha = .09f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(AutomationIcons.Shield, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.automations_approval_card_title),
                    style = typo.titleSmall,
                    color = palette.warning,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.automations_approval_card_explainer), style = typo.bodySmall, color = palette.foreground)
            }
        }
        SheetGroup(label = stringResource(R.string.automations_requested_action)) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = typo.titleSmall, color = palette.foreground)
                if (message.isNotBlank()) {
                    Text(message, style = typo.bodyMedium, color = palette.foreground)
                }
            }
        }
        if (timeLeft != null) {
            Text(timeLeft, style = typo.labelMedium.tabularNums(), color = palette.muted)
        }
        if (pending) {
            Text(
                stringResource(R.string.automations_decision_sending),
                style = typo.bodySmall,
                color = palette.muted,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        failures()
    }
}
