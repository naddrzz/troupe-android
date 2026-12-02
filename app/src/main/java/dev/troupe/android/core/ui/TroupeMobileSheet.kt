package dev.troupe.android.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.troupe.android.core.theme.LocalTroupePalette
import dev.troupe.android.core.theme.glass
import dev.troupe.android.R
import kotlinx.coroutines.launch

/** Navigation stack inside a [TroupeMobileSheet], keeping root sheet height stable across pushes. */
@Stable
class SheetStackState<T : Any> {
    private val stack = mutableStateListOf<T>()
    val top: T? get() = stack.lastOrNull()
    val depth: Int get() = stack.size
    val canPop: Boolean get() = stack.isNotEmpty()

    fun push(route: T) {
        stack.add(route)
    }

    fun pop(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun reset() {
        stack.clear()
    }
}

@Composable
fun <T : Any> rememberSheetStack(): SheetStackState<T> = remember { SheetStackState() }

/** Shared workspace modal with scrollable content and a pinned action area. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TroupeMobileSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    canPop: Boolean = false,
    onPop: (() -> Unit)? = null,
    skipPartiallyExpanded: Boolean = true,
    scrollable: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    icon: ImageVector? = null,
    heightFraction: Float? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalTroupePalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.card,
        contentColor = palette.foreground,
        scrimColor = palette.overlay.copy(alpha = 0.28f),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        contentWindowInsets = { WindowInsets.statusBars },
        dragHandle = null,
        modifier = modifier,
    ) {
        BackHandler(enabled = canPop && onPop != null) {
            onPop?.invoke()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (heightFraction != null) Modifier.fillMaxHeight(heightFraction) else Modifier)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(17.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(palette.muted.copy(alpha = 0.6f)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (icon != null) {
                    Box(
                        Modifier.size(40.dp).background(palette.brand.copy(alpha = 0.16f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    FadeEndText(
                        text = title,
                        color = palette.foreground,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        FadeEndText(
                            text = subtitle,
                            color = palette.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                val pop = onPop.takeIf { canPop }
                TroupeIconButton(
                    onClick = {
                        if (pop != null) {
                            pop()
                        } else if (!closing) {
                            closing = true
                            scope.launch {
                                try {
                                    sheetState.hide()
                                    if (!sheetState.isVisible) dismiss()
                                } finally {
                                    closing = false
                                }
                            }
                        }
                    },
                    enabled = !closing,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        if (pop != null) TroupeIcons.ChevronLeft else TroupeIcons.Close,
                        contentDescription = stringResource(if (pop != null) R.string.wonder_back else R.string.wonder_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            val bodyMod = Modifier
                .fillMaxWidth()
                .weight(1f, fill = heightFraction != null)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp)
            Column(modifier = bodyMod, verticalArrangement = Arrangement.spacedBy(14.dp), content = content)

            if (footer != null) {
                HorizontalDivider(color = palette.hairline)
                Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)) {
                    footer()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Directional transition for subpages inside [TroupeMobileSheet]. */
@Composable
fun <T> SheetStackContent(
    targetState: T,
    depthOf: (T) -> Int,
    content: @Composable (T) -> Unit,
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val travel = with(LocalDensity.current) { 16.dp.roundToPx() } * direction
    AnimatedContent(
        targetState = targetState,
        transitionSpec = {
            val pushing = depthOf(targetState) >= depthOf(initialState)
            val motion = if (pushing) {
                troupeEnter(travel) togetherWith troupeExit(-travel / 2)
            } else {
                troupeEnter(-travel / 2, TroupePopDuration) togetherWith troupeExit(travel)
            }
            motion.using(SizeTransform { _, _ ->
                tween(if (pushing) TroupePushDuration else TroupePopDuration, easing = TroupeEaseOut)
            })
        },
        label = "sheet-stack-content",
    ) { state ->
        val semantics = if (state == targetState) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics { hideFromAccessibility() }
        }
        Box(semantics.fillMaxWidth()) { content(state) }
    }
}

/** Convenience overload of [SheetStackContent] for a nullable root (`null` = depth 0, non-null = depth 1). */
@Composable
fun <T : Any> SheetStackContent(
    current: T?,
    modifier: Modifier = Modifier,
    content: @Composable (T?) -> Unit,
) {
    Box(modifier = modifier) {
        SheetStackContent(
            targetState = current,
            depthOf = { if (it == null) 0 else 1 },
            content = content,
        )
    }
}

/** Label and outlined group of related rows. */
@Composable
fun SheetGroup(
    modifier: Modifier = Modifier,
    label: String? = null,
    surface: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalTroupePalette.current
    val shape = RoundedCornerShape(13.dp)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!label.isNullOrBlank()) {
            GlassSectionLabel(label)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(surface ?: palette.elevated)
                .border(1.dp, palette.hairline, shape),
            content = content,
        )
    }
}

@Composable
fun SheetRowDivider(hasIcon: Boolean = false) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (hasIcon) 44.dp else 12.dp, end = 12.dp),
        color = LocalTroupePalette.current.hairline,
    )
}

/**
 * Row inside a [SheetGroup]: 48dp (1 line) or 56dp (2 lines), 18dp corners. A picked row takes
 * `glass/fill-pressed` with the inner top light, and a selected one adds the `brand/text` tick.
 */
@Composable
fun SheetRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    selected: Boolean = false,
    picked: Boolean = selected,
    destructive: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = icon,
    interactive: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalTroupePalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val isPicked = selected || picked
    val leadingSlot = leading ?: icon
    val titleColor = when {
        !enabled -> palette.disabledForeground
        destructive -> palette.error
        else -> palette.foreground
    }
    val minH = if (subtitle != null) 56.dp else 48.dp
    val surface = when {
        isPicked -> Modifier.background(palette.brand.copy(alpha = 0.14f))
        pressed && enabled -> Modifier.background(if (destructive) palette.destructiveFill else palette.popoverHover)
        else -> Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minH)
            .then(surface)
            .then(if (interactive) Modifier.clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ) else Modifier)
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leadingSlot != null) {
            CompositionLocalProvider(
                LocalContentColor provides when {
                    destructive -> palette.error
                    isPicked -> palette.brandText
                    else -> palette.muted
                },
            ) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { leadingSlot() }
            }
        }
        Column(Modifier.weight(1f)) {
            FadeEndText(
                text = title,
                color = titleColor,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (subtitle != null) FontWeight.Medium else FontWeight.Normal,
                ),
            )
            if (!subtitle.isNullOrBlank()) {
                FadeEndText(text = subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
        if (trailing != null) {
            trailing()
        } else if (selected) {
            Icon(TroupeIcons.Check, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(18.dp))
        } else if (showChevron) {
            Icon(
                TroupeIcons.ChevronRight,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 48dp glass search pill used inside sheets and the drawer. */
@Composable
fun SheetSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(999.dp),
) {
    val palette = LocalTroupePalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .glass(shape, highlight = false)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            TroupeIcons.Search,
            contentDescription = null,
            tint = palette.muted,
            modifier = Modifier.size(18.dp),
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.muted,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.foreground),
                cursorBrush = SolidColor(palette.brandText),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                TroupeIcons.Close,
                contentDescription = "Clear",
                tint = palette.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clickable(onClick = { onValueChange("") }),
            )
        }
    }
}
