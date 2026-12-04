package com.usagemonitor.data

import com.usagemonitor.data.datasource.LocalDashboardCacheDataSource
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageStats
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import java.nio.file.Files

class LocalDashboardCacheDataSourceTest {

    @Test
    fun `persists empty OpenCode and Kilo cards`() = runTest {
        val tempDir = createTempDirectory()
        val cacheFile = tempDir.resolve("dashboard-cache.json").toFile()
        val dataSource = LocalDashboardCacheDataSource(cacheFile)
        val stats = listOf(
            ApiUsageStats(
                source = ApiSource.OPENCODE,
                apiName = "OpenCode Zen Free",
                quotas = emptyList()
            ),
            ApiUsageStats(
                source = ApiSource.KILO,
                apiName = "Kilo Free",
                quotas = emptyList()
            )
        )

        dataSource.save(stats, kotlin.time.Instant.parse("2026-05-07T15:00:00Z"))

        assertEquals(stats.map { it.copy(fetchedAt = kotlin.time.Instant.parse("2026-05-07T15:00:00Z")) }, dataSource.load())

        Files.deleteIfExists(cacheFile.toPath())
        Files.deleteIfExists(tempDir)
    }

    @Test
    fun `save of an empty list after a non-empty one makes load return empty`() = runTest {
        val tempDir = createTempDirectory()
        val cacheFile = tempDir.resolve("dashboard-cache.json").toFile()
        val dataSource = LocalDashboardCacheDataSource(cacheFile)
        val capturedAt = kotlin.time.Instant.parse("2026-05-07T15:00:00Z")
        val stats = listOf(
            ApiUsageStats(
                source = ApiSource.OPENCODE,
                apiName = "OpenCode Zen Free",
                quotas = emptyList()
            )
        )

        dataSource.save(stats, capturedAt)
        dataSource.save(emptyList(), capturedAt)

        assertEquals(emptyList<ApiUsageStats>(), dataSource.load(), "o descarte não chegou ao disco: load() ainda devolve a leitura anterior")

        Files.deleteIfExists(cacheFile.toPath())
        Files.deleteIfExists(tempDir)
    }
}
