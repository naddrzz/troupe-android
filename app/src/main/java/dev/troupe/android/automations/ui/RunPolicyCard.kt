package dev.troupe.android.automations.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.troupe.android.R
import dev.troupe.android.automations.protocol.AgentPolicy
import dev.troupe.android.automations.protocol.AgentTool
import dev.troupe.android.automations.protocol.Automation
import dev.troupe.android.automations.protocol.McpToolPolicy
import dev.troupe.android.automations.protocol.NodeId
import dev.troupe.android.automations.protocol.RunPolicy
import dev.troupe.android.core.theme.MonoFamily
import dev.troupe.android.core.theme.TroupeTheme
import dev.troupe.android.core.theme.glass
import dev.troupe.android.core.ui.GlassRadius
import dev.troupe.android.core.ui.glass

/**
 * What the automation will do once armed, exactly as the host derived it (`RunPolicy`), as the web's `RunPolicyCard`
 * shows it: a section label with the revision, then a glass card with the untrusted-flow warning and one row per
 * grant. Read-only: approving a revision is done from Troupe on a computer for now, which the header's hint says.
 */
@Composable
fun RunPolicyCard(automation: Automation, policy: RunPolicy, modifier: Modifier = Modifier) {
    val palette = TroupeTheme.palette
    val resources = LocalResources.current
    val labels = nodeLabels(automation.graph)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(
            text = stringResource(R.string.automations_policy_title),
            hint = stringResource(R.string.automations_policy_revision, automation.revision),
        )
        Column(Modifier.fillMaxWidth().glass(GlassRadius.Group)) {
            if (policy.untrustedFlow) {
                Row(
                    modifier = Modifier
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                        .fillMaxWidth()
                        .background(palette.glass.warningTint, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = AutomationIcons.TriangleAlert,
                        contentDescription = null,
                        tint = palette.warning,
                        modifier = Modifier.padding(top = 2.dp).size(14.dp),
                    )
                    Text(stringResource(R.string.automations_policy_untrusted), style = TroupeTheme.typography.bodySmall, color = palette.warning)
                }
            }
            PolicyRow(AutomationIcons.Bot, R.string.automations_policy_agents, first = true) {
                if (policy.agents.isEmpty()) {
                    NoneText()
                } else {
                    policy.agents.forEach { agent ->
                        PolicyText(nodeDetail(resources, labelOrId(labels, agent.nodeId), agentDetail(resources, agent)))
                    }
                }
            }
            PolicyRow(AutomationIcons.KeyRound, R.string.automations_policy_secrets) {
                PerNodeList(policy.secrets.map { it.nodeId to it.names }, labels, resources)
            }
            PolicyRow(AutomationIcons.Globe, R.string.automations_policy_hosts) {
                PerNodeList(policy.outboundHosts.map { it.nodeId to it.hosts }, labels, resources)
            }
            PolicyRow(AutomationIcons.Plug, R.string.automations_policy_mcp_tools) {
                if (policy.mcpTools.isEmpty()) {
                    NoneText()
                } else {
                    policy.mcpTools.forEach { call ->
                        PolicyText(nodeDetail(resources, labelOrId(labels, call.nodeId), mcpCallDetail(resources, call)))
                    }
                }
            }
            PolicyRow(AutomationIcons.CircleAlert, R.string.automations_policy_on_failure) { PolicyText(policy.failurePolicy) }
        }
    }
}

/** One grant: a 15dp glyph, a muted term and its values; rows after the first are split by a hairline. */
@Composable
private fun PolicyRow(icon: ImageVector, @StringRes term: Int, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val palette = TroupeTheme.palette
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(palette.glass.edge))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.muted, modifier = Modifier.padding(top = 2.dp).size(15.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(term), style = TroupeTheme.typography.bodySmall, color = palette.muted)
            content()
        }
    }
}

private val ValueStyleSize = 14.sp

@Composable
private fun PolicyText(text: String, mono: Boolean = false) {
    val typo = TroupeTheme.typography
    Text(
        text = text,
        style = if (mono) typo.bodySmall.copy(fontFamily = MonoFamily) else typo.bodyMedium.copy(fontSize = ValueStyleSize, lineHeight = 20.sp),
        color = TroupeTheme.palette.foreground,
    )
}

@Composable
private fun NoneText() {
    Text(
        text = stringResource(R.string.automations_policy_none),
        style = TroupeTheme.typography.bodyMedium.copy(fontSize = ValueStyleSize),
        color = TroupeTheme.palette.mutedForeground,
    )
}

/** One line per node: its label and what it was granted (secret names, hosts), the grants in mono. */
@Composable
private fun PerNodeList(entries: List<Pair<NodeId, List<String>>>, labels: Map<NodeId, String>, resources: Resources) {
    if (entries.isEmpty()) {
        NoneText()
        return
    }
    val separator = resources.getString(R.string.automations_list_separator)
    entries.forEach { (nodeId, items) ->
        PolicyText(resources.getString(R.string.automations_policy_node_items, labelOrId(labels, nodeId), items.joinToString(separator)), mono = true)
    }
}

private fun nodeDetail(resources: Resources, label: String, detail: String) =
    resources.getString(R.string.automations_policy_node_detail, label, detail)

private fun agentDetail(resources: Resources, agent: AgentPolicy): String {
    val model = agent.model
    val parts = buildList {
        add(if (model != null) resources.getString(R.string.automations_policy_agent_model, agent.agentId, model) else agent.agentId)
        add(resources.getString(R.string.automations_policy_agent_timeout, formatDuration(resources, agent.timeoutMs)))
        add(agentToolsLabel(resources, agent.tools))
        if (AgentTool.Other in agent.tools) {
            add(
                if (agent.mcpServers.isEmpty()) {
                    resources.getString(R.string.automations_policy_no_mcp_servers)
                } else {
                    resources.getString(R.string.automations_policy_mcp_servers, agent.mcpServers.joinToString(resources.getString(R.string.automations_list_separator)) { it.name })
                },
            )
        }
    }
    return parts.joinToString(resources.getString(R.string.automations_policy_separator))
}

private fun agentToolsLabel(resources: Resources, tools: List<AgentTool>): String =
    if (tools.isEmpty()) {
        resources.getString(R.string.automations_policy_no_tools)
    } else {
        val names = tools.joinToString(resources.getString(R.string.automations_list_separator)) { resources.getString(toolLabelRes(it)) }
        resources.getString(R.string.automations_policy_tools, names)
    }

@StringRes
private fun toolLabelRes(tool: AgentTool): Int = when (tool) {
    AgentTool.Read -> R.string.automations_tool_read
    AgentTool.Search -> R.string.automations_tool_search
    AgentTool.Edit -> R.string.automations_tool_edit
    AgentTool.Execute -> R.string.automations_tool_execute
    AgentTool.Fetch -> R.string.automations_tool_fetch
    AgentTool.Other -> R.string.automations_tool_other
}

private fun mcpCallDetail(resources: Resources, call: McpToolPolicy): String {
    val serverName = call.serverName
    return if (serverName == null) {
        resources.getString(R.string.automations_policy_mcp_call_unconfigured, call.tool, call.serverId)
    } else {
        resources.getString(R.string.automations_policy_mcp_call, call.tool, serverName, call.serverId)
    }
}
