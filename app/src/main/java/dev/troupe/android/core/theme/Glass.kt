package dev.troupe.android.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

/**
 * Lyrebird "liquid glass" tokens (Wonder file Lyrebird: the glass, ambient and liquid token groups).
 * Dark themes take the file's exact values; light themes derive the same roles from ink alphas
 * so a glass surface still reads as a tint of the canvas instead of a white slab.
 */
@Immutable
data class GlassTokens(
    /** `glass/fill`: resting capsule, card and field fill. */
    val fill: Color,
    /** `glass/fill-strong`: disabled send button, sheets. */
    val fillStrong: Color,
    /** `glass/fill-pressed`: picked row, active chip, pressed control. */
    val fillPressed: Color,
    /** `glass/edge`: 1px ring around every glass surface. */
    val edge: Color,
    /** `glass/highlight`: 1px inner top light. */
    val highlight: Color,
    /** `glass/scrim`: dims the screen behind a sheet. */
    val scrim: Color,
    /** Opaque sheet body: `glass/fill-strong` over the canvas (Compose cannot blur what is behind). */
    val sheet: Color,
    val ambientTroupe: Color,
    val ambientBlue: Color,
    /** `brand/fill` → `brand/fill-deep`: primary button and switch gradient. */
    val brandTop: Color,
    val brandBottom: Color,
    val brandGlow: Color,
    /** `status/warning-tint` and `status/warning-edge`. */
    val warningTint: Color,
    val warningEdge: Color,
    /** `status/error-tint` and its edge. */
    val errorTint: Color,
    val errorEdge: Color,
    /** `surface/terminal`: terminal viewport and code output wells. */
    val terminal: Color,
)

private val LyrebirdDark = GlassTokens(
    fill = Color(0x1ABEC4D2),
    fillStrong = Color(0x26C8CEDC),
    fillPressed = Color(0x38D4DAE8),
    edge = Color(0x29E6EAF2),
    highlight = Color(0x52FAFCFF),
    scrim = Color(0x8C08090C),
    sheet = Color(0x26C8CEDC).compositeOver(Color(0xFF0C0D11)),
    ambientTroupe = Color(0x382A72EE),
    ambientBlue = Color(0x4D96A0B4),
    brandTop = Color(0xFF2A72EE),
    brandBottom = Color(0xFF1F5FD2),
    brandGlow = Color(0x3D2A72EE),
    warningTint = Color(0x24EAB308),
    warningEdge = Color(0x66EAB308),
    errorTint = Color(0x29EF4444),
    errorEdge = Color(0x66EF4444),
    terminal = Color(0xFF0E0F13),
)

val TroupePalette.glass: GlassTokens
    get() = if (isDark) {
        LyrebirdDark
    } else {
        GlassTokens(
            fill = foreground.copy(alpha = 0.05f),
            fillStrong = foreground.copy(alpha = 0.08f),
            fillPressed = foreground.copy(alpha = 0.11f),
            edge = foreground.copy(alpha = 0.12f),
            highlight = Color.White.copy(alpha = 0.9f),
            scrim = Color.Black.copy(alpha = 0.32f),
            sheet = card,
            ambientTroupe = brand.copy(alpha = 0.10f),
            ambientBlue = Color(0x2696A0B4),
            brandTop = brand,
            brandBottom = brandActive,
            brandGlow = brand.copy(alpha = 0.24f),
            warningTint = warning.copy(alpha = 0.12f),
            warningEdge = warning.copy(alpha = 0.40f),
            errorTint = error.copy(alpha = 0.10f),
            errorEdge = error.copy(alpha = 0.40f),
            terminal = card,
        )
    }
