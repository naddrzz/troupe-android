package dev.troupe.android.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.troupe.android.R
import dev.troupe.android.attention.AttentionItem
import dev.troupe.android.attention.AttentionSection
import dev.troupe.android.core.net.ApiResult
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeColors
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.CountBadge
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.SheetStackContent
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.core.ui.glassField
import dev.troupe.android.core.ui.rememberSheetStack
import dev.troupe.android.servers.PairedServer
import dev.troupe.android.workspace.BrowseDirectoryResponse
import dev.troupe.android.workspace.ProjectApi
import dev.troupe.android.workspace.WorkspaceShellState
import kotlinx.coroutines.launch

private sealed interface ProjectSheetRoute {
    data object Servers : ProjectSheetRoute
    data object AddProject : ProjectSheetRoute
}

/**
 * Stacked bottom sheet for switching Projects, switching Paired Servers, and creating a new
 * Project directly from Android by browsing the server's filesystem (`GET /fs/browse` + `POST /projects`).
 */
@Composable
fun ProjectAndServerSheet(
    state: WorkspaceShellState,
    projectApi: ProjectApi,
    tokenProvider: suspend () -> String?,
    onDismiss: () -> Unit,
    onSelectProject: (String) -> Unit,
    onSetDefaultProject: (String) -> Unit,
    onCreateProject: (name: String, path: String, color: String, onDone: (String?) -> Unit) -> Unit,
    onSelectServer: (String) -> Unit,
    onAddServer: () -> Unit,
    onOpenChat: (sessionId: String, title: String?, projectId: String?) -> Unit = { _, _, _ -> },
    onShowingProjectsRoot: (Boolean) -> Unit = {},
) {
    val stack = rememberSheetStack<ProjectSheetRoute>()
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography

    val form = if (stack.top == ProjectSheetRoute.AddProject) {
        remember(state.activeServer?.id) { ProjectCreationForm() }
    } else {
        null
    }
    fun create(name: String, path: String, color: String, onDone: (String?) -> Unit) {
        onCreateProject(name, path, color) { error ->
            onDone(error)
            if (error == null) onDismiss()
        }
    }
    val showFooter = when (stack.top) {
        null, ProjectSheetRoute.AddProject -> !state.viewOnly && state.activeServer != null
        ProjectSheetRoute.Servers -> true
    }

    LaunchedEffect(stack.top) {
        onShowingProjectsRoot(stack.top == null)
    }

    val title = when (stack.top) {
        null -> stringResource(R.string.projects_title)
        ProjectSheetRoute.Servers -> stringResource(R.string.projects_paired_servers)
        ProjectSheetRoute.AddProject -> stringResource(R.string.shell_add_project)
    }
    val subtitle = when (stack.top) {
        null -> stringResource(R.string.projects_paired_servers)
        ProjectSheetRoute.Servers -> stringResource(R.string.shell_switch_server)
        ProjectSheetRoute.AddProject -> state.activeServer?.name
    }

    TroupeMobileSheet(
        title = title,
        subtitle = subtitle,
        icon = if (stack.top == ProjectSheetRoute.Servers) TroupeIcons.Server else TroupeIcons.Folder,
        heightFraction = .88f,
        onDismiss = onDismiss,
        canPop = stack.canPop,
        onPop = { stack.pop() },
        footer = if (!showFooter) null else ({
            when (stack.top) {
                null -> TroupeButton(
                    text = stringResource(R.string.shell_add_project),
                    icon = TroupeIcons.Plus,
                    onClick = { stack.push(ProjectSheetRoute.AddProject) },
                    minHeight = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                ProjectSheetRoute.Servers -> TroupeButton(
                    text = stringResource(R.string.servers_pair_action),
                    icon = TroupeIcons.Plus,
                    onClick = {
                        onDismiss()
                        onAddServer()
                    },
                    minHeight = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
                ProjectSheetRoute.AddProject -> form?.let { ProjectCreationAction(it, ::create) } ?: Unit
            }
        }),
    ) {
        SheetStackContent(
            current = stack.top,
            modifier = Modifier.fillMaxWidth(),
        ) { route ->
            when (route) {
                null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Active Paired Server card -> pushes the Servers switcher
                        state.activeServer?.let { server ->
                            val otherServersAttention = state.attentionItemsByServer
                                .filterKeys { it != server.id }
                                .values
                                .sumOf { it.size }
                            SheetGroup(label = stringResource(R.string.projects_paired_server)) {
                                SheetRow(
                                    title = server.name,
                                    subtitle = serverDetail(server),
                                    value = stringResource(R.string.shell_switch_server),
                                    leading = { Icon(TroupeIcons.Server, contentDescription = null) },
                                    trailing = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            CountBadge(count = otherServersAttention, tone = palette.warning)
                                            Icon(TroupeIcons.ChevronRight, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { stack.push(ProjectSheetRoute.Servers) },
                                )
                            }
                        }

                        // Attention rows directly above the Projects list (#12)
                        if (state.attentionItems.isNotEmpty()) {
                            AttentionSection(
                                items = state.attentionItems,
                                onOpen = { item ->
                                    onDismiss()
                                    onOpenChat(item.sessionId, item.sessionTitle, item.projectId)
                                },
                            )
                        }

                        // Active server's projects
                        val visibleProjects = state.projects.filterNot { it.isArchived }
                        if (visibleProjects.isEmpty()) {
                            Text(
                                text = stringResource(R.string.projects_empty),
                                style = typo.bodyMedium,
                                color = palette.mutedForeground,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            )
                        } else {
                            SheetGroup(label = stringResource(R.string.projects_title)) {
                                visibleProjects.forEachIndexed { index, project ->
                                    if (index > 0) SheetRowDivider()
                                    val isSelected = project.id == state.activeProject?.id
                                    val isDefault = project.id == state.defaultProjectId || project.isDefault
                                    SheetRow(
                                        title = project.name,
                                        subtitle = project.path,
                                        selected = isSelected,
                                        leading = {
                                            Icon(
                                                TroupeIcons.Folder,
                                                contentDescription = null,
                                                tint = TroupeColors.project(project.color),
                                            )
                                        },
                                        trailing = {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (isDefault) {
                                                Text(stringResource(R.string.projects_default_badge), style = typo.labelMedium, color = palette.brandText)
                                            } else if (isSelected && !state.viewOnly) {
                                                Text(
                                                    text = stringResource(R.string.shell_set_default),
                                                    style = typo.labelMedium,
                                                    color = palette.brandText,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable(role = Role.Button) { onSetDefaultProject(project.id) }
                                                        .padding(horizontal = 8.dp, vertical = 14.dp),
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    TroupeIcons.Check,
                                                    contentDescription = null,
                                                    tint = palette.brandText,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            } else {
                                                Icon(TroupeIcons.ChevronRight, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
                                            }
                                            }
                                        },
                                        onClick = {
                                            onSelectProject(project.id)
                                            onDismiss()
                                        },
                                    )
                                }
                            }
                        }

                    }
                }

                ProjectSheetRoute.Servers -> {
                    ServersSwitcherContent(
                        servers = state.servers,
                        activeServerId = state.activeServer?.id,
                        attentionByServer = state.attentionItemsByServer,
                        onSelect = { id ->
                            onSelectServer(id)
                            onDismiss()
                        },
                    )
                }

                ProjectSheetRoute.AddProject -> {
                    val server = state.activeServer
                    if (server != null && form != null && !state.viewOnly) {
                        AddProjectContent(
                            server = server,
                            projectApi = projectApi,
                            tokenProvider = tokenProvider,
                            onCreate = ::create,
                            form = form,
                            showAction = false,
                        )
                    }

                }
            }
        }
    }
}

@Composable
private fun serverDetail(server: PairedServer): String =
    if (server.stayConnected) {
        "${server.address.host} · ${stringResource(R.string.servers_stays_connected)}"
    } else {
        server.address.host
    }

@Composable
private fun ServersSwitcherContent(
    servers: List<PairedServer>,
    activeServerId: String?,
    attentionByServer: Map<String, List<AttentionItem>>,
    onSelect: (String) -> Unit,
) {
    val palette = TroupeTheme.palette
    SheetGroup(label = stringResource(R.string.projects_paired_servers)) {
        servers.forEachIndexed { index, server ->
            if (index > 0) SheetRowDivider()
            val attentionCount = attentionByServer[server.id]?.size ?: 0
            val isActive = server.id == activeServerId
            SheetRow(
                title = server.name,
                subtitle = serverDetail(server),
                selected = isActive,
                leading = { Icon(TroupeIcons.Server, contentDescription = null) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CountBadge(count = attentionCount, tone = palette.warning)
                        if (isActive) {
                            Icon(TroupeIcons.Check, contentDescription = null, tint = palette.brandText, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                onClick = { onSelect(server.id) },
            )
        }
    }
}

/** Lyrebird field label: 13sp Medium `text/secondary`, inset 4dp. */
@Composable
internal fun GlassFieldLabel(text: String) {
    Text(
        text = text,
        style = TroupeTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = TroupeTheme.palette.secondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** Labelled Lyrebird text field: 52dp glass box, brand ring while focused, optional trailing control. */
@Composable
internal fun GlassTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val textStyle = (if (mono) typo.bodyLarge.copy(fontFamily = MonoFamily) else typo.bodyLarge).copy(color = palette.foreground)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GlassFieldLabel(label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .glassField(focused = focused)
                .padding(start = 14.dp, end = if (trailing != null) 4.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(palette.brandText),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                interactionSource = interaction,
                modifier = Modifier.weight(1f).semantics { contentDescription = label },
            )
            trailing?.invoke()
        }
    }
}

internal class ProjectCreationForm {
    var selectedPath by mutableStateOf("")
    var name by mutableStateOf("")
    var color by mutableStateOf("blue")
    var submitting by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
}

@Composable
private fun ProjectCreationAction(
    form: ProjectCreationForm,
    onCreate: (name: String, path: String, color: String, onDone: (String?) -> Unit) -> Unit,
) {
    TroupeButton(
        text = stringResource(R.string.shell_create_project),
        icon = TroupeIcons.Plus,
        enabled = form.selectedPath.isNotBlank(),
        loading = form.submitting,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            form.submitting = true
            form.error = null
            val path = form.selectedPath.trim()
            onCreate(form.name.trim().ifEmpty { path.trimEnd('/').substringAfterLast('/') }, path, form.color) { error ->
                form.submitting = false
                form.error = error
            }
        },
    )
}

/** Names a Project and picks its folder by browsing the server (`GET /fs/browse`). */
@Composable
internal fun AddProjectContent(
    server: PairedServer,
    projectApi: ProjectApi,
    tokenProvider: suspend () -> String?,
    onCreate: (name: String, path: String, color: String, onDone: (String?) -> Unit) -> Unit,
    form: ProjectCreationForm = remember(server.id) { ProjectCreationForm() },
    showAction: Boolean = true,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val scope = rememberCoroutineScope()

    var currentBrowse by remember { mutableStateOf<BrowseDirectoryResponse?>(null) }
    var loadingDir by remember { mutableStateOf(true) }
    /** The folder last asked for, which is the one to ask again when it failed. */
    var requestedPath by remember { mutableStateOf<String?>(null) }
    var browseError by remember { mutableStateOf<String?>(null) }
    /** Counts browse requests, so only the answer to the latest one is shown. */
    val browseRequests = remember { intArrayOf(0) }

    fun loadDir(path: String?) {
        requestedPath = path
        val request = ++browseRequests[0]
        loadingDir = true
        browseError = null
        scope.launch {
            val token = tokenProvider()
            val res = projectApi.browseDirectory(server.address, token, path)
            // Something was asked for after this: a late answer must not replace it.
            if (request != browseRequests[0]) return@launch
            when (res) {
                is ApiResult.Ok -> {
                    currentBrowse = res.value
                    if (form.selectedPath.isBlank() || path != null) {
                        form.selectedPath = res.value.currentPath
                        if (form.name.isBlank()) {
                            form.name = res.value.currentPath.trimEnd('/').substringAfterLast('/')
                        }
                    }
                    loadingDir = false
                }
                is ApiResult.ServerError -> {
                    browseError = res.message
                    loadingDir = false
                }
                else -> {
                    browseError = "Could not browse server directories."
                    loadingDir = false
                }
            }
        }
    }

    LaunchedEffect(Unit) { loadDir(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassTextField(
            label = stringResource(R.string.servers_name_label),
            value = form.name,
            onValueChange = { form.name = it },
        )

        GlassTextField(
            label = stringResource(R.string.shell_project_path_label),
            value = form.selectedPath,
            onValueChange = { form.selectedPath = it },
            mono = true,
            // Go opens the typed folder: the way to one the list below does not show.
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { form.selectedPath.trim().takeIf { it.isNotEmpty() }?.let { loadDir(it) } }),
        )

        GlassFieldLabel(stringResource(R.string.projects_color_label))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TroupeColors.projectColorNames.take(8).forEach { colorName ->
                val isPicked = colorName == form.color
                val description = stringResource(R.string.projects_color_description, colorName)
                Box(
                    modifier = Modifier
                        .weight(1f).height(44.dp)
                        .clip(CircleShape)
                        .selectable(selected = isPicked, role = Role.RadioButton) { form.color = colorName }
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPicked) {
                        Box(Modifier.size(36.dp).border(2.dp, palette.foreground, CircleShape))
                    }
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(TroupeColors.project(colorName)),
                    )
                }
            }
        }

        // Server folder browser
        Text(
            text = currentBrowse?.currentPath ?: stringResource(R.string.shell_browse_folders),
            style = typo.labelMedium.copy(fontFamily = MonoFamily),
            color = palette.mutedForeground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        if (loadingDir) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                TroupeSpinner(size = 20.dp)
            }
        } else if (browseError != null) {
            Text(text = browseError!!, style = typo.bodySmall, color = palette.destructive)
            TroupeButton(
                text = stringResource(R.string.agents_check_again),
                variant = TroupeButtonVariant.Secondary,
                onClick = { loadDir(requestedPath) },
            )
        } else {
            val browse = currentBrowse
            // Rendered eagerly inside the sheet's scroll: bounded, with the path field for the rest.
            val allDirs = browse?.entries.orEmpty().filter { it.isDirectory }
            val dirs = allDirs.take(MAX_BROWSE_FOLDERS)
            SheetGroup {
                if (browse?.parentPath != null) {
                    SheetRow(
                        title = "..",
                        leading = {
                            Icon(TroupeIcons.ArrowLeft, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                        },
                        onClick = { loadDir(browse.parentPath) },
                    )
                }
                dirs.forEach { entry ->
                    SheetRow(
                        title = entry.name,
                        leading = {
                            Icon(TroupeIcons.Folder, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                        },
                        trailing = {
                            Icon(TroupeIcons.ChevronRight, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                        },
                        onClick = {
                            form.name = entry.name
                            loadDir(entry.path)
                        },
                    )
                }
            }
        }

        val folderCount = currentBrowse?.entries.orEmpty().count { it.isDirectory }
        if (!loadingDir && browseError == null && folderCount > MAX_BROWSE_FOLDERS) {
            Text(
                text = stringResource(R.string.shell_browse_more_folders, MAX_BROWSE_FOLDERS, folderCount),
                style = typo.bodySmall,
                color = palette.mutedForeground,
            )
        }

        if (form.error != null) {
            Text(text = form.error.orEmpty(), style = typo.bodySmall, color = palette.destructive)
        }

        if (showAction) ProjectCreationAction(form, onCreate)
    }
}

/** Folders listed per level when choosing a Project folder. */
private const val MAX_BROWSE_FOLDERS = 200
