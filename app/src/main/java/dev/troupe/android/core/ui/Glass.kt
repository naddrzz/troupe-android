package dev.troupe.android.core.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.core.theme.LocalTroupePalette
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass

/** Lyrebird's corner radii: rows inside a group, groups and cards, fields, sheet tops. */
object GlassRadius {
    val Row = RoundedCornerShape(18.dp)
    val Group = RoundedCornerShape(22.dp)
    val Field = RoundedCornerShape(16.dp)
    val Composer = RoundedCornerShape(26.dp)
    val Sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
}

/**
 * Lyrebird's "Ambient Light Field": the canvas plus four soft elliptical glows
 * (troupe blue top-left and bottom-right, cool grey top-right and bottom-left).
 */
@Composable
fun Modifier.ambientLightField(): Modifier {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    return background(palette.background).drawBehind {
        glow(glass.ambientTroupe, cx = 0.10f, cy = 0.03f, rx = 0.55f, ry = 0.26f, stop = 0.70f)
        glow(glass.ambientTroupe, cx = 0.98f, cy = 0.80f, rx = 0.45f, ry = 0.22f, stop = 0.72f)
        glow(glass.ambientBlue, cx = 0.92f, cy = 0.28f, rx = 0.70f, ry = 0.38f, stop = 0.70f)
        glow(glass.ambientBlue, cx = 0.08f, cy = 0.96f, rx = 0.80f, ry = 0.40f, stop = 0.70f)
    }
}

/** CSS `radial-gradient(rx ry at cx cy, color 0%, transparent stop)`, all as fractions of the box. */
private fun DrawScope.glow(color: Color, cx: Float, cy: Float, rx: Float, ry: Float, stop: Float) {
    val center = Offset(size.width * cx, size.height * cy)
    val radiusX = size.width * rx
    val radiusY = size.height * ry
    scale(scaleX = 1f, scaleY = radiusY / radiusX, pivot = center) {
        drawRect(
            brush = Brush.radialGradient(
                0f to color,
                stop to color.copy(alpha = 0f),
                center = center,
                radius = radiusX,
            ),
            topLeft = Offset(center.x - radiusX, center.y - radiusX),
            size = Size(radiusX * 2, radiusX * 2),
        )
    }
}

/**
 * A Lyrebird glass surface: translucent `glass/fill`, a 1dp `glass/edge` ring, and (when [highlight])
 * the 1px inner top light that fades into the ring a few dp down the edge.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    fill: Color = TroupeTheme.palette.glass.fill,
    edge: Color = TroupeTheme.palette.glass.edge,
    highlight: Boolean = true,
    elevated: Boolean = false,
): Modifier {
    val glass = TroupeTheme.palette.glass
    val ring = if (highlight) {
        Brush.verticalGradient(0f to glass.highlight, 1f to edge, startY = 0f, endY = 36f)
    } else {
        Brush.verticalGradient(listOf(edge, edge))
    }
    return this
        .then(if (elevated) Modifier.shadow(20.dp, shape, ambientColor = Color.Black, spotColor = Color.Black) else Modifier)
        .clip(shape)
        .background(fill, shape)
        .border(1.dp, ring, shape)
}

/** `brand/fill` → `brand/fill-deep` liquid fill with the inner top light, for primary buttons and switches. */
@Composable
fun Modifier.liquidBrand(shape: Shape): Modifier {
    val glass = TroupeTheme.palette.glass
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(glass.brandTop, glass.brandBottom)), shape)
        .border(1.dp, Brush.verticalGradient(0f to glass.highlight, 1f to Color.Transparent, startY = 0f, endY = 20f), shape)
}

/** A text field box: `glass/fill`, 16dp radius, 1.5dp `brand/text` ring when focused, `status/error` when rejected. */
@Composable
fun Modifier.glassField(focused: Boolean = false, error: Boolean = false, shape: Shape = GlassRadius.Field): Modifier {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    return when {
        error -> clip(shape).background(glass.errorTint.copy(alpha = 0.08f), shape).border(1.5.dp, palette.error, shape)
        focused -> clip(shape).background(glass.fill, shape).border(1.5.dp, palette.brandText, shape)
        else -> glass(shape)
    }
}

/** Uppercase 12sp section label (`tracking 0.6px`), with an optional right-aligned hint. */
@Composable
fun GlassSectionLabel(text: String, modifier: Modifier = Modifier, hint: String? = null, hintColor: Color? = null) {
    val palette = LocalTroupePalette.current
    val typo = TroupeTheme.typography
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text.uppercase(),
            color = palette.muted,
            style = typo.labelMedium.copy(letterSpacing = 0.6.sp),
            modifier = Modifier.weight(1f, fill = false),
        )
        if (hint != null) {
            Text(
                text = hint,
                color = hintColor ?: palette.muted,
                style = typo.labelMedium.copy(fontWeight = FontWeight.Normal),
                maxLines = 1,
            )
        }
    }
}

/** Lyrebird switch: 52×32 track, liquid brand gradient when on, glass when off, 26dp light thumb. */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = TroupeTheme.palette
    val track = RoundedCornerShape(50)
    val thumbOffset by animateDpAsState(if (checked) 20.dp else 0.dp, label = "glass-switch")
    Box(
        modifier = modifier
            .size(width = 52.dp, height = 32.dp)
            .then(if (checked) Modifier.liquidBrand(track) else Modifier.glass(track, fill = palette.glass.fillStrong, highlight = false))
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                } else {
                    Modifier
                },
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .background(if (enabled) palette.foreground else palette.disabledForeground, CircleShape),
        )
    }
}

/** 44dp round glass button with an icon, as in Lyrebird sheet headers (close, back). */
@Composable
fun GlassIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 18.dp,
    enabled: Boolean = true,
) {
    TroupeIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier.glass(CircleShape, highlight = false),
        size = size,
        iconSize = iconSize,
        shape = CircleShape,
        enabled = enabled,
    )
}
