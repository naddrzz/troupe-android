package dev.troupe.android.snapshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.core.protocol.TroupeJson
import dev.troupe.android.core.store.PersistenceKeys
import dev.troupe.android.core.store.StoreReadResult
import dev.troupe.android.core.store.WebStoreClient
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIconButton
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.shell.GlassTextField
import dev.troupe.android.terminal.protocol.PreservedTerminal
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

@Serializable
data class PersistedTerminalEntry(
    val id: String,
    val name: String,
    val shell: String,
    val cwd: String? = null,
)

@Serializable
data class PersistedSnapshotDto(
    val id: String,
    val projectId: String,
    val name: String,
    val description: String? = null,
    val createdAt: String,
    val terminals: List<PersistedTerminalEntry> = emptyList(),
    val activeTerminalId: String? = null,
)

@Serializable
data class PersistedSnapshotListDto(
    val snapshots: List<PersistedSnapshotDto> = emptyList(),
    val updatedAt: String = "",
)

/**
 * Snapshots bottom sheet synced with `WebStore` (`device/<id>/snapshots/<projectId>`).
 */
@Composable
fun SnapshotsSheet(
    projectId: String,
    terminals: List<PreservedTerminal>,
    storeClient: WebStoreClient?,
    viewOnly: Boolean,
    onDismiss: () -> Unit,
    onRestoreSnapshot: (PersistedSnapshotDto) -> Unit,
    projectName: String? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val scope = rememberCoroutineScope()

    var snapshots by remember(projectId, storeClient) { mutableStateOf<List<PersistedSnapshotDto>>(emptyList()) }
    var loading by remember(projectId, storeClient) { mutableStateOf(true) }
    var loadSucceeded by remember(projectId, storeClient) { mutableStateOf(false) }
    var error by remember(projectId, storeClient) { mutableStateOf<String?>(null) }
    var saving by remember(projectId, storeClient) { mutableStateOf(false) }
    var nameInput by remember(projectId, storeClient) { mutableStateOf("") }
    /** Id of the snapshot whose restore waits for confirmation. */
    var confirmRestore by remember(projectId, storeClient) { mutableStateOf<String?>(null) }

    fun persist(next: List<PersistedSnapshotDto>, savedNameToClear: String? = null) {
        if (!loadSucceeded || saving) return
        val client = storeClient
        if (client == null) {
            error = "Not connected to server."
            return
        }
        saving = true
        error = null
        scope.launch {
            val encoded = TroupeJson.encodeToJsonElement(
                PersistedSnapshotListDto.serializer(),
                PersistedSnapshotListDto(snapshots = next, updatedAt = Instant.now().toString()),
            )
            when (val res = client.write(PersistenceKeys.snapshots(projectId), encoded, immediate = true)) {
                is dev.troupe.android.core.store.StoreWriteResult.Ok -> {
                    snapshots = next
                    if (savedNameToClear != null && nameInput.trim() == savedNameToClear) {
                        nameInput = ""
                    }
                }
                is dev.troupe.android.core.store.StoreWriteResult.Error -> {
                    error = res.message ?: "Failed to save snapshots."
                }
            }
            saving = false
        }
    }

    LaunchedEffect(projectId, storeClient) {
        loading = true
        loadSucceeded = false
        error = null
        val client = storeClient
        if (client == null) {
            error = "Not connected to server."
            loading = false
            return@LaunchedEffect
        }
        when (val res = client.read(PersistenceKeys.snapshots(projectId))) {
            is StoreReadResult.Found -> {
                val decoded = runCatching {
                    TroupeJson.decodeFromJsonElement(PersistedSnapshotListDto.serializer(), res.data)
                }.getOrNull()
                if (decoded != null) {
                    snapshots = decoded.snapshots
                    loadSucceeded = true
                } else {
                    error = "Could not decode saved snapshots."
                }
            }
            StoreReadResult.NotFound -> {
                snapshots = emptyList()
                loadSucceeded = true
            }
            is StoreReadResult.Error -> {
                error = res.message ?: "Could not load snapshots."
            }
        }
        loading = false
    }

    val restoring = confirmRestore?.let { id -> snapshots.firstOrNull { it.id == id } }
        ?.takeUnless { viewOnly }
    val close = if (restoring != null) ({ confirmRestore = null }) else onDismiss

    TroupeMobileSheet(
        title = stringResource(if (restoring != null) R.string.snapshots_restore_title else R.string.shell_snapshots),
        subtitle = restoring?.name ?: projectName,
        icon = if (restoring != null) TroupeIcons.Refresh else TroupeIcons.Camera,
        heightFraction = .88f,
        canPop = restoring != null,
        onPop = { confirmRestore = null },
        onDismiss = close,
        footer = if (viewOnly) null else ({
            if (restoring != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TroupeButton(
                        text = stringResource(R.string.files_cancel),
                        variant = TroupeButtonVariant.Secondary,
                        onClick = { confirmRestore = null },
                        modifier = Modifier.weight(1f),
                    )
                    TroupeButton(
                        text = stringResource(R.string.snapshots_restore),
                        icon = TroupeIcons.Refresh,
                        onClick = {
                            onDismiss()
                            onRestoreSnapshot(restoring)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                TroupeButton(
                    text = stringResource(R.string.snapshots_save),
                    icon = TroupeIcons.Camera,
                    enabled = loadSucceeded && nameInput.isNotBlank(),
                    loading = saving,
                    onClick = {
                        val name = nameInput.trim()
                        val snapshot = PersistedSnapshotDto(
                            id = UUID.randomUUID().toString(),
                            projectId = projectId,
                            name = name,
                            createdAt = Instant.now().toString(),
                            terminals = terminals.map {
                                PersistedTerminalEntry(
                                    id = it.id,
                                    name = it.shell.substringAfterLast('/'),
                                    shell = it.shell,
                                    cwd = it.cwd,
                                )
                            },
                            activeTerminalId = terminals.firstOrNull()?.id,
                        )
                        persist(listOf(snapshot) + snapshots, savedNameToClear = name)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }),
    ) {
        if (restoring != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.warning.copy(alpha = .09f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(TroupeIcons.History, contentDescription = null, tint = palette.warning)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.snapshots_restore_question), style = typo.titleSmall, color = palette.warning)
                    Text(
                        pluralStringResource(
                            R.plurals.snapshots_restore_confirm,
                            restoring.terminals.size,
                            restoring.name,
                            restoring.terminals.size,
                        ),
                        style = typo.bodySmall,
                        color = palette.foreground,
                    )
                }
            }
            SheetGroup(label = stringResource(R.string.snapshots_details)) {
                restoring.terminals.forEachIndexed { index, terminal ->
                    if (index > 0) SheetRowDivider()
                    SheetRow(
                        title = terminal.name,
                        subtitle = terminal.cwd,
                        leading = { Icon(TroupeIcons.Terminal, contentDescription = null) },
                        enabled = false,
                        onClick = {},
                    )
                }
            }
        } else {
            if (error != null) {
                Text(text = error!!, style = typo.bodySmall, color = palette.destructive)
            }
            if (!viewOnly) {
                GlassTextField(
                    label = stringResource(R.string.snapshots_name_hint),
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    enabled = loadSucceeded && !saving,
                )
            }

            when {
                loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    TroupeSpinner(size = 20.dp)
                }
                !loadSucceeded -> Unit
                snapshots.isEmpty() -> Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(text = stringResource(R.string.snapshots_empty), style = typo.titleSmall, color = palette.foreground)
                    Text(text = stringResource(R.string.snapshots_empty_body), style = typo.bodyMedium, color = palette.mutedForeground)
                }
                else -> SheetGroup(label = stringResource(R.string.snapshots_saved)) {
                    snapshots.forEachIndexed { index, snapshot ->
                        if (index > 0) SheetRowDivider()
                        SheetRow(
                            title = snapshot.name,
                            subtitle = snapshot.createdAt.take(10),
                            value = pluralStringResource(
                                R.plurals.snapshots_terminal_count,
                                snapshot.terminals.size,
                                snapshot.terminals.size,
                            ),
                            leading = { Icon(TroupeIcons.History, contentDescription = null) },
                            enabled = !viewOnly && !saving,
                            onClick = { confirmRestore = snapshot.id },
                            trailing = if (viewOnly) null else ({
                                TroupeIconButton(
                                    icon = TroupeIcons.Trash,
                                    contentDescription = stringResource(R.string.servers_remove),
                                    onClick = { persist(snapshots.filterNot { it.id == snapshot.id }) },
                                    enabled = loadSucceeded && !saving,
                                    iconSize = 17.dp,
                                )
                            }),
                        )
                    }
                }
            }
        }
    }
}
