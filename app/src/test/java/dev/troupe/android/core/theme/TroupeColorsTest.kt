package dev.troupe.android.core.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class TroupeColorsTest {
    @Test fun darkPaletteMatchesTermul() {
        val p = TroupeColors.Dark
        assertEquals(Color(0xFF0C0D11), p.background)
        assertEquals(Color(0xFF13151A), p.card)
        assertEquals(Color(0xFF1D1F25), p.elevated)
        assertEquals(OklchColor.parseHexColor(OklchColor.holdHue("#0c0d11", OklchColor.hexToOklch("#262830").l)), p.border)
        assertEquals(Color(0xFFF2F4F8), p.foreground)
        assertEquals(Color(0xFFD2D5DC), p.secondary)
        assertEquals(Color(0xFF9CA1AC), p.muted)
        assertEquals(Color(0xFF2A70EB), p.brand)
        assertEquals(Color(0xFF6EA8FF), p.brandText)
        assertEquals(Color(0xFF22C55E), p.success)
        assertEquals(Color(0xFFEAB308), p.warning)
        // #ef4444 lifted to 4.5:1 against the Lyrebird #1d1f25 surface.
        assertEquals(Color(0xFFF34847), p.error)
        assertEquals(Color(0xFF38BDF8), p.info)
    }

    @Test fun lightPaletteMatchesTermul() {
        val p = TroupeColors.Light
        assertEquals(Color(0xFFFCFCFC), p.background)
        assertEquals(Color(0xFFFFFFFF), p.card)
        assertEquals(Color(0xFFEDEDED), p.border)
        assertEquals(Color(0xFF202020), p.foreground)
    }
}
