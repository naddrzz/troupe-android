package dev.troupe.android.agents

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import dev.troupe.android.R
import dev.troupe.android.core.ui.TroupeIcons

@Composable
fun AgentProviderIcon(providerId: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val drawable = when (providerId?.removePrefix("acp-registry:")) {
        "codex-acp" -> R.drawable.agent_provider_codex_acp
        "claude-acp" -> R.drawable.agent_provider_claude_acp
        "gemini" -> R.drawable.agent_provider_gemini
        "cursor" -> R.drawable.agent_provider_cursor
        "opencode" -> R.drawable.agent_provider_opencode
        "pi-acp" -> R.drawable.agent_provider_pi_acp
        else -> null
    }
    if (drawable == null) Icon(TroupeIcons.Bot, contentDescription = null, modifier = modifier, tint = tint)
    else Icon(painterResource(drawable), contentDescription = null, modifier = modifier, tint = tint)
}
