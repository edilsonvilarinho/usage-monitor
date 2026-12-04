package com.usagemonitor.presentation.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Tags estáveis do paginador; o chamador escolhe os seus para não colidir com outras tabelas. */
data class AppPagerTags(
    val summary: String,
    val previous: String,
    val next: String,
    val pageSizePrefix: String
)

/**
 * Paginador stateless: resumo, anterior/próxima e segmentado de tamanho.
 * Extensão de [FlowRowScope] para não aninhar `FlowRow`; `null` é "Tudo".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlowRowScope.AppPager(
    summary: String,
    canPrevious: Boolean,
    canNext: Boolean,
    previousLabel: String,
    nextLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    pageSizeLabel: String,
    pageSizes: List<Int?>,
    pageSize: Int?,
    onPageSizeChange: (Int?) -> Unit,
    tags: AppPagerTags,
    allLabel: String = ""
) {
    AppButton(
        label = previousLabel,
        onClick = onPrevious,
        enabled = canPrevious,
        tone = AppButtonTone.GHOST,
        modifier = Modifier.testTag(tags.previous)
    )

    Text(
        text = summary,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tags.summary)
    )

    AppButton(
        label = nextLabel,
        onClick = onNext,
        enabled = canNext,
        tone = AppButtonTone.GHOST,
        modifier = Modifier.testTag(tags.next)
    )

    Text(
        text = pageSizeLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    AppSegmentedControl(
        options = pageSizes.map { size ->
            AppSegment(
                label = size?.toString() ?: allLabel,
                testTag = if (size == null) "${tags.pageSizePrefix}all" else "${tags.pageSizePrefix}$size"
            )
        },
        selectedIndex = pageSizes.indexOf(pageSize).coerceAtLeast(0),
        onSelect = { index -> onPageSizeChange(pageSizes[index]) }
    )
}
