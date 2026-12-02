package dev.troupe.android.git

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.R
import dev.troupe.android.core.net.ApiResult
import dev.troupe.android.core.net.ServerApi
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.ui.SheetGroup
import dev.troupe.android.core.ui.SheetRow
import dev.troupe.android.core.ui.SheetRowDivider
import dev.troupe.android.core.ui.SheetSearchField
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeMobileSheet
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.shell.GlassTextField
import dev.troupe.android.pairing.ServerAddress
import dev.troupe.android.servers.PairedServer
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GitChangedFile(
    val path: String,
    val status: String = "modified",
    val staged: Boolean = false,
)

@Serializable
data class GitStatusPayload(
    val branch: String? = null,
    val ahead: Int = 0,
    val behind: Int = 0,
    val hasUpstream: Boolean = false,
    val staged: List<GitChangedFile> = emptyList(),
    val unstaged: List<GitChangedFile> = emptyList(),
    val untracked: List<GitChangedFile> = emptyList(),
    val files: List<GitChangedFile> = emptyList(),
) {
    fun stagedFiles(): List<GitChangedFile> =
        if (staged.isNotEmpty()) staged else files.filter { it.staged }

    fun unstagedFiles(): List<GitChangedFile> =
        if (unstaged.isNotEmpty() || untracked.isNotEmpty()) unstaged + untracked else files.filterNot { it.staged }
}

@Serializable
data class GitCommitEntry(
    val hash: String,
    val shortHash: String = "",
    val subject: String = "",
    val author: String = "",
    val date: String = "",
)

@Serializable
data class GitBranchInfo(
    val name: String,
    val current: Boolean = false,
    val isRemote: Boolean = false,
)

@Serializable
data class GitCommitContextDto(
    val branch: String? = null,
    val hasUpstream: Boolean = false,
    val ahead: Int = 0,
    val behind: Int = 0,
    val stagedCount: Int = 0,
)

@Singleton
class GitApi @Inject constructor(
    private val api: ServerApi,
) {
    suspend fun status(address: ServerAddress, token: String?, cwd: String): ApiResult<GitStatusPayload> {
        val body = buildJsonObject { put("cwd", cwd) }.toString()
        val rowsRes = api.postEnveloped(address, "git/status", token, body, ListSerializer(GitChangedFile.serializer()))
        return when (rowsRes) {
            is ApiResult.Ok -> {
                val ctx = (api.postEnveloped(
                    address,
                    "git/commit-context",
                    token,
                    body,
                    GitCommitContextDto.serializer(),
                ) as? ApiResult.Ok)?.value
                ApiResult.Ok(
                    GitStatusPayload(
                        branch = ctx?.branch,
                        ahead = ctx?.ahead ?: 0,
                        behind = ctx?.behind ?: 0,
                        hasUpstream = ctx?.hasUpstream ?: false,
                        files = rowsRes.value,
                    ),
                )
            }
            is ApiResult.ServerError -> rowsRes
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Unreachable -> rowsRes
        }
    }

    suspend fun diff(address: ServerAddress, token: String?, cwd: String, path: String, staged: Boolean): ApiResult<String> {
        val body = buildJsonObject {
            put("cwd", cwd)
            put("path", path)
            put("staged", staged)
        }.toString()
        return when (val res = api.postJsonElement(address, "git/diff", token, body)) {
            is ApiResult.Ok -> ApiResult.Ok(extractDiffString(res.value))
            is ApiResult.ServerError -> res
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Unreachable -> res
        }
    }

    suspend fun stage(address: ServerAddress, token: String?, cwd: String, path: String): ApiResult<Unit> =
        api.postUnit(address, "git/stage", token, buildJsonObject { put("cwd", cwd); put("path", path) }.toString())

    suspend fun unstage(address: ServerAddress, token: String?, cwd: String, path: String): ApiResult<Unit> =
        api.postUnit(address, "git/unstage", token, buildJsonObject { put("cwd", cwd); put("path", path) }.toString())

    suspend fun discard(address: ServerAddress, token: String?, cwd: String, path: String): ApiResult<Unit> =
        api.postUnit(address, "git/discard", token, buildJsonObject { put("cwd", cwd); put("path", path) }.toString())

    suspend fun commit(address: ServerAddress, token: String?, cwd: String, summary: String, description: String = ""): ApiResult<Unit> =
        api.postUnit(
            address,
            "git/commit",
            token,
            buildJsonObject {
                put("cwd", cwd)
                put("summary", summary)
                put("description", description)
            }.toString(),
        )

    suspend fun push(address: ServerAddress, token: String?, cwd: String): ApiResult<Unit> =
        api.postUnit(address, "git/push", token, buildJsonObject { put("cwd", cwd) }.toString())

    suspend fun log(address: ServerAddress, token: String?, cwd: String, limit: Int = 50): ApiResult<List<GitCommitEntry>> {
        val body = buildJsonObject {
            put("cwd", cwd)
            put("limit", limit)
            // Troupe's history shows every branch by default.
            put("all", true)
        }.toString()
        return api.postEnveloped(address, "git/log", token, body, ListSerializer(GitCommitEntry.serializer()))
    }

    suspend fun branches(address: ServerAddress, token: String?, cwd: String): ApiResult<List<GitBranchInfo>> {
        val q = "git/branch-list?cwd=${URLEncoder.encode(cwd, "UTF-8")}"
        val namesRes = api.getEnveloped(address, q, token, ListSerializer(String.serializer()))
        return when (namesRes) {
            is ApiResult.Ok -> {
                val ctx = (api.postEnveloped(
                    address,
                    "git/commit-context",
                    token,
                    buildJsonObject { put("cwd", cwd) }.toString(),
                    GitCommitContextDto.serializer(),
                ) as? ApiResult.Ok)?.value
                val currentBranch = ctx?.branch
                ApiResult.Ok(
                    namesRes.value.map { raw ->
                        GitBranchInfo(
                            name = raw,
                            current = raw == currentBranch,
                            isRemote = raw.startsWith("origin/") || raw.startsWith("remotes/"),
                        )
                    },
                )
            }
            is ApiResult.ServerError -> namesRes
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Unreachable -> namesRes
        }
    }

    suspend fun switchBranch(address: ServerAddress, token: String?, cwd: String, name: String): ApiResult<Unit> =
        api.postUnit(address, "git/branch-switch", token, buildJsonObject { put("cwd", cwd); put("name", name) }.toString())

    private fun extractDiffString(el: JsonElement): String = when (el) {
        is JsonPrimitive -> el.contentOrNull.orEmpty()
        is JsonObject -> el["diff"]?.jsonPrimitive?.contentOrNull
            ?: el["patch"]?.jsonPrimitive?.contentOrNull
            ?: el.toString()
        else -> el.toString()
    }
}

/**
 * 1:1 mobile Git Changes bottom sheet (`MobileWorkspaceShell.tsx`):
 * Single-column stacked flow (Status & file list <-> Diff viewer <-> Branches),
 * with stage/unstage/discard, commit summary, and push actions.
 */
@Composable
fun GitChangesSheet(
    server: PairedServer,
    cwd: String,
    viewOnly: Boolean,
    gitApi: GitApi,
    tokenProvider: suspend () -> String?,
    onDismiss: () -> Unit,
    scopeLabel: String? = null,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val scope = rememberCoroutineScope()

    var status by remember(server.id, cwd) { mutableStateOf<GitStatusPayload?>(null) }
    var loading by remember(server.id, cwd) { mutableStateOf(true) }
    var error by remember(server.id, cwd) { mutableStateOf<String?>(null) }
    var commitMessage by remember(server.id, cwd) { mutableStateOf("") }
    var commitDescription by remember(server.id, cwd) { mutableStateOf("") }
    var busy by remember(server.id, cwd) { mutableStateOf(false) }
    /** Path whose discard waits for the user's confirmation: it cannot be undone. */
    var confirmDiscard by remember(server.id, cwd) { mutableStateOf<String?>(null) }

    // Drill-down: viewing a specific file diff or branch list
    var activeDiff by remember(server.id, cwd) { mutableStateOf<Triple<String, Boolean, String>?>(null) } // path, staged, diffText
    var showBranches by remember(server.id, cwd) { mutableStateOf(false) }
    var branches by remember(server.id, cwd) { mutableStateOf<List<GitBranchInfo>>(emptyList()) }

    var branchQuery by remember(server.id, cwd) { mutableStateOf("") }
    var loadingBranches by remember(server.id, cwd) { mutableStateOf(false) }

    fun refresh() {
        loading = true
        error = null
        scope.launch {
            val token = tokenProvider()
            when (val res = gitApi.status(server.address, token, cwd)) {
                is ApiResult.Ok -> {
                    status = res.value
                    loading = false
                }
                is ApiResult.ServerError -> {
                    // Troupe's wording for the two ways reading changes fails.
                    error = if (res.code == "NOT_A_GIT_REPO" || res.message.contains("not a git repository", ignoreCase = true)) {
                        "This folder is not a git repository."
                    } else {
                        "Couldn't read changes: ${res.message}"
                    }
                    loading = false
                }
                ApiResult.Unauthorized -> {
                    error = "Authentication required. Re-enter your server token."
                    loading = false
                }
                else -> {
                    error = "Couldn't read changes: the server did not answer."
                    loading = false
                }
            }
        }
    }

    LaunchedEffect(server.id, cwd) { refresh() }

    val diff = activeDiff
    val sheetTitle = when {
        diff != null -> diff.first.substringAfterLast('/')
        showBranches -> stringResource(R.string.git_branches)
        else -> stringResource(R.string.shell_git_changes)
    }
    val st = status
    val stagedFiles = st?.stagedFiles().orEmpty()
    val unstagedFiles = st?.unstagedFiles().orEmpty()
    val ahead = st?.ahead ?: 0

    fun mutate(failure: String, onSuccess: () -> Unit, request: suspend (String?) -> ApiResult<Unit>) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                when (val result = request(tokenProvider())) {
                    is ApiResult.Ok -> onSuccess()
                    is ApiResult.ServerError -> error = "$failure: ${result.message}"
                    ApiResult.Unauthorized -> error = "Authentication required. Re-enter your server token."
                    is ApiResult.Unreachable -> error = "$failure: the server did not answer."
                }
            } finally {
                busy = false
            }
        }
    }

    fun openDiff(file: GitChangedFile, staged: Boolean) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                when (val result = gitApi.diff(server.address, tokenProvider(), cwd, file.path, staged)) {
                    is ApiResult.Ok -> {
                        confirmDiscard = null
                        activeDiff = Triple(file.path, staged, result.value)
                    }
                    is ApiResult.ServerError -> error = result.message
                    ApiResult.Unauthorized -> error = "Authentication required. Re-enter your server token."
                    is ApiResult.Unreachable -> error = "Could not open the diff."
                }
            } finally {
                busy = false
            }
        }
    }

    TroupeMobileSheet(
        title = sheetTitle,
        subtitle = when {
            diff != null -> listOfNotNull(stringResource(R.string.shell_git_changes), st?.branch).joinToString(" / ")
            else -> scopeLabel ?: st?.branch
        },
        icon = if (diff != null) TroupeIcons.FileDiff else TroupeIcons.GitBranch,
        heightFraction = .88f,
        canPop = activeDiff != null || showBranches,
        onPop = {
            activeDiff = null
            showBranches = false
            confirmDiscard = null
        },
        onDismiss = onDismiss,
        footer = if (viewOnly || showBranches) null else ({
            if (diff != null) {
                val (path, staged) = diff
                val returnToChanges = {
                    confirmDiscard = null
                    activeDiff = null
                    refresh()
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!staged) {
                        TroupeButton(
                            text = stringResource(R.string.git_discard),
                            variant = TroupeButtonVariant.Destructive,
                            enabled = !busy,
                            onClick = {
                                if (confirmDiscard == path) {
                                    mutate("Could not discard changes", returnToChanges) { token ->
                                        gitApi.discard(server.address, token, cwd, path)
                                    }
                                } else {
                                    confirmDiscard = path
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    TroupeButton(
                        text = stringResource(if (staged) R.string.git_unstage else R.string.git_stage),
                        icon = if (staged) null else TroupeIcons.Plus,
                        enabled = !busy,
                        onClick = {
                            mutate("Could not update staging state", returnToChanges) { token ->
                                if (staged) gitApi.unstage(server.address, token, cwd, path)
                                else gitApi.stage(server.address, token, cwd, path)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TroupeButton(
                        text = when {
                            st == null -> stringResource(R.string.git_push)
                            !st.hasUpstream -> stringResource(R.string.git_publish)
                            ahead > 0 -> stringResource(R.string.git_push_count, ahead)
                            else -> stringResource(R.string.git_up_to_date)
                        },
                        variant = TroupeButtonVariant.Secondary,
                        enabled = !loading && !busy && st?.branch != null && (!st.hasUpstream || ahead > 0),
                        onClick = {
                            mutate("Could not push commits", ::refresh) { token ->
                                gitApi.push(server.address, token, cwd)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    TroupeButton(
                        text = stringResource(R.string.git_commit_action),
                        enabled = !loading && !busy && stagedFiles.isNotEmpty() && commitMessage.isNotBlank(),
                        onClick = {
                            mutate(
                                failure = "Failed to commit",
                                onSuccess = {
                                    commitMessage = ""
                                    commitDescription = ""
                                    refresh()
                                },
                            ) { token -> gitApi.commit(server.address, token, cwd, commitMessage.trim(), commitDescription.trim()) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error != null) {
                Text(error!!, style = typo.bodySmall, color = palette.destructive)
            }

            when {
                diff != null -> {
                    val (path, _, diffText) = diff
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(TroupeIcons.FileDiff, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(16.dp))
                        Text(path, style = typo.bodySmall.copy(fontFamily = MonoFamily), color = palette.mutedForeground)
                    }
                    val lines = remember(diffText) { diffText.lineSequence().toList() }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "+${lines.count { it.startsWith("+") && !it.startsWith("+++") }}",
                            color = palette.diffAddedForeground,
                            style = typo.labelMedium,
                        )
                        Text(
                            "-${lines.count { it.startsWith("-") && !it.startsWith("---") }}",
                            color = palette.error,
                            style = typo.labelMedium,
                        )
                    }
                    if (confirmDiscard == path) {
                        Text(
                            text = stringResource(R.string.git_discard_confirm, path),
                            style = typo.bodySmall,
                            color = palette.destructive,
                        )
                    }
                    UnifiedDiffBox(diffText = diffText)
                }

                showBranches -> {
                    SheetSearchField(
                        value = branchQuery,
                        onValueChange = { branchQuery = it },
                        placeholder = stringResource(R.string.git_search_branches),
                        shape = RoundedCornerShape(12.dp),
                    )
                    if (loadingBranches) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            TroupeSpinner(size = 20.dp)
                        }
                    }
                    val groups = branches.filter { it.name.contains(branchQuery, ignoreCase = true) }.groupBy { it.isRemote }
                    listOf(false, true).forEach { remote ->
                        val branchGroup = groups[remote].orEmpty()
                        if (branchGroup.isNotEmpty()) {
                            SheetGroup(label = stringResource(if (remote) R.string.git_remote_branches else R.string.git_local_branches)) {
                                branchGroup.forEachIndexed { index, branch ->
                                    if (index > 0) SheetRowDivider()
                                    SheetRow(
                                        title = branch.name,
                                        selected = branch.current,
                                        enabled = !viewOnly && !busy,
                                        leading = { Icon(TroupeIcons.GitBranch, contentDescription = null) },
                                        onClick = {
                                            if (!branch.current) {
                                                mutate(
                                                    failure = "Could not switch to ${branch.name}",
                                                    onSuccess = {
                                                        showBranches = false
                                                        refresh()
                                                    },
                                                ) { token -> gitApi.switchBranch(server.address, token, cwd, branch.name) }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                loading -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    TroupeSpinner(size = 20.dp)
                }

                else -> {
                    SheetGroup(label = stringResource(R.string.git_branch_section)) {
                        SheetRow(
                            title = st?.branch ?: stringResource(R.string.git_branches),
                            leading = { Icon(TroupeIcons.GitBranch, contentDescription = null) },
                            value = st?.let {
                                listOfNotNull(it.ahead.takeIf { count -> count > 0 }?.let { count -> "\u2191$count" },
                                    it.behind.takeIf { count -> count > 0 }?.let { count -> "\u2193$count" })
                                    .joinToString(" ")
                            },
                            showChevron = true,
                            enabled = !busy && !loadingBranches,
                            onClick = {
                                showBranches = true
                                branchQuery = ""
                                branches = emptyList()
                                loadingBranches = true
                                error = null
                                scope.launch {
                                    try {
                                        when (val result = gitApi.branches(server.address, tokenProvider(), cwd)) {
                                            is ApiResult.Ok -> branches = result.value
                                            is ApiResult.ServerError -> error = result.message
                                            ApiResult.Unauthorized -> error = "Authentication required. Re-enter your server token."
                                            is ApiResult.Unreachable -> error = "Could not load branches."
                                        }
                                    } finally {
                                        loadingBranches = false
                                    }
                                }
                            },
                        )
                    }

                    if (status != null && stagedFiles.isEmpty() && unstagedFiles.isEmpty()) {
                        Text(
                            text = stringResource(R.string.git_clean_working_tree),
                            style = typo.bodyMedium,
                            color = palette.mutedForeground,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    listOf(true to stagedFiles, false to unstagedFiles).forEach { (staged, files) ->
                        if (files.isNotEmpty()) {
                            val label = stringResource(if (staged) R.string.git_staged else R.string.git_changes)
                            SheetGroup(label = "$label (${files.size})") {
                                files.forEachIndexed { index, file ->
                                    if (index > 0) SheetRowDivider()
                                    SheetRow(
                                        title = file.path.substringAfterLast('/'),
                                        subtitle = file.path.substringBeforeLast('/', "").takeIf { it.isNotEmpty() },
                                        leading = { Icon(TroupeIcons.FileDiff, contentDescription = null) },
                                        trailing = {
                                            Text(
                                                text = file.status.take(1).uppercase(),
                                                style = typo.labelSmall,
                                                color = if (staged) palette.diffAddedForeground else palette.diffModified,
                                            )
                                        },
                                        enabled = !busy,
                                        onClick = { openDiff(file, staged) },
                                    )
                                }
                            }
                        }
                    }
                    if (!viewOnly && stagedFiles.isNotEmpty()) {
                        GlassTextField(
                            label = stringResource(R.string.git_commit_summary),
                            value = commitMessage,
                            onValueChange = { commitMessage = it },
                            enabled = !busy,
                        )
                        OutlinedTextField(
                            value = commitDescription,
                            onValueChange = { commitDescription = it },
                            label = { Text(stringResource(R.string.git_commit_description)) },
                            enabled = !busy,
                            minLines = 2,
                            maxLines = 5,
                            textStyle = typo.bodyLarge,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = palette.ring,
                                unfocusedBorderColor = palette.border,
                                focusedTextColor = palette.foreground,
                                unfocusedTextColor = palette.foreground,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UnifiedDiffBox(diffText: String) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val lines = remember(diffText) { diffText.ifBlank { "(empty diff)" }.lines() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(0.5.dp, palette.border, RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
    ) {
        lines.forEach { line ->
            val bg = when {
                line.startsWith("+") && !line.startsWith("+++") -> palette.diffAdded.copy(alpha = 0.28f)
                line.startsWith("-") && !line.startsWith("---") -> palette.error.copy(alpha = 0.22f)
                line.startsWith("@@") -> palette.brand.copy(alpha = 0.14f)
                else -> Color.Transparent
            }
            val fg = when {
                line.startsWith("+") && !line.startsWith("+++") -> palette.diffAddedForeground
                line.startsWith("-") && !line.startsWith("---") -> palette.error
                line.startsWith("@@") -> palette.brandText
                else -> palette.foreground
            }
            Text(
                text = line,
                style = typo.bodySmall.copy(fontFamily = MonoFamily, lineHeight = 18.sp),
                color = fg,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 1.dp),
            )
        }
    }
}

/** Git History tab pane (`WorkspaceTab.GitHistory`). */
@Composable
fun GitHistoryPane(
    server: PairedServer,
    cwd: String,
    gitApi: GitApi,
    tokenProvider: suspend () -> String?,
    modifier: Modifier = Modifier,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    var commits by remember(server.id, cwd) { mutableStateOf<List<GitCommitEntry>>(emptyList()) }
    var loading by remember(server.id, cwd) { mutableStateOf(true) }
    var error by remember(server.id, cwd) { mutableStateOf<String?>(null) }

    LaunchedEffect(server.id, cwd) {
        loading = true
        error = null
        when (val res = gitApi.log(server.address, tokenProvider(), cwd)) {
            is ApiResult.Ok -> {
                commits = res.value
                loading = false
            }
            is ApiResult.ServerError -> {
                error = res.message
                loading = false
            }
            else -> {
                error = "Could not load git history."
                loading = false
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(palette.background)) {
        when {
            loading -> TroupeSpinner(size = 22.dp, modifier = Modifier.align(Alignment.Center))
            error != null -> Text(error!!, style = typo.bodyMedium, color = palette.destructive, modifier = Modifier.align(Alignment.Center).padding(20.dp))
            commits.isEmpty() -> Text(stringResource(R.string.git_history_empty), style = typo.bodyMedium, color = palette.mutedForeground, modifier = Modifier.align(Alignment.Center))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            ) {
                val today = java.time.LocalDate.now()
                val grouped = commits.groupBy { it.date.substringBefore('T').substringBefore(' ') }
                grouped.forEach { (date, group) ->
                    if (date.isNotBlank()) {
                        item(key = "date-$date") {
                            val label = when (date) {
                                today.toString() -> stringResource(R.string.git_history_today)
                                today.minusDays(1).toString() -> stringResource(R.string.git_history_yesterday)
                                else -> date
                            }
                            Text(
                                label,
                                style = typo.labelMedium,
                                color = palette.mutedForeground,
                                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                            )
                        }
                    }
                    items(group, key = { it.hash }) { commit ->
                        androidx.compose.material3.HorizontalDivider(color = palette.hairline)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(TroupeIcons.History, contentDescription = null, tint = palette.mutedForeground, modifier = Modifier.size(18.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = commit.subject.ifBlank { commit.hash.take(8) },
                                    style = typo.titleSmall,
                                    color = palette.foreground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (commit.author.isNotBlank()) {
                                    Text(commit.author, style = typo.bodySmall, color = palette.mutedForeground)
                                }
                            }
                            Text(
                                text = commit.shortHash.ifBlank { commit.hash.take(7) },
                                style = typo.labelSmall.copy(fontFamily = MonoFamily),
                                color = palette.brandText,
                            )
                        }
                    }
                }
            }
        }
    }
}
