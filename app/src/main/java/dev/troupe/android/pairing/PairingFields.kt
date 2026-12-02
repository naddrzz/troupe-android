package dev.troupe.android.pairing

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.glass
import dev.troupe.android.core.ui.glassField
import kotlin.random.Random

/**
 * Lyrebird labelled field: 13sp Medium secondary label over a glass box (16dp radius,
 * brand ring when focused, red ring when [error]). The label is part of the field node.
 */
@Composable
internal fun PairingField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    error: Boolean = false,
    password: Boolean = false,
    singleLine: Boolean = true,
    minHeight: Dp = 52.dp,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val textStyle = typo.bodyLarge.copy(
        color = palette.foreground,
        letterSpacing = if (password && value.isNotEmpty()) 2.sp else typo.bodyLarge.letterSpacing,
    )

    // The label sits inside the decoration box so it is part of the field's node, as with Material labels.
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 3,
        textStyle = textStyle,
        cursorBrush = SolidColor(palette.brandText),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = label,
                    style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = palette.secondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = minHeight)
                        .glassField(focused = focused, error = error)
                        .padding(start = 14.dp, end = if (trailing != null) 4.dp else 14.dp)
                        .padding(vertical = if (singleLine) 0.dp else 12.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(
                                placeholder,
                                style = typo.bodyLarge,
                                color = palette.muted,
                                maxLines = if (singleLine) 1 else 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                    trailing?.invoke(this)
                }
            }
        },
    )
}

/** Lyrebird callout: status tint box (14dp) with a leading 16dp glyph and 13sp text. */
@Composable
internal fun PairingNotice(
    text: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
) {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glass(
                RoundedCornerShape(14.dp),
                fill = if (warning) glass.warningTint else glass.errorTint,
                edge = if (warning) glass.warningEdge else glass.errorTint,
                highlight = false,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = CircleAlertIcon,
            contentDescription = null,
            tint = if (warning) palette.warning else palette.error,
            modifier = Modifier.padding(top = 1.dp).size(16.dp),
        )
        Text(text = text, style = TroupeTheme.typography.bodySmall, color = palette.foreground)
    }
}

/** Pill chip (44dp tall glass with edge ring), used for name suggestions. */
@Composable
internal fun Modifier.pairingChip(): Modifier =
    glass(RoundedCornerShape(50), highlight = false)

/** Two-word server names picked on the phone ("Quiet Heron"); nothing is sent to the server. */
internal object ServerNames {
    private val adjectives = listOf(
        "Quiet", "Amber", "Slate", "Swift", "Misty", "Bright", "Cobalt", "Velvet", "Silver", "Copper",
        "Gentle", "Lucky", "Sunny", "Hidden", "Nimble", "Calm", "Golden", "Rustic", "Polar", "Crimson",
    )
    private val animals = listOf(
        "Heron", "Falcon", "Otter", "Lynx", "Finch", "Badger", "Marten", "Wren", "Kestrel", "Fox",
        "Puffin", "Ibis", "Hare", "Stoat", "Lark", "Owl", "Seal", "Crane", "Robin", "Raven",
    )

    fun random(random: Random = Random.Default, avoid: Collection<String> = emptyList()): String {
        var name: String
        do {
            name = "${adjectives.random(random)} ${animals.random(random)}"
        } while (name in avoid)
        return name
    }

    /** "my-mac" for `my-mac.ts.net`; IP addresses and single-label hosts stay whole. */
    fun fromHost(host: String): String {
        val isIp = host.contains(':') || host.all { it.isDigit() || it == '.' }
        return if (isIp) host else host.substringBefore('.')
    }
}

/** lucide `circle-alert`. */
internal val CircleAlertIcon: ImageVector by lazy {
    lucide("CircleAlert") {
        moveTo(12f, 2f)
        arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 22f)
        arcTo(10f, 10f, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = 12f, y1 = 2f)
        close()
        moveTo(12f, 8f); lineTo(12f, 12f)
        moveTo(12f, 16f); lineTo(12.01f, 16f)
    }
}

/** lucide `shuffle`. */
internal val ShuffleIcon: ImageVector by lazy {
    lucide("Shuffle") {
        moveTo(18f, 14f); lineTo(22f, 18f); lineTo(18f, 22f)
        moveTo(18f, 2f); lineTo(22f, 6f); lineTo(18f, 10f)
        moveTo(2f, 18f); horizontalLineTo(3.973f)
        curveTo(5.29f, 18f, 6.523f, 17.35f, 7.273f, 16.3f)
        lineTo(12.727f, 7.7f)
        curveTo(13.477f, 6.65f, 14.71f, 6f, 16.027f, 6f)
        horizontalLineTo(22f)
        moveTo(2f, 6f); horizontalLineTo(3.972f)
        curveTo(5.49f, 6f, 6.878f, 6.857f, 7.572f, 8.2f)
        moveTo(22f, 18f); horizontalLineTo(15.959f)
        curveTo(14.649f, 18f, 13.422f, 17.326f, 12.659f, 16.2f)
        lineTo(12.3f, 15.75f)
    }
}

private fun lucide(name: String, build: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = build,
            )
        }
        .build()
