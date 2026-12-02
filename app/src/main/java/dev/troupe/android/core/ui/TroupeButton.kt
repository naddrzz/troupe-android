package dev.troupe.android.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.troupe.android.core.theme.LocalTroupePalette
import dev.troupe.android.core.theme.glass
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.CircleShape

/** Troupe button variants (`docs/design/buttons.md`). No `primary` variant: `Default` is the fill. */
enum class TroupeButtonVariant {
    Default,
    Composer,
    Secondary,
    Outline,
    Ghost,
    Destructive,
    Link,
}

private val TroupePressEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** Lyrebird buttons are pills. */
val PillShape: Shape = RoundedCornerShape(50)

/**
 * Lyrebird button primitive:
 * - `Default` & `Composer`: liquid `brand/fill` -> `brand/fill-deep` with the inner top light.
 * - `Secondary` & `Outline`: `glass/fill` with the `glass/edge` ring.
 * - `Destructive`: `status/error` tint, red ring and red label (Reject, Cancel run).
 * - `Ghost` & `Link`: fill answer only, never scale.
 * - All press with `scale(0.97f)` except Ghost and Link; all hold the 44dp tap-target floor.
 */
@Composable
fun TroupeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TroupeButtonVariant = TroupeButtonVariant.Default,
    enabled: Boolean = true,
    minHeight: Dp = 44.dp,
    shape: Shape = PillShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalTroupePalette.current
    val glass = palette.glass
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val shouldPressScale = variant != TroupeButtonVariant.Ghost && variant != TroupeButtonVariant.Link
    val scale by animateFloatAsState(
        targetValue = if (shouldPressScale && pressed && enabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = 150, easing = TroupePressEasing),
        label = "troupe-button-scale",
    )

    val surface: Modifier = when (variant) {
        TroupeButtonVariant.Default, TroupeButtonVariant.Composer ->
            if (enabled) Modifier.liquidBrand(shape) else Modifier.glass(shape, fill = glass.fillStrong, highlight = false)
        TroupeButtonVariant.Destructive ->
            Modifier.glass(shape, fill = if (pressed) glass.errorTint.copy(alpha = 0.28f) else glass.errorTint, edge = glass.errorEdge, highlight = false)
        TroupeButtonVariant.Secondary, TroupeButtonVariant.Outline ->
            Modifier.glass(shape, fill = if (pressed && enabled) glass.fillPressed else glass.fill)
        TroupeButtonVariant.Ghost ->
            Modifier.clip(shape).background(if (pressed && enabled) glass.fill else Color.Transparent, shape)
        TroupeButtonVariant.Link -> Modifier.clip(shape)
    }

    val contentColor = when {
        !enabled -> palette.disabledForeground
        else -> when (variant) {
            TroupeButtonVariant.Default, TroupeButtonVariant.Composer -> palette.brandForeground
            TroupeButtonVariant.Destructive -> palette.error
            TroupeButtonVariant.Secondary, TroupeButtonVariant.Outline, TroupeButtonVariant.Ghost -> palette.foreground
            TroupeButtonVariant.Link -> palette.brandText
        }
    }
    val primary = variant == TroupeButtonVariant.Default || variant == TroupeButtonVariant.Composer

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (primary && pressed) 0.92f else 1f
            }
            .defaultMinSize(minWidth = 44.dp, minHeight = minHeight)
            .then(surface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            ProvideTextStyle(
                MaterialTheme.typography.titleSmall.copy(fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium),
            ) {
                content()
            }
        }
    }
}

/**
 * 44dp touch-floor icon button matching Troupe's header & toolbar icon controls.
 * Answers with a neutral press fill, never scales (`docs/design/buttons.md`).
 */
@Composable
fun TroupeIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    shape: Shape = CircleShape,
    containerColor: Color = Color.Transparent,
    contentColor: Color = LocalTroupePalette.current.foreground,
    content: @Composable () -> Unit,
) {
    val palette = LocalTroupePalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = when {
        pressed && enabled -> palette.glass.fillPressed
        else -> containerColor
    }
    Box(
        modifier = modifier
            .size(size)
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(bg, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) contentColor else palette.disabledForeground,
        ) {
            content()
        }
    }
}

/** Convenience overload of [TroupeButton] with label, optional leading icon, and loading spinner. */
@Composable
fun TroupeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TroupeButtonVariant = TroupeButtonVariant.Default,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    minHeight: Dp = 44.dp,
    shape: Shape = PillShape,
) {
    TroupeButton(
        onClick = onClick,
        modifier = modifier,
        variant = variant,
        enabled = enabled && !loading,
        minHeight = minHeight,
        shape = shape,
    ) {
        if (loading) {
            TroupeSpinner(size = 16.dp, color = LocalContentColor.current)
        } else if (icon != null) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        androidx.compose.material3.Text(
            text = text,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** Convenience overload of [TroupeIconButton] taking an [ImageVector] and content description. */
@Composable
fun TroupeIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = CircleShape,
    containerColor: Color = Color.Transparent,
    contentColor: Color = LocalTroupePalette.current.foreground,
) {
    TroupeIconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        size = size,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
        )
    }
}
