package dev.troupe.android.servers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.troupe.android.R
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.GlassSwitch
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.ambientLightField
import dev.troupe.android.core.ui.glass
import dev.troupe.android.core.ui.glassField
import dev.troupe.android.core.ui.liquidBrand
import dev.troupe.android.shell.GlassFieldLabel
import dev.troupe.android.shell.GlassTextField
import dev.troupe.android.terminal.protocol.PROTOCOL_VERSION

private val ServerRowShape = RoundedCornerShape(20.dp)

@Composable
fun ServersScreen(
    onPair: () -> Unit,
    onOpenServer: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: ServersViewModel = hiltViewModel(),
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.probe() }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    val palette = TroupeTheme.palette
    Column(
        Modifier
            .fillMaxSize()
            .ambientLightField()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ServersHeader(
            showPair = !rows.isNullOrEmpty(),
            onBack = onBack,
            onPair = onPair,
            onOpenSettings = onOpenSettings,
        )
        val list = rows ?: return@Column
        if (list.isEmpty()) {
            EmptyServers(onPair, Modifier.weight(1f))
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(24.dp))
                        .padding(4.dp),
                ) {
                    list.forEach { row ->
                        key(row.server.id) {
                            ServerRowItem(
                                row,
                                onClick = { onOpenServer(row.server.id) },
                                onEdit = { editing = row.server.id },
                                onRemove = { removing = row.server.id },
                                onStayConnected = { viewModel.setStayConnected(row.server.id, it) },
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.servers_hint),
                    style = TroupeTheme.typography.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
        list.firstOrNull { it.server.id == editing }?.let { row ->
            key(row.server.id) {
                EditServerSheet(
                    server = row.server,
                    status = row.status,
                    onSave = { name, stayConnected ->
                        if (name.trim() != row.server.name) viewModel.rename(row.server.id, name)
                        if (stayConnected != row.server.stayConnected) viewModel.setStayConnected(row.server.id, stayConnected)
                        editing = null
                    },
                    onRemove = {
                        editing = null
                        removing = row.server.id
                    },
                    onDismiss = { editing = null },
                )
            }
        }
        list.firstOrNull { it.server.id == removing }?.let { row ->
            RemoveDialog(
                name = row.server.name,
                onConfirm = { viewModel.remove(row.server.id); removing = null },
                onDismiss = { removing = null },
            )
        }
    }
}

/** Lyrebird header capsule: 56dp glass pill with back, title, Pair and Settings. */
@Composable
private fun ServersHeader(showPair: Boolean, onBack: (() -> Unit)?, onPair: () -> Unit, onOpenSettings: () -> Unit) {
    val palette = TroupeTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp)
            .height(56.dp)
            .glass(CircleShape, elevated = true)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (onBack != null) {
            TroupeIconButton(TroupeIcons.ChevronLeft, stringResource(R.string.action_back), onBack)
        }
        Text(
            stringResource(R.string.servers_title),
            style = TroupeTheme.typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),
            color = palette.foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = if (onBack == null) 10.dp else 4.dp, end = 4.dp)
                .semantics { heading() },
        )
        if (showPair) {
            TroupeIconButton(TroupeIcons.Plus, stringResource(R.string.servers_pair_action), onPair)
        }
        TroupeIconButton(TroupeIcons.Settings, stringResource(R.string.servers_settings), onOpenSettings)
    }
}

@Composable
private fun EmptyServers(onPair: () -> Unit, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.servers_empty_title), style = TroupeTheme.typography.titleLarge, color = palette.foreground)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.servers_empty_body),
            style = TroupeTheme.typography.bodyMedium,
            color = palette.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        TroupeButton(
            text = stringResource(R.string.servers_pair_action),
            icon = TroupeIcons.Plus,
            onClick = onPair,
            minHeight = 52.dp,
        )
    }
}

/** Rounded `glass/fill-strong` tile holding the server glyph. */
@Composable
private fun ServerTile(size: Dp, radius: Dp, iconSize: Dp, highlight: Boolean) {
    val palette = TroupeTheme.palette
    Box(
        Modifier
            .size(size)
            .glass(RoundedCornerShape(radius), fill = palette.glass.fillStrong, edge = Color.Transparent, highlight = highlight),
        contentAlignment = Alignment.Center,
    ) {
        Icon(TroupeIcons.Server, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun statusLook(status: ServerStatus): Pair<Color, Int> {
    val palette = TroupeTheme.palette
    return when (status) {
        ServerStatus.Checking -> palette.muted to R.string.servers_status_checking
        ServerStatus.Connected -> palette.success to R.string.servers_status_connected
        ServerStatus.Unreachable -> palette.warning to R.string.servers_status_unreachable
        ServerStatus.TokenRejected -> palette.error to R.string.servers_status_token_rejected
        ServerStatus.Unsupported -> palette.error to R.string.servers_status_unsupported
    }
}

/**
 * Tap opens the server; long-press, the overflow button and TalkBack actions all offer Edit,
 * Remove and the "Stay connected in background" toggle.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerRowItem(
    row: ServerRow,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onStayConnected: (Boolean) -> Unit,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var menuOpen by remember { mutableStateOf(false) }
    val editLabel = stringResource(R.string.servers_edit)
    val removeLabel = stringResource(R.string.servers_remove)
    val stayConnected = row.server.stayConnected
    val stayActionLabel = stringResource(if (stayConnected) R.string.servers_stay_connected_turn_off else R.string.servers_stay_connected_turn_on)
    val (statusColor, statusLabel) = statusLook(row.status)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .then(
                if (menuOpen) {
                    Modifier.glass(ServerRowShape, fill = palette.glass.fillPressed, edge = Color.Transparent)
                } else {
                    Modifier.clip(ServerRowShape)
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(editLabel) { onEdit(); true },
                    CustomAccessibilityAction(removeLabel) { onRemove(); true },
                    CustomAccessibilityAction(stayActionLabel) { onStayConnected(!stayConnected); true },
                )
            }
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ServerTile(size = 36.dp, radius = 12.dp, iconSize = 17.dp, highlight = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(row.server.name, style = typo.titleSmall, color = palette.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                row.server.address.baseUrl.toString(),
                style = typo.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                Text(stringResource(statusLabel), style = typo.labelMedium, color = palette.secondary, maxLines = 1)
                if (stayConnected) {
                    Text(
                        stringResource(R.string.servers_stays_connected_short),
                        style = typo.labelMedium.copy(fontWeight = FontWeight.Normal),
                        color = palette.brandText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Box {
            TroupeIconButton(onClick = { menuOpen = true }, contentColor = palette.muted) {
                Icon(
                    painterResource(R.drawable.ic_more_vertical),
                    contentDescription = stringResource(R.string.servers_row_actions, row.server.name),
                    modifier = Modifier.size(18.dp),
                )
            }
            RowActionsMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                stayConnected = stayConnected,
                onEdit = { menuOpen = false; onEdit() },
                onStayConnected = { menuOpen = false; onStayConnected(it) },
                onRemove = { menuOpen = false; onRemove() },
            )
        }
    }
}

/** Glass popover: Edit server, the Stay connected checkbox, a hairline, then Remove in red. */
@Composable
private fun RowActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    stayConnected: Boolean,
    onEdit: () -> Unit,
    onStayConnected: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val palette = TroupeTheme.palette
    val glass = palette.glass
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(300.dp).padding(horizontal = 6.dp),
        shape = ServerRowShape,
        containerColor = palette.elevated,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, glass.edge),
    ) {
        MenuItem(icon = TroupeIcons.Edit, label = stringResource(R.string.servers_edit), onClick = onEdit)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(MenuItemShape)
                .background(glass.fill)
                .toggleable(value = stayConnected, role = Role.Checkbox, onValueChange = onStayConnected)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.servers_stay_connected),
                style = TroupeTheme.typography.bodyMedium,
                color = palette.foreground,
                modifier = Modifier.weight(1f),
            )
            GlassCheckbox(stayConnected)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(1.dp)
                .background(glass.edge),
        )
        MenuItem(icon = TroupeIcons.Trash, label = stringResource(R.string.servers_remove), destructive = true, onClick = onRemove)
    }
}

private val MenuItemShape = RoundedCornerShape(14.dp)

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit, destructive: Boolean = false) {
    val palette = TroupeTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(MenuItemShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (destructive) palette.error else palette.muted, modifier = Modifier.size(16.dp))
        Text(label, style = TroupeTheme.typography.bodyMedium, color = if (destructive) palette.error else palette.foreground)
    }
}

/** 20dp Lyrebird checkbox: brand liquid with a tick when on, glass when off. Decorative; the row toggles. */
@Composable
private fun GlassCheckbox(checked: Boolean) {
    val palette = TroupeTheme.palette
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .size(20.dp)
            .then(if (checked) Modifier.liquidBrand(shape) else Modifier.glass(shape, fill = palette.glass.fillStrong, highlight = false)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(TroupeIcons.Check, contentDescription = null, tint = palette.brandForeground, modifier = Modifier.size(14.dp))
        }
    }
}

/** "Edit server": name, the address and token as stored, Stay connected, Save, Remove. */
@Composable
internal fun EditServerSheet(
    server: PairedServer,
    onSave: (name: String, stayConnected: Boolean) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    status: ServerStatus? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val glass = palette.glass
    var name by rememberSaveable(server.id) { mutableStateOf(server.name) }
    var stayConnected by rememberSaveable(server.id) { mutableStateOf(server.stayConnected) }
    val fieldShape = RoundedCornerShape(12.dp)
    TroupeMobileSheet(
        title = stringResource(R.string.servers_edit),
        subtitle = server.name,
        icon = TroupeIcons.Server,
        onDismiss = onDismiss,
        footer = {
            TroupeButton(
                text = stringResource(R.string.servers_edit_save),
                icon = TroupeIcons.Check,
                onClick = { onSave(name, stayConnected) },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        if (status != null) {
            // Status strip
            val (statusColor, statusLabel) = statusLook(status)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(fieldShape)
                    .background(glass.fill)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ServerTile(size = 32.dp, radius = 10.dp, iconSize = 16.dp, highlight = false)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                        Text(
                            stringResource(statusLabel),
                            style = typo.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (status == ServerStatus.Checking) palette.muted else statusColor,
                        )
                    }
                    Text(
                        if (status == ServerStatus.Connected) {
                            stringResource(R.string.servers_protocol_line, PROTOCOL_VERSION)
                        } else {
                            server.address.host
                        },
                        style = typo.bodySmall,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        GlassTextField(
            label = stringResource(R.string.servers_name_label),
            value = name,
            onValueChange = { name = it },
        )

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassFieldLabel(stringResource(R.string.servers_address_label))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).glassField().padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    server.address.baseUrl.toString(),
                    style = typo.bodyLarge,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val tokenLabel = stringResource(R.string.servers_token_label)
            val tokenText = stringResource(if (server.hasToken) R.string.servers_token_stored else R.string.servers_token_none)
            GlassFieldLabel(tokenLabel)
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .glassField()
                    .padding(horizontal = 14.dp)
                    .semantics { contentDescription = "$tokenLabel: $tokenText" },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (server.hasToken) {
                    Text(
                        "••••••••••••",
                        style = typo.bodyLarge.copy(letterSpacing = 2.sp),
                        color = palette.foreground,
                        maxLines = 1,
                    )
                } else {
                    Text(tokenText, style = typo.bodyLarge, color = palette.muted, maxLines = 1)
                }
            }
            if (server.hasToken) {
                Text(
                    tokenText,
                    style = typo.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(fieldShape)
                .background(glass.fill)
                .toggleable(value = stayConnected, role = Role.Switch, onValueChange = { stayConnected = it })
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.servers_stay_connected), style = typo.bodyMedium, color = palette.foreground)
                Text(stringResource(R.string.servers_stay_connected_hint), style = typo.bodySmall, color = palette.muted)
            }
            Box(Modifier.size(width = 52.dp, height = 44.dp), contentAlignment = Alignment.Center) {
                GlassSwitch(checked = stayConnected, onCheckedChange = null)
            }
        }


        TroupeButton(
            onClick = onRemove,
            variant = TroupeButtonVariant.Ghost,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(TroupeIcons.Trash, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.servers_edit_remove), color = palette.error)
        }
    }
}

@Composable
private fun RemoveDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.servers_remove_title, name)) },
        text = { Text(stringResource(R.string.servers_remove_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.servers_remove), color = TroupeTheme.palette.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.servers_cancel)) } },
    )
}
