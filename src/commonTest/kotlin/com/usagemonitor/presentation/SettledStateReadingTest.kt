package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.presentation.viewmodel.UiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettledStateReadingTest {

    private val partial = UiState.Success(data = emptyList())
    private val complete = UiState.Success(
        data = listOf(ApiUsageStats(source = ApiSource.MINIMAX, apiName = "MiniMax", quotas = emptyList()))
    )

    @Test
    fun `a collection that finishes inside isIdle returns the complete state`() {
        var current: UiState = partial
        val state = settledStateOrNull(
            readState = { current },
            isIdle = {
                current = complete
                true
            }
        )
        assertEquals(complete, state)
    }

    @Test
    fun `loading returns null without waiting for the collection`() {
        val state = settledStateOrNull(readState = { UiState.Loading }, isIdle = { true })
        assertNull(state)
    }

    @Test
    fun `a collection still running returns null`() {
        val state = settledStateOrNull(readState = { partial }, isIdle = { false })
        assertNull(state)
    }
}
