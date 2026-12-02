package dev.troupe.android.automations.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.automations.state.QueryError
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.GlassSwitch
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.glass
import dev.troupe.android.shell.WorkspacePageHeader

/** The state word and its colour: needs-approval wins, as on the web; the word carries the meaning, the colour only backs it. */
@Composable
internal fun automationStateStyle(controls: AutomationControls): Pair<String, Color> {
    val palette = TroupeTheme.palette
    return when {
        controls.approvalNeeded -> stringResource(R.string.automations_state_needs_approval) to palette.warning
        controls.enabled -> stringResource(R.string.automations_state_armed) to palette.success
        else -> stringResource(R.string.automations_state_disabled) to palette.mutedForeground
    }
}

/** A 24dp tinted pill with a 6dp dot and a 12sp word: the automation's state, a run's status. */
@Composable
internal fun StatusPill(label: String, color: Color, modifier: Modifier = Modifier, fill: Color = TroupeTheme.palette.glass.fill) {
    Row(
        modifier = modifier
            .height(24.dp)
            .background(fill, CircleShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(label, style = TroupeTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

@Composable
internal fun AutomationStatePill(controls: AutomationControls) {
    val (label, color) = automationStateStyle(controls)
    StatusPill(label, color)
}

/** The enable switch of the list card and the detail header; nothing for a view-only session. */
@Composable
internal fun AutomationEnableSwitch(
    name: String,
    controls: AutomationControls,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (controls.viewOnly) return
    val description = stringResource(R.string.automations_enable_description, name)
    GlassSwitch(
        checked = controls.enabled,
        onCheckedChange = onToggle,
        enabled = !controls.enableBusy,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = description },
    )
}

/** The glass "▷ Run" pill; nothing for a view-only session. */
@Composable
internal fun AutomationRunPill(@StringRes label: Int, controls: AutomationControls, onRun: () -> Unit, modifier: Modifier = Modifier) {
    if (controls.viewOnly) return
    TroupeButton(
        onClick = onRun,
        modifier = modifier,
        variant = TroupeButtonVariant.Secondary,
        enabled = controls.canRun && !controls.runBusy,
        contentPadding = PaddingValues(start = 14.dp, end = 16.dp),
    ) {
        if (controls.runBusy) {
            dev.troupe.android.core.ui.TroupeSpinner(size = 14.dp, color = LocalContentColor.current)
        } else {
            Icon(AutomationIcons.Play, contentDescription = null, modifier = Modifier.size(14.dp))
        }
        Text(stringResource(label), style = TroupeTheme.typography.labelLarge, maxLines = 1)
    }
}

/** The amber callout saying the revision must be approved on a computer first. */
@Composable
internal fun ApprovalHintCallout(modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    Text(
        text = stringResource(R.string.automations_approval_hint),
        style = TroupeTheme.typography.bodySmall,
        color = palette.warning,
        modifier = modifier
            .fillMaxWidth()
            .background(palette.glass.warningTint, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** One line under a control: what could not be done, and why. Announced when it appears. */
@Composable
internal fun FailureLine(@StringRes action: Int, error: QueryError) {
    Text(
        text = stringResource(action, automationErrorText(error)),
        style = TroupeTheme.typography.bodySmall,
        color = TroupeTheme.palette.destructive,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** An icon and a line of text, as the card's schedule lines and the trigger's next runs draw them. */
@Composable
internal fun IconLine(
    icon: ImageVector,
    text: String,
    iconColor: Color,
    textStyle: androidx.compose.ui.text.TextStyle,
    textColor: Color,
    iconSize: Dp = 14.dp,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        // Centred on the first line of text: a 13-14sp line is about 18-20dp tall.
        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.padding(top = 2.dp).size(iconSize))
        Text(text, style = textStyle, color = textColor)
    }
}

/**
 * The glass header capsule the detail and run routes draw under the shell's header: a back arrow, then a title and
 * an optional subtitle.
 */
@Composable
internal fun AutomationPageHeader(
    title: String,
    subtitle: String?,
    backDescription: String,
    onBack: () -> Unit,
    icon: ImageVector = AutomationIcons.Repeat,
) {
    WorkspacePageHeader(title, icon, subtitle, onBack, backDescription)
}

internal object AutomationIcons {
    private const val CIRCLE = "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0"

    private fun lucide(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Repeat by lazy { lucide("Repeat", "M17 2l4 4-4 4M3 11v-1a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v1a4 4 0 0 1-4 4H3") }
    val Clock by lazy { lucide("Clock", CIRCLE, "M12 6v6l4 2") }
    val History by lazy { lucide("History", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8M3 3v5h5M12 7v5l4 2") }
    val Play by lazy { lucide("Play", "M6 3L20 12L6 21Z") }
    val CircleAlert by lazy { lucide("CircleAlert", CIRCLE, "M12 8v4M12 16h.01") }
    val CircleCheck by lazy { lucide("CircleCheck", CIRCLE, "M9 12l2 2 4-4") }
    val CircleStop by lazy { lucide("CircleStop", CIRCLE, "M10 9h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-4a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z") }
    val Shield by lazy {
        lucide(
            "Shield",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
        )
    }
    val TriangleAlert by lazy { lucide("TriangleAlert", "M21.73 18l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3M12 9v4M12 17h.01") }
    val Bot by lazy {
        lucide("Bot", "M12 8V4H8", "M6 8h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z", "M2 14h2M20 14h2M15 13v2M9 13v2")
    }
    val KeyRound by lazy {
        lucide("KeyRound", "M15.5 7.5l2.3 2.3a1 1 0 0 0 1.4 0l2.1-2.1a1 1 0 0 0 0-1.4L19 4M21 2l-9.6 9.6", "M2 15.5a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0 -11 0")
    }
    val Globe by lazy { lucide("Globe", CIRCLE, "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20M2 12h20") }
    val Plug by lazy { lucide("Plug", "M12 22v-5M9 8V2M15 8V2M18 8v5a4 4 0 0 1-4 4h-4a4 4 0 0 1-4-4V8Z") }
    val Split by lazy { lucide("Split", "M16 3h5v5M8 3H3v5M12 22v-8.3a4 4 0 0 0-1.172-2.872L3 3M15 9l6-6") }
    val UserCheck by lazy { lucide("UserCheck", "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2", "M5 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M16 11l2 2 4-4") }
    val Hourglass by lazy {
        lucide(
            "Hourglass",
            "M5 22h14M5 2h14M17 22v-4.172a2 2 0 0 0-.586-1.414L12 12l-4.414 4.414A2 2 0 0 0 7 17.828V22M7 2v4.172a2 2 0 0 0 .586 1.414L12 12l4.414-4.414A2 2 0 0 0 17 6.172V2",
        )
    }
    val Shuffle by lazy {
        lucide(
            "Shuffle",
            "M18 14l4 4-4 4M18 2l4 4-4 4M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22M2 6h1.972a4 4 0 0 1 3.6 2.2M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45",
        )
    }
    val Merge by lazy { lucide("Merge", "M8 6l4-4 4 4M12 2v10.3a4 4 0 0 1-1.172 2.872L4 22M20 22l-5-5") }
}

/** The icon of a node kind, in the graph outline and a step's meta line. */
internal fun nodeKindIcon(kind: NodeKind): ImageVector = when (kind) {
    NodeKind.Http -> AutomationIcons.Globe
    NodeKind.Agent -> AutomationIcons.Bot
    NodeKind.Transform -> AutomationIcons.Shuffle
    NodeKind.Condition -> AutomationIcons.Split
    NodeKind.Fail -> AutomationIcons.CircleAlert
    NodeKind.ForEach -> AutomationIcons.Repeat
    NodeKind.Merge -> AutomationIcons.Merge
    NodeKind.Wait -> AutomationIcons.Hourglass
    NodeKind.Approval -> AutomationIcons.UserCheck
    NodeKind.McpTool -> AutomationIcons.Plug
}
