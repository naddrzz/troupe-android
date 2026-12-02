package dev.troupe.android.attention

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.R
import dev.troupe.android.core.theme.LocalTroupePalette
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.theme.tabularNums
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.glass
import kotlinx.coroutines.delay

/**
 * Lyrebird "Attention Section": a `status/warning-tint` card with a `status/warning-edge` ring,
 * an uppercase warning heading and one row per item, oldest first. Nothing when empty.
 */
@Composable
fun AttentionSection(
    items: List<AttentionItem>,
    onOpen: (AttentionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val palette = LocalTroupePalette.current
    val typo = TroupeTheme.typography
    // The ages tick on their own; once a minute is as precise as they read.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(20.dp), fill = palette.glass.warningTint, edge = palette.glass.warningEdge, highlight = false)
            .padding(6.dp),
    ) {
        Text(
            stringResource(R.string.attention_needs_attention).uppercase(),
            style = typo.labelMedium.copy(letterSpacing = 0.6.sp),
            color = palette.warning,
            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp).semantics { heading() },
        )
        items.forEach { item ->
            AttentionRow(item, now, onClick = { onOpen(item) })
        }
    }
}

@Composable
private fun AttentionRow(item: AttentionItem, now: Long, onClick: () -> Unit) {
    val palette = LocalTroupePalette.current
    val typo = TroupeTheme.typography
    val kind = stringResource(
        when (item.kind) {
            AttentionKind.Permission -> R.string.attention_kind_permission
            AttentionKind.Question -> R.string.attention_kind_question
            AttentionKind.Stopped -> R.string.attention_kind_stopped
        },
    )
    val glyph = when (item.kind) {
        AttentionKind.Permission -> TroupeIcons.Shield
        AttentionKind.Question -> CircleHelp
        AttentionKind.Stopped -> CircleAlert
    }
    val name = chatName(item.projectName, item.sessionTitle).let { stringResource(it.res, *it.args.toTypedArray()) }
    val age = DateUtils.getRelativeTimeSpanString(
        item.since,
        maxOf(now, item.since),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
    val description = stringResource(R.string.attention_row_description, kind, name, age)
    val openLabel = stringResource(R.string.attention_open_chat)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = openLabel, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clearAndSetSemantics {
                contentDescription = description
                onClick(label = openLabel) { onClick(); true }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(glyph, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = typo.labelLarge, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kind, style = typo.bodySmall, color = palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            age,
            style = typo.labelMedium.copy(fontWeight = FontWeight.Normal).tabularNums(),
            color = palette.muted,
            maxLines = 1,
        )
    }
}

/** Lucide 24×24 outline (stroke 2, round caps and joins) from SVG path data. */
private fun lucide(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private val CircleHelp: ImageVector by lazy {
    lucide("CircleHelp", "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0", "M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3", "M12 17h.01")
}

private val CircleAlert: ImageVector by lazy {
    lucide("CircleAlert", "M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0", "M12 8v4", "M12 16h.01")
}
