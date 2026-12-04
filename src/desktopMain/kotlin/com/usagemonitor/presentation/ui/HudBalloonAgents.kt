package com.usagemonitor.presentation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.usagemonitor.HUD_BALLOON_BODY_LINE
import com.usagemonitor.HUD_BALLOON_QUOTA_TITLE
import com.usagemonitor.HUD_SESSION_BOX_PADDING
import com.usagemonitor.HUD_SESSION_SIGNAL_LINE
import com.usagemonitor.HUD_WORD_LINE
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.hudRunningAgentsBlockHeight
import com.usagemonitor.hudSessionBoxHeight
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.components.appSurfaceBlock
import com.usagemonitor.presentation.ui.components.color
import com.usagemonitor.presentation.ui.theme.AppShapes
import com.usagemonitor.presentation.ui.theme.AppSpacing

/** Largura do filete de 2 dp: a barra de tom da caixa e a de cada agente. */
private val HUD_SESSION_RULE_WIDTH = 2.dp

/**
 * A caixa "Sessões CLI" do balão: os sinais de sessão e, abaixo, os agentes em execução,
 * numa superfície só. A altura é [hudSessionBoxHeight], a mesma que o balão soma.
 * Componente sem estado; o texto vem pronto e nunca é HTML.
 */
@Composable
internal fun HudBalloonSessionBox(
    signals: List<HudSessionSignal>,
    runningAgents: List<SubagentSummary>,
    language: AppLanguage
) {
    val info = AppTone.INFO.color()
    val barColor = if (signals.isEmpty()) info else hudSessionSignalsTone(signals).color()
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val lines = hudRunningAgentLines(runningAgents, language)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(hudSessionBoxHeight(signals.size, runningAgents.size))
            .appSurfaceBlock(shape = AppShapes.small)
            .testTag(HUD_BALLOON_SESSION_SIGNALS_TAG)
    ) {
        Box(Modifier.width(HUD_SESSION_RULE_WIDTH).fillMaxHeight().background(barColor))
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = HUD_SESSION_BOX_PADDING, horizontal = AppSpacing.sm)
        ) {
            HudSessionText(
                text = localized(language, "Sessões CLI", "CLI sessions"),
                color = ink,
                modifier = Modifier.height(HUD_BALLOON_QUOTA_TITLE)
            )
            // Os sinais são um Text só, unidos por "\n", como o AppBanner fazia: um nó por caixa.
            if (signals.isNotEmpty()) {
                Text(
                    text = signals.joinToString("\n") { signal -> signal.text },
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = signals.size,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(HUD_SESSION_SIGNAL_LINE * signals.size)
                )
            }
            if (signals.isNotEmpty() && lines != null) Spacer(Modifier.height(AppSpacing.sm))
            if (lines != null) {
                val rule = MaterialTheme.colorScheme.outline
                HudRunningAgentsBlock(lines, runningAgents.size, info, ink, muted, rule)
            }
        }
    }
}

/**
 * Agentes em execução dentro da caixa, no AZ1: cabeçalho em corpo sobre o texto; por agente, um
 * filete de 2 dp na cor de contorno, o título em corpo, o estado em [info] e o subtítulo em mono
 * [muted]; e o "+N" em mono. Linhas em corpo ocupam [HUD_BALLOON_BODY_LINE]; as em mono, [HUD_WORD_LINE].
 */
@Composable
private fun HudRunningAgentsBlock(
    lines: HudRunningAgentLines,
    agentCount: Int,
    info: Color,
    ink: Color,
    muted: Color,
    rule: Color
) {
    val body = MaterialTheme.typography.bodySmall
    Column(
        Modifier
            .fillMaxWidth()
            .height(hudRunningAgentsBlockHeight(agentCount))
            .testTag(HUD_BALLOON_RUNNING_AGENTS_TAG)
    ) {
        HudSessionText(lines.header, ink, Modifier.height(HUD_BALLOON_BODY_LINE), body)
        lines.agents.forEach { agent ->
            Row(Modifier.fillMaxWidth().height(HUD_BALLOON_BODY_LINE + HUD_WORD_LINE)) {
                Box(Modifier.width(HUD_SESSION_RULE_WIDTH).fillMaxHeight().background(rule))
                Column(Modifier.weight(1f).padding(start = AppSpacing.sm)) {
                    Row(Modifier.fillMaxWidth()) {
                        HudSessionText(agent.title, ink, Modifier.weight(1f).height(HUD_BALLOON_BODY_LINE), body)
                        HudSessionText(agent.state, info, Modifier.height(HUD_BALLOON_BODY_LINE), body)
                    }
                    HudSessionText(agent.subtitle.orEmpty(), muted, Modifier.height(HUD_WORD_LINE))
                }
            }
        }
        lines.moreLine?.let { more -> HudSessionText(more, muted, Modifier.height(HUD_WORD_LINE)) }
    }
}

@Composable
private fun HudSessionText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelSmall
) {
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}
