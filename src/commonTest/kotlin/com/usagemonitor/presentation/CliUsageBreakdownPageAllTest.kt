package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.CliUsageBucket
import com.usagemonitor.presentation.ui.BreakdownSort
import com.usagemonitor.presentation.ui.pageOfBuckets
import kotlin.test.Test
import kotlin.test.assertEquals

/** Seis baldes, do de maior custo (`L6`) ao de menor (`L1`). */
private val SIX_BUCKETS = (1..6).map { index ->
    CliUsageBucket(
        label = "L$index",
        costMicros = index.toLong(),
        inputTokens = 0L,
        sessionCount = 1,
        turnCount = 1
    )
}

private fun allPage(
    buckets: List<CliUsageBucket>,
    query: String = "",
    pageIndex: Int = 0
) = pageOfBuckets(
    buckets = buckets,
    query = query,
    sort = BreakdownSort.SHARE,
    descending = true,
    pageIndex = pageIndex,
    pageSize = null,
    unknownLabel = "Sem branch"
)

/**
 * Opção "Tudo": `pageSize = null` não corta a lista, e a página única segue a
 * mesma ordem que a paginada teria.
 */
class CliUsageBreakdownPageAllTest {

    @Test
    fun `tudo mostra todos os baldes na ordem do eixo`() {
        val page = allPage(SIX_BUCKETS)

        assertEquals(listOf("L6", "L5", "L4", "L3", "L2", "L1"), page.items.map { it.label })
    }

    @Test
    fun `tudo e uma pagina so, comecando do zero`() {
        val page = allPage(SIX_BUCKETS)

        assertEquals(1, page.pageCount)
        assertEquals(0, page.pageIndex)
        assertEquals(0, page.fromIndex)
        assertEquals(6, page.filteredCount)
    }

    @Test
    fun `tudo ignora o indice de pagina pedido`() {
        val page = allPage(SIX_BUCKETS, pageIndex = 3)

        assertEquals(0, page.pageIndex)
        assertEquals(6, page.items.size)
    }

    @Test
    fun `tudo respeita o filtro`() {
        val page = allPage(SIX_BUCKETS, query = "L5")

        assertEquals(listOf("L5"), page.items.map { it.label })
        assertEquals(1, page.filteredCount)
        assertEquals(6, page.totalCount)
    }

    @Test
    fun `tudo sobre lista vazia mantem uma pagina sem itens`() {
        val page = allPage(emptyList())

        assertEquals(1, page.pageCount)
        assertEquals(0, page.pageIndex)
        assertEquals(emptyList(), page.items)
    }

    @Test
    fun `tamanho igual ao total cabe numa pagina so e tamanho menor pagina`() {
        val exact = pageOfBuckets(SIX_BUCKETS, "", BreakdownSort.SHARE, true, 0, 6, "Sem branch")
        val cut = pageOfBuckets(SIX_BUCKETS, "", BreakdownSort.SHARE, true, 0, 5, "Sem branch")

        assertEquals(1, exact.pageCount)
        assertEquals(6, exact.items.size)
        assertEquals(2, cut.pageCount)
        assertEquals(5, cut.items.size)
    }
}
