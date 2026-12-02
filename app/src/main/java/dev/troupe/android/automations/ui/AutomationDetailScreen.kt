package dev.troupe.android.automations.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.R
import dev.troupe.android.automations.protocol.Automation
import dev.troupe.android.automations.protocol.AutomationDetail
import dev.troupe.android.automations.protocol.AutomationRun
import dev.troupe.android.automations.protocol.Issue
import dev.troupe.android.automations.protocol.NodeId
import dev.troupe.android.automations.protocol.RunPolicy
import dev.troupe.android.automations.protocol.RunStatus
import dev.troupe.android.automations.protocol.RunTrigger
import dev.troupe.android.automations.state.AutomationsController
import dev.troupe.android.automations.state.AutomationsUi
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.theme.tabularNums
import dev.troupe.android.core.ui.GlassRadius
import dev.troupe.android.core.ui.GlassSectionLabel
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.shell.WorkspaceActionDock
import dev.troupe.android.core.ui.glass

/**
 * The detail route: the header capsule with the way back to the list, then the detail inside pull-to-refresh.
 * Loading and a failed first load show the list's state views; once the detail has data it stays on screen through
 * reloads and errors. Transparent: the workspace shell draws the background.
 */
@Composable
fun AutomationDetailRoute(
    controller: AutomationsController,
    ui: AutomationsUi,
    viewOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val query = ui.detail
    val detail = query?.data
    val error = query?.error
    Column(modifier.fillMaxSize()) {
        AutomationPageHeader(
            title = detail?.automation?.name ?: stringResource(R.string.shell_automations),
            subtitle = stringResource(R.string.shell_automations).takeIf { detail != null },
            backDescription = stringResource(R.string.automations_back_to_list),
            onBack = { controller.back() },
        )
        AutomationPullToRefresh(
            busy = query?.refreshing == true || ui.runs?.refreshing == true,
            onRefresh = controller::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                detail != null -> AutomationDetailScreen(ui, detail, controller, viewOnly)
                error != null -> AutomationErrorView(error, retrying = query.refreshing, onRetry = controller::refresh)
                else -> AutomationLoadingView()
            }
        }
    }
}

/** The 20dp gap the design puts between sections; the list itself spaces items 8dp apart. */
private val SectionGap = 12.dp

/**
 * One automation: header with the controls, trigger and next runs, run policy, graph issues, a read-only outline of
 * the graph and the run history. Each query shows its own error: a failed reload of the detail is a banner above it,
 * and the runs' error stays inside the Runs section.
 */
@Composable
fun AutomationDetailScreen(
    ui: AutomationsUi,
    detail: AutomationDetail,
    controller: AutomationsController,
    viewOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val automation = detail.automation
    val detailError = ui.detail?.error
    val controls = automationControls(automation, ui, viewOnly)
    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (detailError != null) {
                item(key = "detail-error") {
                    AutomationErrorBanner(detailError, retrying = ui.detail.refreshing, onRetry = controller::refresh)
                }
            }
            item(key = "header") {
                DetailHeader(
                    automation = automation,
                    controls = controls,
                    onToggle = { controller.toggleEnabled(automation.id, it) },
                )
            }
            val awaiting = ui.runs?.data?.firstOrNull(::isWaitingForApproval)
            if (awaiting != null) {
                item(key = "awaiting") {
                    AwaitingApprovalStrip(onReview = { controller.openRun(awaiting.id) }, modifier = Modifier.padding(top = 2.dp))
                }
            }
            item(key = "trigger") { TriggerSection(automation, detail.policy, Modifier.padding(top = SectionGap)) }
            item(key = "issues") { IssuesSection(detail.issues, nodeLabels(automation.graph), Modifier.padding(top = SectionGap)) }
            item(key = "outline") { OutlineSection(automation, Modifier.padding(top = SectionGap)) }
            runsSection(ui, controller)
            item(key = "policy") { RunPolicyCard(automation, detail.policy, Modifier.padding(top = SectionGap)) }
        }
        if (!viewOnly) {
            WorkspaceActionDock {
                TroupeButton(
                    text = stringResource(R.string.automations_run_now),
                    icon = AutomationIcons.Play,
                    enabled = controls.canRun,
                    loading = controls.runBusy,
                    onClick = { controller.runNow(automation.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DetailHeader(automation: Automation, controls: AutomationControls, onToggle: (Boolean) -> Unit) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (controls.viewOnly) {
            AutomationStatePill(controls)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                    Text(stringResource(R.string.automations_enabled_label), style = typo.titleSmall, color = palette.foreground)
                    Text(stringResource(R.string.automations_enabled_detail), style = typo.bodySmall, color = palette.muted)
                }
                AutomationEnableSwitch(automation.name, controls, onToggle)
            }
        }
        controls.failures.enable?.let { FailureLine(R.string.automations_failure_enable, it) }
        controls.failures.run?.let { FailureLine(R.string.automations_failure_run, it) }
        if (controls.showHint) ApprovalHintCallout()
    }
}

/** Points at a run that waits for a decision, as the web's detail header does. */
@Composable
private fun AwaitingApprovalStrip(onReview: () -> Unit, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    val tokens = palette.glass
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .glass(RoundedCornerShape(20.dp), fill = tokens.warningTint, edge = tokens.warningEdge, highlight = false)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(AutomationIcons.Shield, contentDescription = null, tint = palette.warning, modifier = Modifier.size(18.dp))
        Text(
            text = stringResource(R.string.automations_awaiting_approval),
            style = TroupeTheme.typography.labelLarge,
            color = palette.foreground,
            modifier = Modifier.weight(1f),
        )
        TroupeButton(
            onClick = onReview,
            variant = TroupeButtonVariant.Secondary,
            contentPadding = PaddingValues(start = 14.dp, end = 10.dp),
        ) {
            Text(stringResource(R.string.automations_review), style = TroupeTheme.typography.labelLarge, maxLines = 1)
            Icon(TroupeIcons.ChevronRight, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun TriggerSection(automation: Automation, policy: RunPolicy, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val nextRuns = nextRunTimes(automation, policy)
    val summary = triggerSummary(automation.trigger)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.automations_trigger_title))
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (summary is TriggerSummary.Cron) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = summary.expr,
                        style = typo.bodyMedium.copy(fontFamily = MonoFamily),
                        color = palette.foreground,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(summary.timezone, style = typo.bodySmall, color = palette.muted, modifier = Modifier.alignByBaseline())
                }
            } else {
                Text(triggerLine(automation), style = typo.bodyMedium, color = palette.foreground)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.automations_next_runs_label), style = typo.bodySmall.copy(fontWeight = typo.labelLarge.fontWeight), color = palette.muted)
                if (nextRuns.isEmpty()) {
                    val empty = if (summary == TriggerSummary.Manual) {
                        R.string.automations_next_runs_manual
                    } else {
                        R.string.automations_next_runs_none
                    }
                    Text(stringResource(empty), style = typo.bodyMedium, color = palette.muted)
                } else {
                    nextRuns.forEach {
                        IconLine(AutomationIcons.Clock, formatDateTime(it), palette.muted, typo.bodyMedium.copy(fontSize = 14.sp).tabularNums(), palette.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun IssuesSection(issues: List<Issue>, labels: Map<NodeId, String>, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    if (issues.isEmpty()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .glass(GlassRadius.Row, highlight = false)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(AutomationIcons.CircleCheck, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.automations_issues_none), style = typo.bodyMedium.copy(fontSize = 14.sp), color = palette.secondary)
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(pluralStringResource(R.plurals.automations_issues_to_fix, issues.size, issues.size))
        issues.forEach { issue ->
            val nodeLabel = issueNodeLabel(issue, labels)
            Text(
                text = if (nodeLabel != null) stringResource(R.string.automations_issue_on_node, nodeLabel, issue.message) else issue.message,
                style = typo.bodySmall,
                color = palette.destructive,
                modifier = Modifier.automationErrorBox(),
            )
        }
    }
}

@Composable
private fun OutlineSection(automation: Automation, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val rows = graphOutline(automation.graph)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(stringResource(R.string.automations_outline_title))
        if (rows.isEmpty()) {
            Text(stringResource(R.string.automations_outline_empty), style = typo.bodyMedium, color = palette.muted)
        } else {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .semantics(mergeDescendants = true) {}
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(32.dp).background(palette.glass.fillStrong, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(nodeKindIcon(row.kind), contentDescription = null, tint = palette.secondary, modifier = Modifier.size(15.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(row.label, style = typo.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp), color = palette.foreground)
                            Text(stringResource(nodeKindRes(row.kind)), style = typo.labelMedium.copy(fontWeight = typo.bodySmall.fontWeight), color = palette.muted)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.runsSection(ui: AutomationsUi, controller: AutomationsController) {
    val query = ui.runs
    val runs = query?.data
    val error = query?.error
    item(key = "runs-heading") {
        SectionLabel(stringResource(R.string.automations_runs_title), Modifier.padding(top = SectionGap))
    }
    if (error != null) {
        item(key = "runs-error") {
            AutomationErrorBanner(error, retrying = query.refreshing, onRetry = controller::refresh)
        }
    }
    when {
        runs == null -> if (error == null) item(key = "runs-loading") { RunsNote(R.string.automations_runs_loading) }
        runs.isEmpty() -> item(key = "runs-empty") { RunsNote(R.string.automations_no_runs) }
        else -> items(runs, key = { it.id.value }) { run -> RunRow(run, onOpen = { controller.openRun(run.id) }) }
    }
}

@Composable
private fun RunsNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = TroupeTheme.typography.bodyMedium,
        color = TroupeTheme.palette.mutedForeground,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** The run's colour: a run waiting for an approval asks for the user, so it takes the warning tone. */
@Composable
internal fun runStatusColor(run: AutomationRun): Color {
    val palette = TroupeTheme.palette
    return when {
        isWaitingForApproval(run) -> palette.warning
        else -> when (run.status) {
            RunStatus.Running -> palette.brandText
            RunStatus.Succeeded -> palette.success
            RunStatus.Failed -> palette.destructive
            RunStatus.Cancelled, RunStatus.Skipped -> palette.mutedForeground
        }
    }
}

/** What the run is, in words: its trigger and its status, such as "Manual run, waiting for approval". */
@Composable
internal fun runTitle(run: AutomationRun): String =
    stringResource(R.string.automations_run_row_title, stringResource(runTriggerRes(run.trigger)), stringResource(runStatusRes(run)))

/**
 * When the run finished, why it stopped and its summary; shared by the history row and the run header. The history
 * row also shows when it started ([showStarted]); the run header puts that next to its status pill.
 */
@Composable
internal fun ColumnScope.RunSummaryLines(run: AutomationRun, summaryMaxLines: Int, showStarted: Boolean = true) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val resources = LocalResources.current
    val duration = runDurationMs(run)
    val finishedAt = run.finishedAt
    val stopReason = run.stopReason?.takeUnless { it.isBlank() }
    val summary = run.summary?.takeUnless { it.isBlank() }
    if (showStarted) {
        Text(stringResource(R.string.automations_run_started, formatDateTime(run.startedAt)), style = typo.bodySmall.tabularNums(), color = palette.muted)
    }
    if (finishedAt != null && duration != null) {
        Text(
            text = stringResource(R.string.automations_run_finished, formatDateTime(finishedAt), formatDuration(resources, duration)),
            style = typo.bodySmall.tabularNums(),
            color = palette.muted,
        )
    }
    if (stopReason != null) {
        Text(stringResource(R.string.automations_run_stop_reason, stopReason), style = typo.bodySmall, color = palette.secondary)
    }
    if (summary != null) {
        Text(summary, style = typo.bodySmall, color = palette.secondary, maxLines = summaryMaxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RunRow(run: AutomationRun, onOpen: () -> Unit) {
    val palette = TroupeTheme.palette
    val color = runStatusColor(run)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(GlassRadius.Group)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(top = 6.dp).size(8.dp).background(color, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(runTitle(run), style = TroupeTheme.typography.titleSmall, color = color)
            RunSummaryLines(run, summaryMaxLines = 3)
        }
        Icon(
            imageVector = TroupeIcons.ChevronRight,
            contentDescription = null,
            tint = palette.muted,
            modifier = Modifier.align(Alignment.CenterVertically).size(18.dp),
        )
    }
}

/** A section label (uppercase, muted), announced as a heading. */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier, hint: String? = null) {
    GlassSectionLabel(text = text, hint = hint, modifier = modifier.semantics { heading() })
}

/** The tinted box of a graph issue and of a step's error. */
@Composable
internal fun Modifier.automationErrorBox(): Modifier = fillMaxWidth()
    .background(TroupeTheme.palette.glass.errorTint, RoundedCornerShape(14.dp))
    .padding(horizontal = 12.dp, vertical = 10.dp)

@StringRes
internal fun nodeKindRes(kind: NodeKind): Int = when (kind) {
    NodeKind.Http -> R.string.automations_node_http
    NodeKind.Agent -> R.string.automations_node_agent
    NodeKind.Transform -> R.string.automations_node_transform
    NodeKind.Condition -> R.string.automations_node_condition
    NodeKind.Fail -> R.string.automations_node_fail
    NodeKind.ForEach -> R.string.automations_node_for_each
    NodeKind.Merge -> R.string.automations_node_merge
    NodeKind.Wait -> R.string.automations_node_wait
    NodeKind.Approval -> R.string.automations_node_approval
    NodeKind.McpTool -> R.string.automations_node_mcp_tool
}

@StringRes
internal fun runTriggerRes(trigger: RunTrigger): Int = when (trigger) {
    RunTrigger.Scheduled -> R.string.automations_run_trigger_scheduled
    RunTrigger.CatchUp -> R.string.automations_run_trigger_catch_up
    RunTrigger.Manual -> R.string.automations_run_trigger_manual
}
