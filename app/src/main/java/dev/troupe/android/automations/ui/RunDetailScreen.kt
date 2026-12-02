package dev.troupe.android.automations.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.troupe.android.R
import dev.troupe.android.automations.protocol.ApprovalDecision
import dev.troupe.android.automations.protocol.ApprovalStepOutput
import dev.troupe.android.automations.protocol.AutomationRun
import dev.troupe.android.automations.protocol.AutomationStep
import dev.troupe.android.automations.protocol.Graph
import dev.troupe.android.automations.protocol.NodeId
import dev.troupe.android.automations.protocol.RunStatus
import dev.troupe.android.automations.protocol.StepStatus
import dev.troupe.android.automations.state.AutomationsController
import dev.troupe.android.automations.state.AutomationsUi
import dev.troupe.android.automations.state.Control
import dev.troupe.android.automations.state.ControlAction
import dev.troupe.android.automations.state.Notice
import dev.troupe.android.automations.state.Route
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.theme.tabularNums
import dev.troupe.android.core.ui.TroupeButton
import dev.troupe.android.core.ui.TroupeButtonVariant
import dev.troupe.android.core.ui.TroupeIcons
import dev.troupe.android.core.ui.TroupeSpinner
import dev.troupe.android.core.ui.glass
import dev.troupe.android.shell.WorkspaceActionDock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement

private const val TICK_MS = 1_000L

/**
 * The run route: the header capsule with the way back to the automation, the notice about an approval someone else
 * handled, then the run. The run is looked up in the runs the detail route already loaded; until it is there the
 * screen shows a loading view. Transparent: the workspace shell draws the background.
 */
@Composable
fun RunDetailRoute(
    controller: AutomationsController,
    ui: AutomationsUi,
    route: Route.Run,
    viewOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val runs = ui.runs
    val run = runs?.data?.firstOrNull { it.id == route.runId }
    val runsError = runs?.error
    Column(modifier.fillMaxSize()) {
        AutomationPageHeader(
            title = run?.let { stringResource(R.string.automations_run_kind, stringResource(runTriggerRes(it.trigger))) }
                ?: stringResource(R.string.automations_back_to_automation),
            subtitle = listOfNotNull(ui.detail?.data?.automation?.name, run?.let { formatDateTime(it.startedAt) })
                .joinToString(" / "),
            backDescription = stringResource(R.string.automations_back_to_automation),
            onBack = { controller.back() },
            icon = AutomationIcons.History,
        )
        if (Notice.ApprovalAlreadyHandled in ui.notices) {
            ApprovalHandledNotice(onDismiss = { controller.dismissNotice(Notice.ApprovalAlreadyHandled) })
        }
        when {
            run != null -> RunDetailScreen(ui, run, controller, viewOnly, Modifier.weight(1f))
            runsError != null -> AutomationErrorView(runsError, retrying = runs.refreshing, onRetry = controller::refresh, modifier = Modifier.weight(1f))
            // A reload may be about to bring a run just started, so only a settled history can lack it.
            runs?.loaded == true && !runs.refreshing -> RunMessage(R.string.automations_run_missing, Modifier.weight(1f))
            else -> AutomationLoadingView(Modifier.weight(1f))
        }
    }
}

@Composable
private fun RunMessage(@StringRes text: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(text),
            style = TroupeTheme.typography.bodyMedium,
            color = TroupeTheme.palette.mutedForeground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
private fun ApprovalHandledNotice(onDismiss: () -> Unit) {
    val palette = TroupeTheme.palette
    Row(
        modifier = Modifier
            .padding(start = 12.dp, end = 12.dp, top = 12.dp)
            .fillMaxWidth()
            .glass(RoundedCornerShape(14.dp), fill = palette.glass.warningTint, edge = palette.glass.warningEdge, highlight = false)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.automations_notice_approval_handled),
            style = TroupeTheme.typography.bodySmall,
            color = palette.warning,
            maxLines = 2,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        TroupeButton(
            text = stringResource(R.string.automations_dismiss),
            variant = TroupeButtonVariant.Ghost,
            onClick = onDismiss,
        )
    }
}

/**
 * One run: its header with Cancel, then its steps as a timeline, and the approval dock while the run waits for the
 * user. The steps follow the run live (the controller polls while it runs and reloads on changes); a failed reload of
 * the steps or of the run history is a banner above the last good data.
 */
@Composable
fun RunDetailScreen(
    ui: AutomationsUi,
    run: AutomationRun,
    controller: AutomationsController,
    viewOnly: Boolean,
    modifier: Modifier = Modifier,
) {
    val query = ui.steps
    val steps = query?.data
    val error = query?.error
    val labels = nodeLabels(run.graph)
    val prompt = steps?.let { approvalPrompt(run, it) }
    val now = rememberNowWhileWaiting(steps)

    val cancel = Control(run.id.value, ControlAction.Cancel)
    val canCancel = !viewOnly && run.status == RunStatus.Running
    var reviewApproval by remember(run.id, prompt?.step?.nodeId) { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        // The steps reload on their own every few seconds while the run goes; only a pull shows the indicator.
        AutomationPullToRefresh(
            busy = query?.refreshing == true || ui.runs?.refreshing == true,
            onRefresh = controller::refresh,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // The run shown is the last good copy from the run history; a failed reload of that history says so.
                val runsError = ui.runs?.error
                if (runsError != null) {
                    item(key = "runs-error") {
                        AutomationErrorBanner(runsError, retrying = ui.runs?.refreshing == true, onRetry = controller::refresh)
                    }
                }
                if (error != null) {
                    item(key = "steps-error") {
                        AutomationErrorBanner(error, retrying = query.refreshing, onRetry = controller::refresh)
                    }
                }
                item(key = "header") {
                    RunHeader(run)
                    if (canCancel) {
                        ui.failures[cancel]?.let { FailureLine(R.string.automations_failure_cancel, it) }
                    }
                }
                item(key = "steps-heading") {
                    SectionLabel(stringResource(R.string.automations_steps_title), Modifier.padding(top = 12.dp))
                }
                when {
                    steps == null -> if (error == null) item(key = "steps-loading") { StepsNote(R.string.automations_steps_loading) }
                    steps.isEmpty() -> item(key = "steps-empty") { StepsNote(R.string.automations_steps_empty) }
                    else -> item(key = "steps") { StepsCard(steps, run.graph, labels, now) }
                }
            }
        }
        if (canCancel || (!viewOnly && prompt != null)) {
            WorkspaceActionDock {
                if (canCancel) {
                    TroupeButton(
                        text = stringResource(R.string.automations_cancel_run),
                        icon = AutomationIcons.CircleStop,
                        variant = TroupeButtonVariant.Destructive,
                        loading = cancel in ui.pending,
                        onClick = { controller.cancelRun(run.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (prompt != null) {
                    TroupeButton(
                        text = stringResource(R.string.automations_review_approval),
                        icon = AutomationIcons.Shield,
                        onClick = { reviewApproval = true },
                        modifier = Modifier.weight(1.3f),
                    )
                }
            }
        }
        if (reviewApproval && !viewOnly && prompt != null) {
            ApprovalSection(
                run = run,
                prompt = prompt,
                title = labelOrId(labels, prompt.step.nodeId),
                now = now,
                ui = ui,
                controller = controller,
                onDismiss = { reviewApproval = false },
            )
        }
    }
}

@Composable
private fun StepsNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = TroupeTheme.typography.bodyMedium,
        color = TroupeTheme.palette.mutedForeground,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun RunHeader(run: AutomationRun) {
    val palette = TroupeTheme.palette
    val color = runStatusColor(run)
    val status = stringResource(runStatusRes(run)).replaceFirstChar { it.uppercaseChar() }
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The capsule above names the run's trigger; the pill and lines say how it went.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(status, color, fill = color.copy(alpha = 0.14f))
            Text(
                text = stringResource(R.string.automations_run_started, formatDateTime(run.startedAt)),
                style = TroupeTheme.typography.bodySmall.tabularNums(),
                color = palette.muted,
                modifier = Modifier.weight(1f),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RunSummaryLines(run, summaryMaxLines = Int.MAX_VALUE, showStarted = false)
        }

    }
}

/** The approval dock with the failure of each decision under it. */
@Composable
private fun ApprovalSection(
    run: AutomationRun,
    prompt: ApprovalPrompt,
    title: String,
    now: State<Long>,
    ui: AutomationsUi,
    controller: AutomationsController,
    onDismiss: () -> Unit,
) {
    val approve = Control(run.id.value, ControlAction.Approve)
    val reject = Control(run.id.value, ControlAction.Reject)
    val resources = LocalResources.current
    ApprovalSheet(
        title = title,
        subtitle = ui.detail?.data?.automation?.name,
        message = prompt.message,
        timeLeft = stepTimeLeftMs(prompt.step, now.value)?.let {
            stringResource(R.string.automations_step_time_left, formatDuration(resources, it))
        },
        pending = approve in ui.pending || reject in ui.pending,
        onApprove = { controller.decide(run.id, prompt.step.nodeId, approved = true) },
        onReject = { controller.decide(run.id, prompt.step.nodeId, approved = false) },
        onDismiss = onDismiss,
        failures = {
            ui.failures[approve]?.let { FailureLine(R.string.automations_failure_approve, it) }
            ui.failures[reject]?.let { FailureLine(R.string.automations_failure_reject, it) }
        },
    )
}

/**
 * The clock the time-left texts read. It ticks once a second, and only while a step waits with time left and the
 * screen is started. The State is read only inside the time-left texts, so a tick recomposes them and not the list.
 */
@Composable
private fun rememberNowWhileWaiting(steps: List<AutomationStep>?): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lastDeadline = steps?.mapNotNull { if (it.status == StepStatus.Waiting) it.waitUntil else null }?.maxOrNull()
    if (lastDeadline != null) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle, lastDeadline) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                do {
                    now.longValue = System.currentTimeMillis()
                    delay(TICK_MS)
                } while (now.longValue < lastDeadline)
            }
        }
    }
    return now
}

@Composable
private fun stepStatusStyle(step: AutomationStep): Pair<String, Color> {
    val palette = TroupeTheme.palette
    return when {
        isCancelledStep(step) -> stringResource(R.string.automations_step_status_cancelled) to palette.mutedForeground
        else -> when (step.status) {
            StepStatus.Running -> stringResource(R.string.automations_step_status_running) to palette.brandText
            StepStatus.Succeeded -> stringResource(R.string.automations_step_status_succeeded) to palette.success
            StepStatus.Failed -> stringResource(R.string.automations_step_status_failed) to palette.destructive
            StepStatus.Skipped -> stringResource(R.string.automations_step_status_skipped) to palette.mutedForeground
            StepStatus.Waiting -> stringResource(R.string.automations_step_status_waiting) to palette.warning
        }
    }
}

/** All steps in one glass card, as a vertical timeline. */
@Composable
private fun StepsCard(steps: List<AutomationStep>, graph: Graph, labels: Map<NodeId, String>, now: State<Long>) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        steps.forEachIndexed { index, step ->
            key(index, step.nodeId.value, step.iteration) {
                StepRow(
                    step = step,
                    decision = stepDecision(step, graph),
                    label = labelOrId(labels, step.nodeId),
                    kind = graph.nodes.firstOrNull { it.id == step.nodeId }?.let { nodeKind(it.spec) },
                    now = now,
                    last = index == steps.lastIndex,
                )
            }
        }
    }
}

private val BadgeSize = 28.dp

@Composable
private fun StepBadge(step: AutomationStep) {
    val palette = TroupeTheme.palette
    val tokens = palette.glass
    val waiting = step.status == StepStatus.Waiting
    val failed = step.status == StepStatus.Failed && !isCancelledStep(step)
    Box(
        modifier = Modifier
            .size(BadgeSize)
            .then(
                when {
                    waiting -> Modifier.glass(CircleShape, fill = tokens.warningTint, edge = tokens.warningEdge, highlight = false)
                    failed -> Modifier.background(tokens.errorTint, CircleShape)
                    else -> Modifier.background(tokens.fillStrong, CircleShape)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            waiting -> Icon(AutomationIcons.Hourglass, contentDescription = null, tint = palette.warning, modifier = Modifier.size(13.dp))
            failed -> Icon(TroupeIcons.Close, contentDescription = null, tint = palette.error, modifier = Modifier.size(14.dp))
            step.status == StepStatus.Succeeded ->
                Icon(TroupeIcons.Check, contentDescription = null, tint = palette.success, modifier = Modifier.size(14.dp))
            step.status == StepStatus.Running -> TroupeSpinner(size = 14.dp, color = palette.brandText)
            else -> Box(Modifier.size(6.dp).background(palette.muted, CircleShape))
        }
    }
}

@Composable
private fun StepRow(
    step: AutomationStep,
    decision: ApprovalStepOutput?,
    label: String,
    kind: NodeKind?,
    now: State<Long>,
    last: Boolean,
) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val (statusLabel, statusColor) = stepStatusStyle(step)
    val error = step.error?.takeUnless { it.isBlank() || isCancelledStep(step) || decision != null }
    val rail = palette.glass.edge
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!last) {
                    // The rail from under this step's badge down to the next one.
                    val x = (BadgeSize / 2).toPx().let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                    drawLine(rail, Offset(x, BadgeSize.toPx()), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                }
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StepBadge(step)
        Column(
            modifier = Modifier.weight(1f).padding(bottom = if (last) 0.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.heightIn(min = BadgeSize).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(label, style = typo.titleSmall, color = palette.foreground, modifier = Modifier.weight(1f))
                Text(statusLabel, style = typo.labelMedium, color = statusColor)
            }
            StepMeta(step, kind, now)
            step.iteration?.let {
                Text(stringResource(R.string.automations_step_iteration, it + 1), style = typo.bodySmall, color = palette.muted)
            }
            if (decision?.decision != null && decision.decidedAt != null) {
                val (word, color) = decisionStyle(decision.decision)
                Text(
                    text = stringResource(R.string.automations_decision_line, word, formatDateTime(decision.decidedAt)),
                    style = typo.bodySmall.tabularNums(),
                    color = color,
                )
            }
            if (error != null) {
                Text(error, style = typo.bodySmall, color = palette.destructive, modifier = Modifier.automationErrorBox())
            }
            displayedOutput(step)?.let { StepOutput(it, Modifier.padding(top = 6.dp)) }
        }
    }
}

/**
 * The step's kind and timing, such as "Agent · took 2 min 41 s" or "Approval · 5 h 12 min left". Reads the clock,
 * so a tick recomposes this line alone.
 */
@Composable
private fun StepMeta(step: AutomationStep, kind: NodeKind?, now: State<Long>) {
    val palette = TroupeTheme.palette
    val resources = LocalResources.current
    val started = step.startedAt
    val finished = step.finishedAt
    val left = stepTimeLeftMs(step, now.value)
    val timing = when {
        started != null && finished != null ->
            stringResource(R.string.automations_step_took, formatDuration(resources, maxOf(0L, finished - started)))
        left != null -> stringResource(R.string.automations_step_time_left, formatDuration(resources, left))
        started != null -> stringResource(R.string.automations_run_started, formatDateTime(started))
        else -> null
    }
    val kindLabel = kind?.let { stringResource(nodeKindRes(it)) }
    val text = listOfNotNull(kindLabel, timing).joinToString(stringResource(R.string.automations_policy_separator))
    if (text.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (kind != null) Icon(nodeKindIcon(kind), contentDescription = null, tint = palette.muted, modifier = Modifier.size(13.dp))
        Text(text, style = TroupeTheme.typography.bodySmall.tabularNums(), color = palette.muted)
    }
}

@Composable
private fun decisionStyle(decision: ApprovalDecision): Pair<String, Color> {
    val palette = TroupeTheme.palette
    return when (decision) {
        ApprovalDecision.Approved -> stringResource(R.string.automations_decision_approved) to palette.success
        ApprovalDecision.Rejected -> stringResource(R.string.automations_decision_rejected) to palette.destructive
        ApprovalDecision.TimedOut -> stringResource(R.string.automations_decision_timed_out) to palette.destructive
    }
}

/**
 * A step's output in a terminal-surface well, folded away until asked for; it is formatted only once it is open,
 * off the main thread.
 */
@Composable
private fun StepOutput(output: JsonElement, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    var expanded by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (expanded) R.string.automations_output_expanded else R.string.automations_output_collapsed)
    Column(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(14.dp), fill = palette.glass.terminal, highlight = false),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = state }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.automations_output_title),
                style = TroupeTheme.typography.bodySmall.copy(fontWeight = TroupeTheme.typography.labelLarge.fontWeight),
                color = palette.secondary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) TroupeIcons.ChevronDown else TroupeIcons.ChevronRight,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(16.dp),
            )
        }
        if (expanded) OutputText(output)
    }
}

@Composable
private fun OutputText(output: JsonElement) {
    val palette = TroupeTheme.palette
    val typo = TroupeTheme.typography
    val preview by produceState<OutputPreview?>(null, output) { value = withContext(Dispatchers.Default) { outputPreview(output) } }
    val shown = preview
    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (shown == null) {
            Text(stringResource(R.string.automations_output_loading), style = typo.bodySmall, color = palette.muted)
        } else {
            Text(
                text = shown.text,
                style = typo.labelMedium.copy(fontFamily = MonoFamily, fontWeight = typo.bodySmall.fontWeight, lineHeight = 19.sp),
                color = palette.secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp)
                    .verticalScroll(rememberScrollState()),
            )
        }
        if (shown?.truncated == true) {
            Text(stringResource(R.string.automations_output_truncated), style = typo.bodySmall, color = palette.muted)
        }
    }
}
