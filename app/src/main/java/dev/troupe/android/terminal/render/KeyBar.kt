package dev.troupe.android.terminal.render

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.R
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.TroupeIcons

/** Keys the soft keyboard can't type, with the exact sequence each sends. */
enum class TerminalKey(val sequence: String, @StringRes val label: Int, @StringRes val description: Int) {
    Esc("\u001b", R.string.key_esc, R.string.key_esc_description),
    Tab("\t", R.string.key_tab, R.string.key_tab_description),
    CtrlC("\u0003", R.string.key_ctrl_c, R.string.key_ctrl_c_description),
    Left("\u001b[D", R.string.key_left, R.string.key_left_description),
    Up("\u001b[A", R.string.key_up, R.string.key_up_description),
    Down("\u001b[B", R.string.key_down, R.string.key_down_description),
    Right("\u001b[C", R.string.key_right, R.string.key_right_description),
    PageUp("\u001b[5~", R.string.key_page_up, R.string.key_page_up_description),
    PageDown("\u001b[6~", R.string.key_page_down, R.string.key_page_down_description),
}


@Composable
fun KeyBar(
    enabled: Boolean,
    onKey: (TerminalKey) -> Unit,
    onPaste: () -> Unit,
    onToggleKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var navigationOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyRow { stretches ->
            KeyCapButton(stringResource(R.string.terminal_keyboard), enabled, onToggleKeyboard) {
                Icon(TroupeIcons.Keyboard, contentDescription = null, modifier = Modifier.size(17.dp))
            }
            KeyCapButton(stringResource(R.string.key_paste), enabled, onPaste) {
                Icon(TroupeIcons.ClipboardPaste, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            val stretchKey = if (stretches) Modifier.weight(1f) else Modifier
            PrimaryKeys.forEach { key -> TerminalKeyButton(key, enabled, onKey, stretchKey) }
            KeyCapButton(
                description = stringResource(if (navigationOpen) R.string.terminal_navigation_close else R.string.terminal_navigation_open),
                enabled = enabled,
                onClick = { navigationOpen = !navigationOpen },
            ) {
                Icon(
                    if (navigationOpen) TroupeIcons.ChevronDown else TroupeIcons.ArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (navigationOpen) KeyRow { stretches ->
            val stretchKey = if (stretches) Modifier.weight(1f) else Modifier
            NavigationKeys.forEach { key -> TerminalKeyButton(key, enabled, onKey, stretchKey) }
        }
    }
}

private val PrimaryKeys = listOf(TerminalKey.Esc, TerminalKey.Tab, TerminalKey.CtrlC)
private val NavigationKeys = listOf(TerminalKey.Left, TerminalKey.Up, TerminalKey.Down, TerminalKey.Right, TerminalKey.PageUp, TerminalKey.PageDown)
private val KeyShape = RoundedCornerShape(8.dp)

@Composable
private fun KeyRow(content: @Composable RowScope.(stretches: Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stretches = maxWidth >= 318.dp && LocalDensity.current.fontScale <= 1.3f
        Row(
            modifier = if (stretches) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = { content(stretches) },
        )
    }
}

@Composable
private fun TerminalKeyButton(
    key: TerminalKey,
    enabled: Boolean,
    onKey: (TerminalKey) -> Unit,
    modifier: Modifier,
) {
    KeyCapButton(stringResource(key.description), enabled, { onKey(key) }, modifier) {
        Text(
            text = stringResource(if (key == TerminalKey.CtrlC) R.string.terminal_control_c_short else key.label),
            fontFamily = MonoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun KeyCapButton(
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = TroupeTheme.palette
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(KeyShape)
            .background(palette.elevated)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) palette.foreground else palette.disabledForeground) {
            content()
        }
    }
}
