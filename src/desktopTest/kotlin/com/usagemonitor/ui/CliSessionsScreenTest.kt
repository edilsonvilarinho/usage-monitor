package com.usagemonitor.ui

import com.usagemonitor.presentation.ui.CLI_TURN_CHART_GRID_TAG

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.UsageExportFormat
import com.usagemonitor.domain.entity.AccountCreditUsage
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionDetail
import com.usagemonitor.domain.entity.CliSessionRange
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.CliSessionTurn
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.presentation.ui.CliSessionAgentsSection
import com.usagemonitor.presentation.ui.CLI_SUBAGENTS_NEXT_PAGE_TAG
import com.usagemonitor.presentation.ui.CLI_SUBAGENTS_PAGE_SIZE_TAG_PREFIX
import com.usagemonitor.presentation.CliSubagentSort
import com.usagemonitor.presentation.ui.cliSubagentRowTag
import androidx.compose.runtime.remember
import com.usagemonitor.domain.entity.CliUsageGroupRow
import com.usagemonitor.domain.entity.MICROS_PER_USD
import com.usagemonitor.domain.entity.MonthlyBudgetStatus
import com.usagemonitor.domain.entity.OutputThroughput
import com.usagemonitor.domain.entity.toUsageBreakdown
import com.usagemonitor.domain.usecase.CliSessionDetailResult
import com.usagemonitor.domain.usecase.ComputeCliSessionAnalyticsUseCase
import com.usagemonitor.presentation.ui.CliSessionsContent
import com.usagemonitor.presentation.ui.cliSessionStalledTag
import com.usagemonitor.presentation.ui.sessionModelMixLineTag
import com.usagemonitor.presentation.ui.SESSION_MODEL_ROW_TAG_PREFIX
import com.usagemonitor.presentation.ui.SESSION_MODEL_TABLE_TAG
import com.usagemonitor.presentation.ui.TOTAL_SESSIONS_BLOCK_TAG
import com.usagemonitor.presentation.ui.DETAIL_SCROLLBAR_TAG
import com.usagemonitor.presentation.ui.EXPORT_CSV_TAG
import com.usagemonitor.presentation.ui.EXPORT_JSON_TAG
import com.usagemonitor.presentation.ui.EXPORT_PDF_TAG
import com.usagemonitor.presentation.ui.LIST_SCROLLBAR_TAG
import com.usagemonitor.presentation.ui.BREAKDOWN_AXIS_TAB_TAG_PREFIX
import com.usagemonitor.presentation.ui.BREAKDOWN_FILTER_TAG
import com.usagemonitor.presentation.ui.BREAKDOWN_NEXT_PAGE_TAG
import com.usagemonitor.presentation.ui.BREAKDOWN_PAGE_SIZE_TAG_PREFIX
import com.usagemonitor.presentation.ui.BREAKDOWN_SORT_DIRECTION_TAG
import com.usagemonitor.presentation.ui.BREAKDOWN_SORT_TAG_PREFIX
import com.usagemonitor.presentation.ui.REFRESHING_NOTICE_TAG
import com.usagemonitor.presentation.ui.TAB_BREAKDOWN_TAG
import com.usagemonitor.presentation.ui.TAB_SESSIONS_TAG
import com.usagemonitor.presentation.viewmodel.CliExportOutcome
import com.usagemonitor.presentation.viewmodel.CliSessionDetailUiState
import com.usagemonitor.presentation.viewmodel.CliSessionsUiState
import com.usagemonitor.presentation.viewmodel.CliSessionsView
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.usagemonitor.presentation.ui.CliSessionsLabels
import com.usagemonitor.presentation.ui.CLI_SESSION_COLUMN_HEADER_TAG
import com.usagemonitor.presentation.ui.cliSessionRowTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText

@OptIn(ExperimentalTestApi::class)
class CliSessionsScreenTest {

    /**
     * A aba de resumo empilha totais, ritmo e a lista do eixo numa coluna só, e
     * quem limita o que o `LazyColumn` compõe é a **cena** do teste — 1024 × 768
     * por padrão —, não o `Box` interno. Com a IBM Plex, mais larga que a fonte
     * de sistema que a app usava antes, os rótulos ocupam mais linhas e o último
     * item da página cai fora: o assert falharia por viewport, não por
     * comportamento.
     */
    private companion object {
        const val BREAKDOWN_SCENE_HEIGHT = 1_600
    }

    /**
     * A marca sai do mapa de sessões sem resposta, não do resumo da sessão: ela
     * vem da cauda do transcript, e linha sem entrada no mapa não ganha marca
     * nenhuma.
     */
    @Test
    fun `only the unanswered session row carries the stalled mark`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                summary("session-abcdef01"),
                                summary("session-beefcafe")
                            ),
                            stalledSessions = mapOf("session-abcdef01" to 3L * 60 * 60 * 1_000)
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Árvore não mesclada: a linha inteira é clicável e mescla os descendentes,
        // então a marca não aparece como nó próprio na árvore mesclada.
        onNodeWithTag(cliSessionStalledTag("session-abcdef01"), useUnmergedTree = true)
            .assertIsDisplayed()
        onNodeWithText("Sem resposta há 3h00").assertIsDisplayed()
        onAllNodesWithTag(cliSessionStalledTag("session-beefcafe"), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun `list shows session count total tokens and total cost`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01", costMicros = 1_230_000L))
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // O bloco carrega rótulo e número separados; nem um nem outro serve
        // sozinho como âncora — "1" aparece em mais de um canto da tela e
        // "Sessões" também é o rótulo da aba —, então a âncora é o bloco.
        onNode(hasTestTag(TOTAL_SESSIONS_BLOCK_TAG) and hasAnyDescendant(hasText("1")))
            .assertIsDisplayed()
        onNode(hasTestTag(TOTAL_SESSIONS_BLOCK_TAG) and hasAnyDescendant(hasText("Sessões")))
            .assertIsDisplayed()
        onNodeWithText("session-").assertIsDisplayed()
        onNodeWithText("\$1.23").assertIsDisplayed()
        onNodeWithText("custo estimado · últimas 5h").assertIsDisplayed()
    }

    @Test
    fun `header names the end of the quota window when the cutoff is anchored`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            rangeEndsAt = Instant.parse("2026-08-11T03:30:00Z"),
                            rangeAnchored = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // 03:30 UTC = 00:30 BRT, o reinício mostrado no card do dashboard.
        onNodeWithText("custo estimado · janela 5h até 11/08 00:30 BRT").assertIsDisplayed()
    }

    /**
     * Issue #35: reset vencido ancora a janela nova no próprio reset, mas o fim
     * dela só existe quando a API publicar o `resets_at` seguinte. Dizer "até
     * HH:MM" ali seria inventar um horário.
     */
    @Test
    fun `header names the window opened by the reset when its end is unknown`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            rangeEndsAt = null,
                            rangeAnchored = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("custo estimado · janela 5h desde o reinício").assertIsDisplayed()
    }

    /** 7 dias é janela corrida desde a issue #28: sem "até", e no masculino. */
    @Test
    fun `header names the 7d window as a sliding one`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            range = CliSessionRange.LAST_7D
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("custo estimado · últimos 7 dias").assertIsDisplayed()
    }

    @Test
    fun `empty list in the 7d window points at the filter`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = emptyList(),
                            range = CliSessionRange.LAST_7D
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Nenhuma sessão com atividade nos últimos 7 dias. Escolha uma janela maior.")
            .assertIsDisplayed()
    }

    @Test
    fun `empty list inside a quota window says so`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = emptyList(),
                            rangeEndsAt = Instant.parse("2026-08-11T03:30:00Z"),
                            rangeAnchored = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Nenhuma sessão nesta janela de quota (5h). Escolha uma janela maior.")
            .assertIsDisplayed()
    }

    @Test
    fun `header totals the tokens of the listed sessions`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01"), summary("session-abcdef02"))
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // 41K por sessão nas linhas; só o header mostra a soma das duas.
        onNodeWithText("82K").assertIsDisplayed()
    }

    @Test
    fun `header names the account the sessions belong to`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            profileLabel = "INFORMATA2"
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("INFORMATA2").assertIsDisplayed()
    }

    @Test
    fun `header offers every window with the active one selected`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            range = CliSessionRange.LAST_7D
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("5h").assertIsDisplayed()
        onNodeWithText("30 dias").assertIsDisplayed()
        onNodeWithText("Total").assertIsDisplayed()
        onNodeWithText("7 dias").assertIsSelected()
    }

    @Test
    fun `clicking a window chip reports the selection`() = runDesktopComposeUiTest {
        val selected = mutableListOf<CliSessionRange>()

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = { range -> selected.add(range) },
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Total").performClick()

        assertEquals(listOf(CliSessionRange.ALL), selected)
    }

    @Test
    fun `the list header has no back button and no refresh button`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            lastChangedAt = Instant.parse("2026-08-10T21:04:37Z")
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // O fechamento da janela é do title bar; um "Voltar" aqui não teria destino.
        onNodeWithText("Voltar").assertDoesNotExist()
        // A tela se atualiza sozinha: o botão saiu e a pílula ocupou o lugar dele.
        onNodeWithText("Atualizar").assertDoesNotExist()
        onNodeWithText("AO VIVO").assertIsDisplayed()
        onNodeWithText("última alteração 10/08 18:04 BRT").assertIsDisplayed()
    }

    @Test
    fun `the list header says so when nothing has changed yet`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("sem alterações ainda").assertIsDisplayed()
    }

    @Test
    fun `the list row carries the session status with the number behind it`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                // 650K de contexto vivo numa janela de 1M.
                                summary("session-abcdef01").copy(
                                    liveContextTokens = 650_000L,
                                    liveContextModel = "claude-opus-5"
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // O status que antes exigia abrir o detalhe, com a evidência que o gerou.
        onNodeWithText("Saturada").assertIsDisplayed()
        onNodeWithText("65% da janela · \$0.3250 por mensagem").assertIsDisplayed()
    }

    @Test
    fun `the list row names the models of the session with their share`() = runDesktopComposeUiTest {
        val session = summary("session-abcdef01").copy(
            modelBreakdown = listOf(
                CliUsageGroupRow(sessionId = "session-abcdef01", model = "claude-opus-5", turnCount = 3, outputTokens = 1_000_000L),
                CliUsageGroupRow(sessionId = "session-abcdef01", model = "claude-unknown-9", turnCount = 1, outputTokens = 1_000L)
            ).toUsageBreakdown().byModel
        )
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(session)),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // A fatia é do custo; o modelo sem tarifa leva a palavra, nunca 0% (#445).
        onNodeWithTag(sessionModelMixLineTag("session-abcdef01"), useUnmergedTree = true)
            .assertTextEquals("Modelos (% do custo): claude-opus-5 100% · claude-unknown-9 sem tarifa")
    }

    @Test
    fun `the list row without a model breakdown draws no model line`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithTag(sessionModelMixLineTag("session-abcdef01"), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `detail lists each model of the session with cache read and write`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01", costMicros = 5_000_000L)
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(
                turn(seq = 1, cacheReadTokens = 10_000L, cacheWrite1hTokens = 4_000L, model = "claude-opus-5"),
                turn(seq = 2, cacheReadTokens = 30_000L, cacheWrite5mTokens = 2_000L, model = "claude-haiku-4-5"),
                turn(seq = 3, cacheReadTokens = 20_000L, model = "claude-opus-5")
            )
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(1_400.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithTag(SESSION_MODEL_TABLE_TAG).performScrollTo().assertIsDisplayed()
        onNodeWithText("Modelos da sessão").assertExists()
        onNodeWithText("2 modelos · participação no custo estimado").assertExists()
        // Opus primeiro: a ordem é pela fatia do custo.
        onNodeWithTag("${SESSION_MODEL_ROW_TAG_PREFIX}claude-opus-5")
            .assert(hasAnyDescendant(hasText("2")))
            .assert(hasAnyDescendant(hasText("30K")))
        onNodeWithTag("${SESSION_MODEL_ROW_TAG_PREFIX}claude-haiku-4-5")
            .assert(hasAnyDescendant(hasText("2K")))
    }

    @Test
    fun `the list row reports an unknown window instead of guessing one`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                summary("session-abcdef01").copy(
                                    primaryModel = "claude-3-5-sonnet",
                                    liveContextTokens = 10_000L,
                                    liveContextModel = "claude-3-5-sonnet"
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("janela do modelo desconhecida · \$0.0000 por mensagem").assertIsDisplayed()
    }

    @Test
    fun `the header counts the saturated and attention sessions`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                // 650K, 450K e 10K de contexto vivo numa janela de 1M.
                                summary("session-a").copy(
                                    liveContextTokens = 650_000L,
                                    liveContextModel = "claude-opus-5"
                                ),
                                summary("session-b").copy(
                                    liveContextTokens = 450_000L,
                                    liveContextModel = "claude-opus-5"
                                ),
                                summary("session-c").copy(
                                    liveContextTokens = 10_000L,
                                    liveContextModel = "claude-opus-5"
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // O veredito por sessão já está na linha, mas some da vista assim que a
        // lista rola.
        onNodeWithText("1 saturada · 1 em atenção").assertIsDisplayed()
    }

    @Test
    fun `the header omits the tally when every session is healthy`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                summary("session-a").copy(
                                    liveContextTokens = 10_000L,
                                    liveContextModel = "claude-opus-5"
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onAllNodesWithText("0 saturadas").assertCountEquals(0)
        onAllNodesWithText("0 em atenção").assertCountEquals(0)
    }

    @Test
    fun `the header tally skips sessions whose model window is unknown`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                summary("session-a").copy(
                                    primaryModel = "claude-3-5-sonnet",
                                    liveContextTokens = 900_000L,
                                    liveContextModel = "claude-3-5-sonnet"
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Sem a janela do modelo não há fração; contá-la seria afirmar o que não
        // se sabe. O mesmo cuidado que a linha da lista já tem.
        onAllNodesWithText("1 saturada").assertCountEquals(0)
        onAllNodesWithText("1 em atenção").assertCountEquals(0)
    }

    @Test
    fun `the header breaks the token total into its components`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01"))
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Sem a composição o total parece volume de conteúdo, quando é cache lido.
        // O rótulo aparece duas vezes: no total do header e na linha da sessão.
        onAllNodesWithText("Tokens (com cache)").assertCountEquals(2)
        onNodeWithText("in 0 · out 1K · cache lido 40K · cache gravado 0").assertIsDisplayed()
    }

    @Test
    fun `empty list with an active window points at the filter`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = emptyList()),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Nenhuma sessão com atividade nas últimas 5h. Escolha uma janela maior.")
            .assertIsDisplayed()
    }

    @Test
    fun `empty list without a window explains where transcripts are read from`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = emptyList(),
                            range = CliSessionRange.ALL
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Nenhuma sessão do Claude Code encontrada em ~/.claude/projects.").assertIsDisplayed()
    }

    @Test
    fun `detail renders the analytics sections once the advanced block is open`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01", costMicros = 5_000_000L)
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(
                turn(seq = 1, cacheReadTokens = 10_000L, cacheWrite1hTokens = 4_000L),
                turn(seq = 2, cacheReadTokens = 30_000L, cacheWrite5mTokens = 2_000L)
            )
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            ),
                            advancedExpanded = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Contexto por turno").assertExists()
        onNodeWithText("Distribuição de custo").assertExists()
        onNodeWithText("Economia do cache").assertExists()
        onNodeWithText("Cache gravado por turno").assertExists()
        onNodeWithText("Custo x economia acumulados").assertExists()
    }

    @Test
    fun `detail opens with the essentials and hides the rest`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01", costMicros = 5_000_000L)
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(
                turn(seq = 1, cacheReadTokens = 10_000L, cacheWrite1hTokens = 4_000L),
                turn(seq = 2, cacheReadTokens = 30_000L, cacheWrite5mTokens = 2_000L)
            )
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // O essencial: veredito, resumo e a grade de gráficos por turno (#393, T3).
        onNodeWithText("Sessão saudável").assertIsDisplayed()
        // "Custo" é o bloco do resumo, a legenda do gráfico de custo da grade e a
        // coluna da tabela de modelos da sessão (#445).
        onAllNodesWithText("Custo").assertCountEquals(3)
        // O bloco do resumo e a coluna da tabela de modelos da sessão (#445).
        onAllNodesWithText("Tokens (com cache)").assertCountEquals(2)
        onNodeWithTag(CLI_TURN_CHART_GRID_TAG).assertExists()
        onNodeWithText("Contexto por turno").assertExists()
        onNodeWithText("Saída por turno").assertExists()
        onNodeWithText("Custo x economia acumulados").assertExists()
        onNodeWithText("Avançado").assertExists()

        // Fechado, o bloco avançado nem entra na árvore.
        onNodeWithText("Distribuição de custo").assertDoesNotExist()
        onNodeWithText("Cache gravado por turno").assertDoesNotExist()
    }

    @Test
    fun `clicking the advanced header reports the toggle`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))
        var toggled = false

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {},
                        onToggleAdvanced = { toggled = true }
                    )
                }
            }
        }

        // A tabela de modelos da sessão (#445) empurra o cabeçalho para baixo da dobra.
        onNodeWithText("Avançado").performScrollTo().performClick()

        assertEquals(true, toggled)
    }

    @Test
    fun `detail shows where the session ran`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01").copy(
            hostName = "DESKTOP-EDILS",
            gitBranch = "feat/cli-sessions-per-account"
        )
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Máquina").assertIsDisplayed()
        onNodeWithText("DESKTOP-EDILS").assertIsDisplayed()
        // Caminho completo do projeto, não só o último segmento da lista.
        onNodeWithText("/workspace/usage-monitor").assertIsDisplayed()
        onNodeWithText("feat/cli-sessions-per-account").assertIsDisplayed()
        onNodeWithText("01/08 07:00 BRT → 01/08 08:00 BRT").assertIsDisplayed()
    }

    @Test
    fun `detail shows a dash when the machine is unknown`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Máquina").assertIsDisplayed()
        // Máquina e branch desconhecidas neste resumo; projeto e período têm valor.
        onAllNodesWithText("—").assertCountEquals(2)
    }

    @Test
    fun `detail banner recommends compacting a saturated session`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        // 650K de contexto vivo numa janela de 1M.
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(turn(seq = 1, cacheReadTokens = 650_000L))
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Sessão saturada").assertIsDisplayed()
        onNodeWithText(
            "Considere /compact ou abrir uma sessão nova: continuar assim sai caro e a janela está perto do limite."
        ).assertIsDisplayed()
        // O motivo do status precisa estar visível para o alerta ser conferível.
        onNodeWithText("65% da janela · \$0.3250 por mensagem").assertIsDisplayed()
    }

    @Test
    fun `the list row says the context is unavailable instead of healthy`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(
                                summary("session-abcdef01").copy(
                                    liveContextTokens = null,
                                    liveContextModel = null
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Contexto indisponível").assertIsDisplayed()
        onNodeWithText("Sessão saudável").assertDoesNotExist()
    }

    @Test
    fun `detail says the context is unavailable instead of healthy`() = runDesktopComposeUiTest {
        // Sem turno da thread principal: contexto vivo e próxima interação são "não medidos".
        val summary = summary("session-abcdef01").copy(liveContextTokens = null, liveContextModel = null)
        val detail = CliSessionDetail(summary = summary, turns = emptyList())

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Contexto indisponível").assertIsDisplayed()
        onNodeWithText("Sessão saudável").assertDoesNotExist()
        // Cartões de contexto vivo e próxima interação mostram "—", não zero.
        assertTrue(onAllNodesWithText("—").fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun `detail banner reports a healthy session`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(turn(seq = 1, cacheReadTokens = 10_000L))
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Sessão saudável").assertIsDisplayed()
    }

    @Test
    fun `detail back button returns to the list`() = runDesktopComposeUiTest {
        var closed = false
        val summary = summary("session-abcdef01")

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Loading(summary.sessionId)
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = { closed = true }
                    )
                }
            }
        }

        onNodeWithText("Voltar").performClick()

        assertEquals(true, closed)
    }

    @Test
    fun `the glossary panel is collapsed until it is opened`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Como ler esta tela").assertExists()
        onNodeWithText("Turno de subagente").assertDoesNotExist()
    }

    @Test
    fun `the open glossary explains the terms of the screen`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            ),
                            glossaryExpanded = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Turno de subagente").assertExists()
        onNodeWithText("Compactação").assertExists()
    }

    /**
     * O idioma tem de chegar ao glossário. O teste de domínio garante que existe
     * texto em inglês; este garante que a tela pede o inglês.
     */
    @Test
    fun `the detail speaks english when the app does`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            ),
                            glossaryExpanded = true
                        ),
                        language = AppLanguage.EN,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("How to read this screen").assertExists()
        onNodeWithText("Subagent turn").assertExists()
        onNodeWithText("Advanced").assertExists()
        // O rótulo em português não pode sobreviver em lugar nenhum da tela.
        onNodeWithText("Turno de subagente").assertDoesNotExist()
        onNodeWithText("Como ler esta tela").assertDoesNotExist()
    }

    @Test
    fun `clicking the glossary header reports the toggle`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))
        var toggled = false

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {},
                        onToggleGlossary = { toggled = true }
                    )
                }
            }
        }

        // A grade de gráficos (#393) empurra o glossário para baixo da dobra.
        onNodeWithText("Como ler esta tela").performScrollTo().performClick()

        assertEquals(true, toggled)
    }

    @Test
    fun `the list carries a scroll indicator`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01"), summary("session-abcdef02"))
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // `assertExists` e não `assertIsDisplayed`: com pouco conteúdo o polegar
        // da barra tem altura zero e não conta como exibido.
        onNodeWithTag(LIST_SCROLLBAR_TAG, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the detail carries a scroll indicator`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01")
        val detail = CliSessionDetail(summary = summary, turns = listOf(turn(seq = 1)))

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithTag(DETAIL_SCROLLBAR_TAG, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `error state shows the message`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Error("índice indisponível"),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("índice indisponível").assertIsDisplayed()
    }

    @Test
    fun `the breakdown tab ranks projects by cost and declares the axes`() = runDesktopComposeUiTest(height = BREAKDOWN_SCENE_HEIGHT) {
        val breakdown = listOf(
            groupRow("s1", "/workspace/alpha", inputTokens = 3_000_000L),
            groupRow("s2", "/workspace/beta", inputTokens = 1_000_000L)
        ).toUsageBreakdown()

        setContent {
            ScreenTestTheme(isDark = true) {
                // Mesma razão de `renderBreakdown`: a coluna do resumo é alta.
                Box(modifier = Modifier.width(900.dp).height(1_500.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            view = CliSessionsView.BREAKDOWN,
                            breakdown = breakdown
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Sem eixo por integrante nem ferramenta neste resumo: só as abas que têm
        // dado aparecem, e "Projeto" é a primeira delas.
        onNodeWithTag("${BREAKDOWN_AXIS_TAB_TAG_PREFIX}PROJECT").assertIsSelected()
        onNodeWithText("alpha").assertIsDisplayed()
        onNodeWithText("beta").assertIsDisplayed()
        onNodeWithText("75%").assertIsDisplayed()
        // Somar seções contaria o mesmo gasto duas vezes; a tela diz isso.
        onNodeWithText(
            "As seções descrevem os mesmos turnos por eixos diferentes — não se somam."
        ).assertIsDisplayed()
    }

    @Test
    fun `o filtro do resumo estreita a lista do eixo`() = runDesktopComposeUiTest(height = BREAKDOWN_SCENE_HEIGHT) {
        val breakdown = listOf(
            groupRow("s1", "/workspace/alpha", inputTokens = 3_000_000L),
            groupRow("s2", "/workspace/beta", inputTokens = 1_000_000L)
        ).toUsageBreakdown()

        renderBreakdown(breakdown)

        onNodeWithTag(BREAKDOWN_FILTER_TAG).performTextInput("alp")

        onNodeWithText("alpha").assertIsDisplayed()
        assertEquals(0, onAllNodesWithText("beta").fetchSemanticsNodes(false).size)
    }

    /** Issue #58: em produção a lista de projetos exigia rolagem sem fim. */
    @Test
    fun `o resumo pagina o eixo e caminha entre as paginas`() = runDesktopComposeUiTest(height = BREAKDOWN_SCENE_HEIGHT) {
        val breakdown = (1..8).map { index ->
            groupRow("s$index", "/workspace/proj$index", inputTokens = index * 1_000_000L)
        }.toUsageBreakdown()

        renderBreakdown(breakdown, pageSizeTag = "${BREAKDOWN_PAGE_SIZE_TAG_PREFIX}5")

        // Cinco por página: o oitavo projeto não cabe na primeira.
        onNodeWithText("proj8").assertIsDisplayed()
        assertEquals(0, onAllNodesWithText("proj1").fetchSemanticsNodes(false).size)

        onNodeWithTag(BREAKDOWN_NEXT_PAGE_TAG).performClick()

        onNodeWithText("proj1").assertIsDisplayed()
        assertEquals(0, onAllNodesWithText("proj8").fetchSemanticsNodes(false).size)
    }

    @Test
    fun `ordenar por nome reordena o eixo`() = runDesktopComposeUiTest(height = BREAKDOWN_SCENE_HEIGHT) {
        val breakdown = listOf(
            groupRow("s1", "/workspace/zulu", inputTokens = 3_000_000L),
            groupRow("s2", "/workspace/alpha", inputTokens = 1_000_000L)
        ).toUsageBreakdown()

        renderBreakdown(breakdown)

        // Por custo, zulu vem primeiro; por nome crescente, alpha.
        onNodeWithTag("${BREAKDOWN_SORT_TAG_PREFIX}NAME").performClick()
        onNodeWithTag(BREAKDOWN_SORT_DIRECTION_TAG).performClick()

        onNodeWithText("alpha").assertIsDisplayed()
        onNodeWithText("zulu").assertIsDisplayed()
    }

    @Test
    fun `trocar a janela avisa que os numeros ainda sao os antigos`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            isRefreshing = true
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithTag(REFRESHING_NOTICE_TAG).assertIsDisplayed()
    }

    private fun ComposeUiTest.renderBreakdown(
        breakdown: com.usagemonitor.domain.entity.CliUsageBreakdown,
        pageSizeTag: String? = null
    ) {
        setContent {
            ScreenTestTheme(isDark = true) {
                // Acompanha [BREAKDOWN_SCENE_HEIGHT]: o `Box` não pode ser o
                // limite mais apertado, ou a cena maior não serviria de nada.
                Box(modifier = Modifier.width(900.dp).height(1_500.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            view = CliSessionsView.BREAKDOWN,
                            breakdown = breakdown
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }
        if (pageSizeTag != null) {
            onNodeWithTag(pageSizeTag).performClick()
        }
    }

    @Test
    fun `the breakdown tab reports a stale reading without hiding the numbers`() = runDesktopComposeUiTest {
        val breakdown = listOf(groupRow("s1", "/workspace/alpha", inputTokens = 1_000_000L)).toUsageBreakdown()

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            view = CliSessionsView.BREAKDOWN,
                            breakdown = breakdown,
                            breakdownError = "banco travado"
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("alpha").assertIsDisplayed()
        onNodeWithText(
            "Última leitura falhou; os números são da anterior. banco travado"
        ).assertIsDisplayed()
    }

    @Test
    fun `clicking the breakdown tab emits the view change`() = runDesktopComposeUiTest {
        var selected: CliSessionsView? = null

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {},
                        onSelectView = { view -> selected = view }
                    )
                }
            }
        }

        onNodeWithTag(TAB_SESSIONS_TAG).assertIsSelected()
        onNodeWithTag(TAB_BREAKDOWN_TAG).performClick()

        assertEquals(CliSessionsView.BREAKDOWN, selected)
    }

    @Test
    fun `the export buttons report the chosen format`() = runDesktopComposeUiTest {
        var chosen: UsageExportFormat? = null

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {},
                        onExport = { format -> chosen = format }
                    )
                }
            }
        }

        onNodeWithTag(EXPORT_CSV_TAG).performClick()
        assertEquals(UsageExportFormat.CSV, chosen)

        onNodeWithTag(EXPORT_JSON_TAG).performClick()
        assertEquals(UsageExportFormat.JSON, chosen)
    }

    /**
     * O relatório não passa por [UsageExportFormat]: ele é o recorte inteiro da
     * janela e tem ação própria, com sessões e resumo no mesmo arquivo.
     */
    @Test
    fun `the pdf button reports its own action`() = runDesktopComposeUiTest {
        var chosenFormat: UsageExportFormat? = null
        var reportRequests = 0

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary("session-abcdef01"))),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {},
                        onExport = { format -> chosenFormat = format },
                        onExportReport = { reportRequests += 1 }
                    )
                }
            }
        }

        onNodeWithTag(EXPORT_PDF_TAG).performClick()

        assertEquals(1, reportRequests)
        assertEquals(null, chosenFormat)
    }

    /**
     * As duas moedas ficam em linhas separadas: somar o custo em USD aos
     * créditos numa conta em BRL daria um número inventado.
     */
    @Test
    fun `the budget card keeps the account currency apart`() = runDesktopComposeUiTest(height = BREAKDOWN_SCENE_HEIGHT) {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(1_500.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-abcdef01")),
                            view = CliSessionsView.BREAKDOWN,
                            breakdown = listOf(
                                groupRow("s1", "/workspace/alpha", inputTokens = 1_000_000L)
                            ).toUsageBreakdown(),
                            budget = MonthlyBudgetStatus(
                                limitMicros = 200L * MICROS_PER_USD,
                                spentMicros = 150L * MICROS_PER_USD,
                                daysElapsed = 15,
                                daysInMonth = 31
                            ),
                            accountCredits = AccountCreditUsage(
                                usedMinorUnits = 27_500L,
                                limitMinorUnits = 55_000L,
                                currencyCode = "BRL"
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Orçamento do mês").assertIsDisplayed()
        onNodeWithText("\$150.00 de \$200.00").assertIsDisplayed()
        onNodeWithText(
            "Créditos de uso da conta: BRL 275.00 de BRL 550.00 (moeda da conta, não convertida)"
        ).assertIsDisplayed()
    }

    private fun groupRow(
        sessionId: String,
        cwd: String,
        inputTokens: Long = 0L
    ): CliUsageGroupRow {
        return CliUsageGroupRow(
            sessionId = sessionId,
            cwd = cwd,
            gitBranch = "main",
            model = "claude-opus-5",
            turnCount = 1,
            inputTokens = inputTokens
        )
    }

    /**
     * Blocos que só aparecem com medida: tempo ativo e vazão. O custo com turno sem tarifa
     * leva o `+`, e o aviso do índice e a falha da exportação ficam escritos.
     */
    @Test
    fun `the totals show the partial cost, the measured blocks, the index warning and a failed export`() = runDesktopComposeUiTest {
        val sessions = listOf(
            summary("session-a", costMicros = 2L * MICROS_PER_USD).copy(
                unpricedTurnCount = 1,
                activeMillis = 90L * 60 * 1_000,
                throughput = OutputThroughput(outputTokens = 4_000L, generationMillis = 100_000L)
            ),
            summary("session-b", costMicros = 1L * MICROS_PER_USD).copy(
                activeMillis = 30L * 60 * 1_000,
                throughput = OutputThroughput(outputTokens = 1_000L, generationMillis = 100_000L)
            )
        )
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_000.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = sessions,
                            indexWarning = "Índice parcial: 2 arquivos ilegíveis",
                            exportOutcome = CliExportOutcome.Failed("disco cheio")
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("\$3.00+").assertIsDisplayed()
        // "Tempo ativo" também é cabeçalho de coluna da lista: o bloco é o segundo nó.
        onAllNodesWithText("Tempo ativo").assertCountEquals(2)
        onNodeWithText("2h00").assertIsDisplayed()
        onNodeWithText("saída · ponta a ponta").assertIsDisplayed()
        // Total sobre total (#381): 5 000 tokens em 200 s, não a média de 40 e 10.
        onNodeWithText("25 tok/s").assertIsDisplayed()
        onNodeWithText("Índice parcial: 2 arquivos ilegíveis").assertIsDisplayed()
        onNodeWithText("Falha ao exportar: disco cheio").assertIsDisplayed()
    }

    /** Sem sessão com medida, os blocos de tempo e vazão não ocupam espaço para dizer "—". */
    @Test
    fun `without a measured session the active time and throughput blocks stay out`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_000.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary("session-a")),
                            exportOutcome = CliExportOutcome.Saved("/tmp/sessoes.csv")
                        ),
                        language = AppLanguage.EN,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Só o cabeçalho da coluna da lista: o bloco do total não entrou.
        onAllNodesWithText("Active time").assertCountEquals(1)
        onAllNodesWithText("output · end to end").assertCountEquals(0)
        onNodeWithText("Exported to /tmp/sessoes.csv").assertIsDisplayed()
    }

    /**
     * Clique no cabeçalho ordena a lista pela coluna (#537): maior primeiro, depois menor, depois a
     * ordem publicada pelo estado. A ordem mora na tela, não no estado publicado.
     */
    @Test
    fun `clicking the cost header sorts the sessions, reverses them, then restores the published order`() =
        runDesktopComposeUiTest {
            setContent {
                ScreenTestTheme(isDark = true) {
                    Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                        CliSessionsContent(
                            state = CliSessionsUiState.Success(sessions = costSessions()),
                            language = AppLanguage.PT,
                            onSelectRange = {},
                            onOpenSession = {},
                            onCloseDetail = {}
                        )
                    }
                }
            }
            val cost = CliSessionsLabels.columnCost(AppLanguage.PT)
            val published = listOf("aaaa0001", "bbbb0002", "cccc0003")

            assertEquals(published, rowOrder(published))
            onNode(hasText(cost) and hasAnyAncestor(hasTestTag(CLI_SESSION_COLUMN_HEADER_TAG))).performClick()
            assertEquals(listOf("bbbb0002", "cccc0003", "aaaa0001"), rowOrder(published))
            onNode(hasText(cost) and hasAnyAncestor(hasTestTag(CLI_SESSION_COLUMN_HEADER_TAG))).performClick()
            assertEquals(listOf("aaaa0001", "cccc0003", "bbbb0002"), rowOrder(published))
            onNode(hasText(cost) and hasAnyAncestor(hasTestTag(CLI_SESSION_COLUMN_HEADER_TAG))).performClick()
            assertEquals(published, rowOrder(published))
        }

    /**
     * A ordem da coluna vive na tela: uma nova emissão do estado com sessão nova entra na ordem ativa,
     * em vez de voltar à ordem publicada.
     */
    @Test
    fun `the cost order survives a new emission of the state`() = runDesktopComposeUiTest {
        var sessions by mutableStateOf(costSessions())
        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = sessions),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNode(hasText(CliSessionsLabels.columnCost(AppLanguage.PT)) and hasAnyAncestor(hasTestTag(CLI_SESSION_COLUMN_HEADER_TAG))).performClick()
        sessions = costSessions() + summary("dddd0004", costMicros = 2_500L)

        assertEquals(
            listOf("bbbb0002", "dddd0004", "cccc0003", "aaaa0001"),
            rowOrder(listOf("aaaa0001", "bbbb0002", "cccc0003", "dddd0004"))
        )
    }

    /**
     * Ordenar troca a ordem inteira: a lista volta ao topo (#577). Sem isso, a posição de rolagem
     * sobrevive à reordenação e a primeira linha da nova ordem fica fora da janela.
     */
    @Test
    fun `sorting after scrolling down brings the first row of the new order into view`() =
        runDesktopComposeUiTest {
            setContent {
                ScreenTestTheme(isDark = true) {
                    Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                        CliSessionsContent(
                            state = CliSessionsUiState.Success(sessions = manyCostSessions()),
                            language = AppLanguage.PT,
                            onSelectRange = {},
                            onOpenSession = {},
                            onCloseDetail = {}
                        )
                    }
                }
            }
            val lastPublished = cliSessionRowTag("sess39")

            onRoot().performMouseInput { moveTo(center); repeat(200) { scroll(1f) } }
            onNodeWithTag(lastPublished, useUnmergedTree = true).assertIsDisplayed()
            onNode(hasText(CliSessionsLabels.columnCost(AppLanguage.PT)) and hasAnyAncestor(hasTestTag(CLI_SESSION_COLUMN_HEADER_TAG))).performClick()

            onNodeWithTag(lastPublished, useUnmergedTree = true).assertIsDisplayed()
        }

    private fun manyCostSessions(): List<CliSessionSummary> {
        return (0 until 40).map { index ->
            summary("sess" + index.toString().padStart(2, '0'), costMicros = (index + 1) * 1_000L)
        }
    }

    private fun costSessions(): List<CliSessionSummary> {
        return listOf(
            summary("aaaa0001", costMicros = 1_000L),
            summary("bbbb0002", costMicros = 3_000L),
            summary("cccc0003", costMicros = 2_000L)
        )
    }

    /** Ids na ordem vertical em que aparecem na tela. */
    private fun ComposeUiTest.rowOrder(ids: List<String>): List<String> {
        return ids.sortedBy { id ->
            onNodeWithTag(cliSessionRowTag(id), useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        }
    }

    /** Subagentes (#710): a coluna Agentes, o tempo ativo com agentes e a linha filha expandida. */
    @Test
    fun `the agents column shows the running subagents over the total`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01").copy(
            subagentCount = 6,
            activeMillis = 1_920_000L,
            agentsActiveTimeMillis = 10_560_000L
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_400.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            subagentsBySession = mapOf(
                                summary.sessionId to CliSessionSubagents(runningCount = 3, agentsActiveMillis = 10_560_000L)
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("3 executando · 6").assertIsDisplayed()
    }

    @Test
    fun `the active time cell adds the subagents time behind the main thread`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01").copy(
            subagentCount = 6,
            activeMillis = 1_920_000L,
            agentsActiveTimeMillis = 10_560_000L
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_400.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(sessions = listOf(summary)),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("32min + 2h56 agentes").assertIsDisplayed()
    }

    @Test
    fun `an expanded session lists each subagent with its state word`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01").copy(
            subagentCount = 1,
            activeMillis = 1_920_000L,
            agentsActiveTimeMillis = 600_000L
        )
        val agent = SubagentSummary(
            agentId = "agent-a1",
            description = "Explorar código",
            agentType = "Explore",
            model = "claude-haiku-4-5",
            turnCount = 4,
            totalTokens = 12_000L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 8_000L,
            activeMillis = 600_000L,
            startMillis = 1_785_578_400_000L,
            endMillis = 1_785_579_000_000L,
            lastWriteMillis = 1_785_579_000_000L,
            state = SubagentState.RUNNING
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_400.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            expandedSessionIds = setOf(summary.sessionId),
                            subagentsBySession = mapOf(
                                summary.sessionId to CliSessionSubagents(
                                    agents = listOf(agent),
                                    agentsActiveMillis = 600_000L,
                                    runningCount = 1
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("Explorar código · Explore").assertIsDisplayed()
        onNodeWithText("executando").assertIsDisplayed()
    }

    /** Parado sem escrita: a linha filha diz há quantos minutos, e não só a palavra. */
    @Test
    fun `a stopped subagent row says how many minutes it has no write`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef02").copy(
            subagentCount = 1,
            activeMillis = 1_920_000L,
            agentsActiveTimeMillis = 600_000L
        )
        val agent = SubagentSummary(
            agentId = "agent-a2",
            description = "Revisar testes",
            agentType = "general-purpose",
            model = "claude-haiku-4-5",
            turnCount = 4,
            totalTokens = 12_000L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 8_000L,
            activeMillis = 600_000L,
            startMillis = 1_785_578_400_000L,
            endMillis = 1_785_579_000_000L,
            lastWriteMillis = System.currentTimeMillis() - 9 * 60_000L - 30_000L,
            state = SubagentState.STOPPED
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_400.dp).height(700.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            expandedSessionIds = setOf(summary.sessionId),
                            subagentsBySession = mapOf(
                                summary.sessionId to CliSessionSubagents(
                                    agents = listOf(agent),
                                    agentsActiveMillis = 600_000L,
                                    runningCount = 0
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        onNodeWithText("parado · sem escrita há 9 min").assertIsDisplayed()
    }

    /** Detalhe (#710): cartão Parede, linha do agente com início–fim em BRT e aviso de risco acima de 200k. */
    @Test
    fun `the agents section shows the wall time, the agent row and the risk line above 200k`() = runDesktopComposeUiTest {
        val agent = SubagentSummary(
            agentId = "agent-a1",
            description = "Explorar código",
            agentType = "Explore",
            model = "claude-haiku-4-5",
            turnCount = 4,
            totalTokens = 12_000L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 8_000L,
            activeMillis = 600_000L,
            startMillis = 1_785_578_400_000L,
            endMillis = 1_785_579_000_000L,
            lastWriteMillis = 1_785_579_000_000L,
            state = SubagentState.FINISHED
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(900.dp).height(700.dp)) {
                    CliSessionAgentsSection(
                        subagents = CliSessionSubagents(
                            agents = listOf(agent),
                            agentsActiveMillis = 600_000L,
                            wallMillis = 1_800_000L,
                            runningCount = 0
                        ),
                        mainMaxContextTokens = 250_000L,
                        language = AppLanguage.PT,
                        nowMillis = 1_785_579_000_000L
                    )
                }
            }
        }

        onNodeWithText("Parede").assertIsDisplayed()
        // 1_785_578_400_000 ms é 10:00 UTC, 07:00 em BRT; o fim é 07:10.
        onNodeWithText("07:00–07:10").assertIsDisplayed()
        onNodeWithText("Risco:", substring = true).assertIsDisplayed()
    }

    /** Detalhe: clicar no cabeçalho "Tokens" reordena as linhas da tabela de agentes (A03). */
    @Test
    fun `clicking the tokens header reorders the agent rows`() = runDesktopComposeUiTest {
        val quiet = agentFixture(id = "agent-quiet", tokens = 100L, startMillis = 1_000L)
        val heavy = agentFixture(id = "agent-heavy", tokens = 900L, startMillis = 2_000L)

        setContent {
            ScreenTestTheme(isDark = true) {
                var sort by remember { mutableStateOf<CliSubagentSort?>(null) }
                Box(modifier = Modifier.width(1200.dp).height(700.dp)) {
                    CliSessionAgentsSection(
                        subagents = CliSessionSubagents(agents = listOf(quiet, heavy), wallMillis = 1_800_000L),
                        mainMaxContextTokens = null,
                        language = AppLanguage.PT,
                        nowMillis = 1_785_579_000_000L,
                        sort = sort,
                        onSortChange = { next -> sort = next }
                    )
                }
            }
        }

        assertEquals(listOf("agent-quiet", "agent-heavy"), rowOrder())
        onNodeWithText("Tokens").performClick()
        assertEquals(listOf("agent-heavy", "agent-quiet"), rowOrder())
    }

    /** Detalhe: a tabela pagina de 5 em 5; "Próxima" mostra o 6º e "Tudo" mostra os 7 (A05 passo 2). */
    @Test
    fun `the agents table pages five rows and Tudo shows them all`() = runDesktopComposeUiTest {
        val agents = (1..7).map { index -> agentFixture(id = "agent-0$index", tokens = index * 100L, startMillis = index * 1_000L) }

        setContent {
            ScreenTestTheme(isDark = true) {
                var pageIndex by remember { mutableStateOf(0) }
                var pageSize by remember { mutableStateOf<Int?>(5) }
                Box(modifier = Modifier.width(1200.dp).height(900.dp)) {
                    CliSessionAgentsSection(
                        subagents = CliSessionSubagents(agents = agents, wallMillis = 1_800_000L),
                        mainMaxContextTokens = null,
                        language = AppLanguage.PT,
                        nowMillis = 1_785_579_000_000L,
                        pageIndex = pageIndex,
                        pageSize = pageSize,
                        onPageChange = { next -> pageIndex = next },
                        onPageSizeChange = { size -> pageSize = size }
                    )
                }
            }
        }

        assertEquals(listOf("agent-01", "agent-02", "agent-03", "agent-04", "agent-05"), shownAgentIds())
        onNodeWithTag(CLI_SUBAGENTS_NEXT_PAGE_TAG).performClick()
        assertEquals(listOf("agent-06", "agent-07"), shownAgentIds())
        onNodeWithTag("${CLI_SUBAGENTS_PAGE_SIZE_TAG_PREFIX}all").performClick()
        assertEquals((1..7).map { index -> "agent-0$index" }, shownAgentIds())
    }

    /** Detalhe: com até cinco agentes não há paginador. */
    @Test
    fun `five agents or fewer show no agents pager`() = runDesktopComposeUiTest {
        val agents = (1..5).map { index -> agentFixture(id = "agent-0$index", tokens = index * 100L, startMillis = index * 1_000L) }

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1200.dp).height(700.dp)) {
                    CliSessionAgentsSection(
                        subagents = CliSessionSubagents(agents = agents, wallMillis = 1_800_000L),
                        mainMaxContextTokens = null,
                        language = AppLanguage.PT,
                        nowMillis = 1_785_579_000_000L
                    )
                }
            }
        }

        onNodeWithTag(CLI_SUBAGENTS_NEXT_PAGE_TAG).assertDoesNotExist()
    }

    /** Ids dos agentes com linha na tela; a tabela não é lazy, então a ausência se checa por nó. */
    private fun ComposeUiTest.shownAgentIds(): List<String> {
        return (1..7).map { index -> "agent-0$index" }.filter { agentId ->
            onAllNodesWithTag(cliSubagentRowTag(agentId)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    /** Ordem vertical das linhas de agente na tela, pela posição do nó no root. */
    private fun ComposeUiTest.rowOrder(): List<String> {
        return listOf("agent-quiet", "agent-heavy").sortedBy { agentId ->
            onNodeWithTag(cliSubagentRowTag(agentId)).fetchSemanticsNode().positionInRoot.y
        }
    }

    private fun agentFixture(id: String, tokens: Long, startMillis: Long): SubagentSummary {
        return SubagentSummary(
            agentId = id,
            description = id,
            agentType = "Explore",
            model = "claude-haiku-4-5",
            turnCount = 2,
            totalTokens = tokens,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 8_000L,
            activeMillis = 60_000L,
            startMillis = startMillis,
            endMillis = startMillis + 60_000L,
            lastWriteMillis = startMillis + 60_000L,
            state = SubagentState.FINISHED
        )
    }

    private fun summary(
        sessionId: String,
        costMicros: Long = 0L
    ): CliSessionSummary {
        return CliSessionSummary(
            sessionId = sessionId,
            filePath = "/tmp/$sessionId.jsonl",
            cwd = "/workspace/usage-monitor",
            firstTs = Instant.parse("2026-08-01T10:00:00Z"),
            lastTs = Instant.parse("2026-08-01T11:00:00Z"),
            primaryModel = "claude-opus-5",
            turnCount = 2,
            outputTokens = 1_000L,
            cacheReadTokens = 40_000L,
            costMicros = costMicros
        )
    }

    @Test
    fun `detail shows the usage share column with the share of turns on a cost basis`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01", costMicros = 5_000_000L)
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(
                turn(seq = 1, model = "claude-opus-5"),
                turn(seq = 2, model = "claude-haiku-4-5"),
                turn(seq = 3, model = "claude-opus-5")
            )
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(1_400.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Participação nos turnos: opus 2 de 3 (67%), haiku 1 de 3 (33%). Coluna só na base de custo (#535).
        onNodeWithText("% de uso").assertExists()
        onNode(hasText("67%") and hasAnyAncestor(hasTestTag("${SESSION_MODEL_ROW_TAG_PREFIX}claude-opus-5")), useUnmergedTree = true).assertExists()
        onNode(hasText("33%") and hasAnyAncestor(hasTestTag("${SESSION_MODEL_ROW_TAG_PREFIX}claude-haiku-4-5")), useUnmergedTree = true).assertExists()
    }

    @Test
    fun `unpriced model keeps no price and still shows its usage share`() = runDesktopComposeUiTest {
        val summary = summary("session-abcdef01", costMicros = 5_000_000L)
        val detail = CliSessionDetail(
            summary = summary,
            turns = listOf(
                turn(seq = 1, model = "claude-opus-5"),
                turn(seq = 2, model = "modelo-sem-tarifa"),
                turn(seq = 3, model = "claude-opus-5")
            )
        )

        setContent {
            ScreenTestTheme(isDark = true) {
                Box(modifier = Modifier.width(1_200.dp).height(1_400.dp)) {
                    CliSessionsContent(
                        state = CliSessionsUiState.Success(
                            sessions = listOf(summary),
                            detail = CliSessionDetailUiState.Success(
                                sessionId = summary.sessionId,
                                result = CliSessionDetailResult(
                                    detail = detail,
                                    analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                                )
                            )
                        ),
                        language = AppLanguage.PT,
                        onSelectRange = {},
                        onOpenSession = {},
                        onCloseDetail = {}
                    )
                }
            }
        }

        // Sem tarifa continua sem custo ("sem tarifa"), mas a participação nos turnos (1 de 3 = 33%) aparece.
        onNode(hasText("sem tarifa") and hasAnyAncestor(hasTestTag("${SESSION_MODEL_ROW_TAG_PREFIX}modelo-sem-tarifa")), useUnmergedTree = true).assertExists()
        onNode(hasText("33%") and hasAnyAncestor(hasTestTag("${SESSION_MODEL_ROW_TAG_PREFIX}modelo-sem-tarifa")), useUnmergedTree = true).assertExists()
    }

    private fun turn(
        seq: Int,
        cacheReadTokens: Long = 0L,
        cacheWrite5mTokens: Long = 0L,
        cacheWrite1hTokens: Long = 0L,
        model: String = "claude-opus-5"
    ): CliSessionTurn {
        return CliSessionTurn(
            sessionId = "session-abcdef01",
            seq = seq,
            messageId = "msg-$seq",
            ts = Instant.parse("2026-08-01T10:0$seq:00Z"),
            model = model,
            outputTokens = 500L,
            cacheReadTokens = cacheReadTokens,
            cacheWrite5mTokens = cacheWrite5mTokens,
            cacheWrite1hTokens = cacheWrite1hTokens
        )
    }
}
